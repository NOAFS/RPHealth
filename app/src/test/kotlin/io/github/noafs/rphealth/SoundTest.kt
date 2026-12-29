package io.github.noafs.rphealth

import io.github.noafs.rphealth.sound.Effect
import io.github.noafs.rphealth.sound.Mixer
import io.github.noafs.rphealth.sound.NOTES
import io.github.noafs.rphealth.sound.RATE
import io.github.noafs.rphealth.sound.Song
import io.github.noafs.rphealth.sound.Songs
import io.github.noafs.rphealth.sound.Sound
import io.github.noafs.rphealth.sound.Speaker
import io.github.noafs.rphealth.sound.Track
import io.github.noafs.rphealth.sound.Volume
import io.github.noafs.rphealth.sound.pitch
import java.io.ByteArrayInputStream
import java.io.File
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

val fakeSpeaker = FakeSpeaker()

/** Apunta lo que sale. Tarda algo, como uno de verdad. */
class FakeSpeaker(private val isBusy: Boolean = false) : Speaker {
    @Volatile var opened = 0
    @Volatile var isOpen = false
    @Volatile var loudest = 0
    var onChange: (Boolean) -> Unit = {}

    override fun open() { check(!isOpen) { "Ya estaba abierto" }; isOpen = true; opened++ }
    override fun write(samples: ShortArray) { check(isOpen); loudest = samples.maxOf { abs(it.toInt()) }; Thread.sleep(2) }
    override fun close() { isOpen = false; loudest = 0 }
    override fun claim(force: Boolean, onChange: (Boolean) -> Unit): Boolean { this.onChange = onChange; return force || !isBusy }
    override fun release() = Unit
}

class SoundTest {
    private fun until(what: String, check: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000
        while (!check()) { assertTrue(what, System.nanoTime() < end); Thread.sleep(5) }
    }

    @Test
    fun `la melodia va con sus acordes`() {
        for ((name, song) in Songs.all) {
            song.melody.forEachIndexed { i, bar ->
                val first = NOTES.indexOf(bar.substringBefore(' ').dropLast(1))
                assertTrue("$name, compás ${i + 1}", first in Song.triad(song.chords[i]).map { it % 12 })
            }
        }
        assertEquals(261.63, pitch("C4"), 0.01)
        assertEquals(880.0, pitch("A4", 12), 0.01)
    }

    /** Deja los sonidos en app/build/sonidos, para poder oírlos. */
    @Test
    fun `todo suena, sin pasarse y sin cortes al repetirse`() {
        val dir = File("build/sonidos").apply { mkdirs() }
        fun keep(name: String, s: ShortArray) {
            val bytes = ByteArray(s.size * 2) { (s[it / 2].toInt() shr (it % 2 * 8)).toByte() }
            AudioSystem.write(AudioInputStream(ByteArrayInputStream(bytes), AudioFormat(RATE.toFloat(), 16, 1, true, false), s.size.toLong()), AudioFileFormat.Type.WAVE, File(dir, "$name.wav"))
        }
        for ((name, song) in Songs.all) {
            val s = song.render()
            keep(name, s)
            assertEquals(name, song.seconds, s.size.toDouble() / RATE, 0.01)
            assertTrue(name, s.maxOf { abs(it.toInt()) } in 8_000..17_000)
            assertTrue("$name no se queda a un lado", abs(s.average()) < 300)
            for (second in s.toList().chunked(RATE * 2)) assertTrue("$name no calla", second.maxOf { abs(it.toInt()) } > 1_500)
            assertTrue("$name más deprisa", song.render(speed = 1.15).size < s.size)
        }
        for (e in Effect.entries) {
            keep("efecto-${e.name.lowercase()}", e.samples)
            assertTrue(e.name, e.samples.maxOf { abs(it.toInt()) } > 5_000 && e.samples.size < RATE)
        }
    }

    @Test
    fun `cada volumen va por su lado y a cero no se oye nada`() {
        fun loudest(v: Volume, act: Mixer.() -> Unit): Int {
            val mixer = Mixer().apply { volume = v; act() }
            return (1..40).maxOf { ShortArray(1_024).also(mixer::fill).maxOf { n -> abs(n.toInt()) } }
        }
        val music: Mixer.() -> Unit = { track = Track("camino") }
        val effect: Mixer.() -> Unit = { play(Effect.HIT) }
        assertTrue(loudest(Volume(10, 0), music) > loudest(Volume(4, 0), music))
        assertTrue(loudest(Volume(1, 0), music) > 0)
        assertEquals(0, loudest(Volume(0, 10), music))
        assertEquals(0, loudest(Volume(10, 0), effect))
        assertTrue(loudest(Volume(0, 10), effect) > loudest(Volume(0, 3), effect))
        assertTrue("los dos a la vez no se rompen", loudest(Volume(10, 10)) { music(); repeat(20) { effect() } } <= Short.MAX_VALUE)
    }

    @Test
    fun `solo suena con el juego delante y el altavoz se cierra si no hay nada`() {
        val speaker = FakeSpeaker()
        val sound = Sound(speaker)
        sound.scene(Track("campamento"))
        sound.tune(Volume(5, 5))
        assertFalse(speaker.isOpen)
        sound.start()
        until("suena la música") { speaker.loudest > 0 }
        repeat(20) { sound.stop(); sound.start() }
        until("sigue sonando") { speaker.loudest > 0 }
        speaker.onChange(false)
        until("otra app pide el sonido") { !speaker.isOpen }
        speaker.onChange(true)
        until("lo devuelve") { speaker.loudest > 0 }
        sound.tune(Volume(0, 5))
        until("sin música se cierra") { !speaker.isOpen }
        val before = speaker.opened
        sound.play(Effect.VICTORY)
        until("un efecto lo abre") { speaker.opened == before + 1 }
        until("y luego se cierra") { !speaker.isOpen }
        sound.stop()
        sound.play(Effect.VICTORY)
        Thread.sleep(50)
        assertFalse("fuera del juego no suena", speaker.isOpen)
    }

    @Test
    fun `no pisa lo que la persona ya esta oyendo, salvo que ella lo pida`() {
        val speaker = FakeSpeaker(isBusy = true)
        val sound = Sound(speaker)
        sound.scene(Track("camino"))
        sound.tune(Volume(5, 5))
        sound.start()
        Thread.sleep(100)
        assertFalse(speaker.isOpen)
        sound.tune(Volume(6, 5), byHand = true)
        until("suena") { speaker.loudest > 0 }
        sound.stop()
    }
}
