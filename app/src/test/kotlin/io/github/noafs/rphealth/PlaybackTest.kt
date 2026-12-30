package io.github.noafs.rphealth

import io.github.noafs.rphealth.core.Replay
import io.github.noafs.rphealth.core.Turn
import io.github.noafs.rphealth.ui.Playback
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackTest {
    private val turns = listOf(
        Turn(90, 80, power = 30, ready = 40, left = 40),
        Turn(80, 50, power = 5, cast = "tinta", ready = 40, left = 5),
    )

    private fun power(clock: Float) = Playback(Replay(0, 0, true, 100, 100, 100, power = 40, turns = turns), 80, 100) { clock }.power

    @Test
    fun `la barra se recupera antes de lanzar y baja justo al lanzar`() {
        assertEquals(40, power(-0.5f))
        assertEquals(40, power(0.1f))
        assertEquals("lo que quita el golpe del enemigo", 30, power(0.7f))
        assertEquals("sube tras el golpe", 35, power(0.875f))
        assertEquals("llega con lo que cuesta", 40, power(0.9999f))
        assertEquals("y baja al lanzar", 5, power(1f))
        assertEquals("el último no se prepara para otro", 5, power(1.9f))
        assertEquals(5, power(2.5f))
        assertEquals("al ganar se recupera", 100, power(4f))
    }
}
