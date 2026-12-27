package io.github.noafs.andanza.data

import android.util.AtomicFile
import android.util.Log
import io.github.noafs.andanza.core.DayTasks
import io.github.noafs.andanza.core.Engine
import io.github.noafs.andanza.core.GameState
import java.io.File
import java.io.FileNotFoundException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Todo lo que se guarda en el teléfono. */
@Serializable
data class Save(
    val game: GameState? = null,
    val sampleTasks: List<DayTasks> = emptyList(),
    /** Solo en compilaciones de prueba: datos de salud inventados y reloj adelantado. */
    val madeUpHealth: Boolean = false,
    val clockOffset: Long = 0,
)

/** Resumen de lo ocurrido con la app cerrada. */
data class Absence(val hours: Int, val victories: Int, val defeats: Int, val stages: Int, val buildings: Int)

class GameRepository(
    private val file: File,
    private val realHealth: HealthSource,
    val engine: Engine = Engine(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    private var loaded = false
    private val mutableSave = MutableStateFlow<Save?>(null)

    /** null mientras se lee el archivo por primera vez. */
    val save = mutableSave.asStateFlow()

    val healthError = MutableStateFlow(false)

    fun now(): Long = clock() + (mutableSave.value?.clockOffset ?: 0)
    fun today(): LocalDate = engine.dateOf(now())

    suspend fun start(heroId: String) = change { it.copy(game = engine.newGame(heroId, now())) }

    suspend fun restart() = change { Save() }

    /** Lee salud y tareas, y juega el tiempo pasado. Devuelve un resumen si ha sido una ausencia larga. */
    suspend fun sync(): Absence? {
        ensureLoaded()
        val current = mutableSave.value ?: return null
        val game = current.game ?: return null
        val today = today()
        val from = maxOf(LocalDate.parse(game.startDate).minusDays(engine.content.rules.initialHistoryDays.toLong()), today.minusDays(READ_DAYS))
        val source = if (current.madeUpHealth) MadeUpHealthSource() else realHealth
        val health = try {
            source.read(from, today).also { healthError.value = false }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Sin datos no se juega el tiempo pasado: se recuperará en la próxima lectura que funcione.
            Log.w("Andanza", "No se pudieron leer los datos de salud", e)
            healthError.value = true
            return null
        }
        var absence: Absence? = null
        change { save ->
            val before = save.game ?: return@change save
            val tasks = SampleTasks { save.sampleTasks }.read(from, today)
            val after = engine.catchUp(before, health, tasks, now())
            val hours = ((after.lastTick - before.lastTick) / 3_600_000).toInt()
            if (hours >= ABSENCE_HOURS) {
                absence = Absence(
                    hours,
                    after.totals.victories - before.totals.victories,
                    after.totals.defeats - before.totals.defeats,
                    after.bestStage - before.bestStage,
                    after.village.levels.values.sum() - before.village.levels.values.sum(),
                )
            }
            save.copy(game = after)
        }
        return absence
    }

    suspend fun manage(action: Engine.(GameState) -> GameState) = change { s -> s.copy(game = s.game?.let { engine.action(it) }) }

    suspend fun setSampleTasks(day: DayTasks) = change { save ->
        val stamped = day.copy(updatedAt = now())
        val list = (save.sampleTasks.filter { it.date != day.date } + stamped).sortedBy { it.date }.takeLast(READ_DAYS.toInt())
        save.copy(sampleTasks = list, game = save.game?.let { engine.creditTasks(it, listOf(stamped), now()) })
    }

    suspend fun setMadeUpHealth(on: Boolean) = change { it.copy(madeUpHealth = on) }
    suspend fun skipHours(hours: Int) = change { it.copy(clockOffset = it.clockOffset + hours * 3_600_000L) }

    suspend fun ensureLoaded() = mutex.withLock { loadLocked() }

    private suspend fun loadLocked() {
        if (loaded) return
        mutableSave.value = withContext(Dispatchers.IO) {
            try {
                json.decodeFromString(Save.serializer(), AtomicFile(file).readFully().decodeToString())
            } catch (_: FileNotFoundException) {
                Save()
            } catch (e: IllegalArgumentException) {
                // Un guardado ilegible se aparta en vez de borrarse, por si se puede recuperar.
                Log.e("Andanza", "Partida ilegible", e)
                file.copyTo(File(file.parentFile, "partida-ilegible-${clock()}.json"), overwrite = true)
                Save()
            }
        }
        loaded = true
    }

    private suspend fun change(block: suspend (Save) -> Save) = mutex.withLock {
        loadLocked()
        val old = mutableSave.value!!
        val next = withContext(Dispatchers.Default) { block(old) }
        if (next != old) {
            withContext(Dispatchers.IO) { write(json.encodeToString(Save.serializer(), next)) }
            mutableSave.value = next
        }
    }

    private fun write(text: String) {
        val atomic = AtomicFile(file)
        val out = atomic.startWrite()
        try {
            out.write(text.encodeToByteArray())
            atomic.finishWrite(out)
        } catch (e: Exception) {
            atomic.failWrite(out)
            throw e
        }
    }

    private companion object {
        const val READ_DAYS = 20L
        const val ABSENCE_HOURS = 3
    }
}
