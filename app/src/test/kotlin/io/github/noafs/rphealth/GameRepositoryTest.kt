package io.github.noafs.rphealth

import androidx.health.connect.client.records.ExerciseSessionRecord
import io.github.noafs.rphealth.core.DayHealth
import io.github.noafs.rphealth.core.Exercise
import io.github.noafs.rphealth.core.Metric
import io.github.noafs.rphealth.core.Sitting
import io.github.noafs.rphealth.data.GameRepository
import io.github.noafs.rphealth.data.HealthConnectSource
import io.github.noafs.rphealth.data.HealthSource
import io.github.noafs.rphealth.link.Reading
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import io.github.noafs.rphealth.core.GameState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GameRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private var time = 1_800_000_000_000L
    private var failing = false
    private val health = object : HealthSource {
        override suspend fun read(from: LocalDate, to: LocalDate, exercise: Set<Exercise>, own: List<Sitting>): List<DayHealth> {
            if (failing) throw SecurityException("sin permiso")
            return listOf(DayHealth(to.toString(), mapOf(Metric.STEPS to 8000.0, Metric.CALM_MIN to own.sumOf { (it.end - it.start) / 60_000.0 })))
        }
    }
    private val file by lazy { File(folder.root, "partida.json") }
    private fun repository() = GameRepository(file, health, clock = { time })

    @Test
    fun `la partida sobrevive a cerrar la app`() = runBlocking {
        repository().run { start("egida"); sync(); time += 5 * 3_600_000; assertNotNull(sync()) }
        val saved = repository().also { it.ensureLoaded() }.save.value!!.game!!
        assertEquals("egida", saved.heroId)
        assertTrue(saved.totals.victories > 0)
        assertTrue(saved.xp > 0)
    }

    @Test
    fun `lo jugado con la app cerrada se cuenta al volver`() = runBlocking {
        val r = repository()
        r.start("egida"); r.sync()
        repeat(3) { time += 2 * 3_600_000; assertNull(r.sync(isAway = true)) }
        assertEquals("aunque se cierre del todo", 6, repository().sync()!!.hours)
        assertNull(repository().sync())
    }

    @Test
    fun `al pasar a la version sin herramientas de prueba, la partida sigue con datos de verdad y en hora`() = runBlocking {
        val before = repository().run { start("egida", "Ana"); setMadeUpHealth(true); skipHours(24 * 3); setSampleMode(true); sync(); save.value!! }
        val r = GameRepository(file, health, clock = { time }, hasTools = false)
        r.ensureLoaded()
        assertEquals(before.withoutTools(), r.save.value)
        assertEquals(before.game, r.save.value!!.game)
        time += 5 * 3_600_000; r.sync(); time += 5 * 3_600_000; r.sync()
        assertTrue(r.save.value!!.game!!.totals.victories > before.game!!.totals.victories)
        r.restore(before)
        assertEquals("tampoco vuelven con una copia de RPHealth Debug", before.withoutTools(), r.save.value)
    }

    @Test
    fun `lo meditado con el juego cerrado cuenta al abrirlo, y una sola vez`() = runBlocking {
        val r = repository()
        r.start("egida"); r.sync()
        fun calm() = r.save.value!!.game!!.days.getValue(r.today().toString()).metrics[Metric.CALM_MIN] ?: 0.0
        r.sit(time, time + 10 * 60_000, isOpen = false)
        assertEquals(0.0, calm(), 0.0)
        time += 11 * 60_000
        r.sync(); r.sync()
        assertEquals(10.0, calm(), 0.01)
        r.sit(time, time + 5 * 60_000, isOpen = true)
        assertEquals(15.0, calm(), 0.01)
    }

    @Test
    fun `si falla la lectura no se juega el tiempo y luego se recupera`() = runBlocking {
        val r = repository()
        r.start("egida")
        val before = r.save.value
        failing = true
        time += 10 * 3_600_000
        assertNull(r.sync())
        assertEquals(before, r.save.value)
        assertTrue(r.healthError.value)
        failing = false
        assertEquals(10, r.sync()!!.hours)
    }

    @Test
    fun `sin noticias de las tareas el poblado vuelve a crecer con la actividad`() = runBlocking {
        var reading: Reading = Reading.Days(emptyList())
        val r = GameRepository(file, health, tasks = { reading }, clock = { time })
        r.start("egida", "Ana")
        r.sync()
        assertEquals(0.0, r.save.value!!.game!!.village.growth, 0.0)
        reading = Reading.Later
        r.sync()
        assertTrue(r.save.value!!.game!!.tasksEnabled)
        reading = Reading.Gone
        r.sync()
        assertEquals(5.0, r.save.value!!.game!!.village.growth, 0.0)
        assertTrue(r.stateForUrdimbre()!!.contains("Ana"))
    }

    @Test
    fun `un guardado roto se aparta sin borrarlo`() = runBlocking {
        file.writeText("{roto")
        val r = repository()
        r.ensureLoaded()
        assertNull(r.save.value!!.game)
        assertEquals("{roto", folder.root.listFiles()!!.single { it.name.startsWith("partida-ilegible") }.readText())
    }

    @Test
    fun `solo cuenta como ejercicio lo que se ha elegido`() {
        fun of(type: Int, vararg e: Exercise) = HealthConnectSource.metricOf(type, e.toSet())
        assertNull(of(ExerciseSessionRecord.EXERCISE_TYPE_WALKING, Exercise.STRENGTH))
        assertEquals(Metric.EXERCISE_MIN, of(ExerciseSessionRecord.EXERCISE_TYPE_WALKING, Exercise.WALKING))
        assertEquals(Metric.EXERCISE_MIN, of(ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, Exercise.STRENGTH))
        assertEquals(Metric.RUN_MIN, of(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING))
        assertEquals(Metric.CALM_MIN, of(ExerciseSessionRecord.EXERCISE_TYPE_GUIDED_BREATHING))
    }

    @Test
    fun `una partida de otra version se aparta sin borrarla`() = runBlocking {
        repository().start("egida", "Ana")
        file.writeText(file.readText().replace("\"version\":${GameState.VERSION}", "\"version\":5"))
        val r = repository()
        r.ensureLoaded()
        assertNull(r.save.value!!.game)
        assertTrue("Ana" in folder.root.listFiles()!!.single { it.name.startsWith("partida-ilegible") }.readText())
    }
}
