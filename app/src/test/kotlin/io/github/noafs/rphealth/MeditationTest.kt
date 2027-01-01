package io.github.noafs.rphealth

import android.app.Application
import android.content.Context
import android.os.Vibrator
import androidx.test.core.app.ApplicationProvider
import io.github.noafs.rphealth.calm.Bowl
import io.github.noafs.rphealth.calm.Breath
import io.github.noafs.rphealth.calm.CalmService
import io.github.noafs.rphealth.calm.Meditation
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPowerManager
import org.robolectric.shadows.ShadowVibrator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class MeditationTest {
    private val notes = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("meditacion", Context.MODE_PRIVATE)
    private var time = 0L

    /** Las pruebas comparten lo apuntado en el teléfono. */
    @Before fun clean() { notes.edit().clear().commit() }

    private val done = mutableListOf<Pair<Long, Long>>()
    private fun meditation() = Meditation(notes, clock = { START + time }, ticks = { time }) { from, to -> done += from to to }
    private fun minutes(n: Double) = (n * 60_000).toLong()

    @Test
    fun `cuenta hasta lo elegido, aunque se pare tarde`() {
        val m = meditation()
        m.begin(10, isGuided = true)
        time += minutes(12.0)
        m.end(); m.end()
        assertEquals(listOf(START to START + minutes(10.0)), done)
        assertEquals(10, m.done.value)
        assertNull(m.round.value)
    }

    @Test
    fun `si se corta antes cuenta lo hecho, y menos de un minuto no cuenta`() {
        val m = meditation()
        m.begin(15, isGuided = false)
        time += minutes(4.0)
        m.end()
        assertEquals(listOf(START to START + minutes(4.0)), done)
        m.begin(0, isGuided = false)
        time += minutes(0.5)
        m.end()
        assertEquals(1, done.size)
        assertEquals(0, m.done.value)
    }

    @Test
    fun `si Android cierra el juego a la mitad, al volver cuenta lo ultimo apuntado y solo una vez`() {
        meditation().run { begin(0, isGuided = false); time += minutes(7.0); mark() }
        time += minutes(60.0)
        meditation().recover()
        meditation().recover()
        assertEquals(listOf(START to START + minutes(7.0)), done)
    }

    @Test
    fun `la respiracion sube en cuatro segundos y baja en seis`() {
        assertEquals(0f, Breath.fullness(0), 0f)
        assertEquals(1f, Breath.fullness(4_000), 0f)
        assertEquals(0.5f, Breath.fullness(7_000), 0.001f)
        assertTrue(Breath.isInhaling(3_999)); assertFalse(Breath.isInhaling(4_000)); assertTrue(Breath.isInhaling(10_000))
        assertEquals(listOf(4_000L, 1L, 6_000L, 1L, 4_000L), listOf(0L, 3_999L, 4_000L, 9_999L, 10_000L).map(Breath::left))
    }

    @Test
    fun `recuerda lo ultimo que se eligio, y sin guia no vibra`() {
        val m = meditation()
        assertEquals(listOf(10, false, false), listOf(m.lastPlanned, m.wasGuided, m.buzzed))
        m.begin(40, isGuided = true, buzzes = true)
        assertTrue(m.round.value!!.buzzes)
        m.end()
        meditation().run { assertEquals(listOf(40, true, true), listOf(lastPlanned, wasGuided, buzzed)) }
        m.begin(0, isGuided = false, buzzes = true)
        assertFalse(m.round.value!!.buzzes)
        m.end()
        assertEquals(0, meditation().lastPlanned)
    }

    @Test
    fun `el cuenco entra y se apaga sin chasquidos`() {
        val s = Bowl.samples()
        assertTrue(s.maxOf { abs(it.toInt()) } in 20_000..24_000)
        assertTrue(abs(s.first().toInt()) < 50 && abs(s.last().toInt()) < 50)
    }

    @Test
    @Config(sdk = [28, 34, 36], application = TestApp::class)
    fun `el servicio dura lo que la meditacion y suelta el telefono al acabar`() {
        val app = ApplicationProvider.getApplicationContext<TestApp>()
        app.meditation.begin(10, isGuided = true, buzzes = true)
        val control = Robolectric.buildService(CalmService::class.java).create().startCommand(0, 1)
        assertTrue(ShadowPowerManager.getLatestWakeLock().isHeld)
        // La vibración solo va si se ha pedido.
        val limit = System.currentTimeMillis() + 15_000
        while (buzzer().hasBuzzed().not() && System.currentTimeMillis() < limit) Thread.sleep(50)
        assertTrue(buzzer().hasBuzzed())
        assertFalse(shadowOf(control.get()).isStoppedBySelf)
        app.meditation.end()
        val end = System.currentTimeMillis() + 15_000
        while (!shadowOf(control.get()).isStoppedBySelf && System.currentTimeMillis() < end) Thread.sleep(100)
        assertTrue(shadowOf(control.get()).isStoppedBySelf)
        control.destroy()
        assertFalse(ShadowPowerManager.getLatestWakeLock().isHeld)
    }

    private fun buzzer() = shadowOf(ApplicationProvider.getApplicationContext<Context>().getSystemService(Vibrator::class.java))
    private fun ShadowVibrator.hasBuzzed() = isVibrating || pattern?.isNotEmpty() == true

    private companion object { const val START = 1_800_000_000_000L }
}
