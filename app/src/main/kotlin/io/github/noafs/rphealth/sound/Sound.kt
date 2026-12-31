package io.github.noafs.rphealth.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import kotlin.concurrent.thread
import kotlin.math.max
import kotlinx.coroutines.flow.MutableStateFlow

/** De 0, apagado, a [MAX]. No va con la partida. */
data class Volume(val music: Int = 4, val effects: Int = 6) {
    companion object { const val MAX = 10 }
}

/** Se cambia con [io.github.noafs.rphealth.RPHealthApp.tune]. */
val chosenVolume = MutableStateFlow(Volume())

/** Qué música toca. [shift] y [speed] hacen que una misma pieza suene distinta en cada zona. */
data class Track(val song: String, val shift: Int = 0, val speed: Double = 1.0)

/** Junta la música y los efectos. Lo usa un solo hilo, salvo [play], [track] y [volume]. */
class Mixer {
    private class Voice(val samples: ShortArray) { var at = 0 }

    @Volatile var volume = Volume(0, 0)
    @Volatile var track: Track? = null
    private val fresh = java.util.concurrent.ConcurrentLinkedQueue<Effect>()
    private val voices = mutableListOf<Voice>()
    private var playing: Track? = null
    private var music = ShortArray(0)
    private var gain = 0f

    /** Las últimas piezas, y por dónde iba cada una: tras un combate, el camino sigue donde estaba. */
    private val ready = object : LinkedHashMap<Track, ShortArray>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Track, ShortArray>) = size > 3
    }
    private val places = mutableMapOf<Track, Int>()

    fun play(effect: Effect) { if (volume.effects > 0) fresh += effect }

    /** Si no hay nada que oír, ni que acabar de apagar. */
    val isQuiet get() = fresh.isEmpty() && voices.isEmpty() && gain == 0f && (track == null || volume.music == 0)

    /** Se calla de golpe, y al volver la música entra poco a poco. */
    fun hush() { fresh.clear(); voices.clear(); gain = 0f }

    fun fill(out: ShortArray) {
        while (true) voices += Voice((fresh.poll() ?: break).samples)
        val now = volume
        val wanted = track
        // Primero se apaga la que suena y luego entra la otra.
        if (gain == 0f && wanted != null && wanted != playing && now.music > 0) {
            music = ready.getOrPut(wanted) { Songs.all.getValue(wanted.song).render(wanted.shift, wanted.speed) }
            playing = wanted
        }
        val goal = if (wanted == null || wanted != playing) 0f else loudness(now.music) * MUSIC
        val step = FADE_STEP * if (goal > gain) 1 else -1
        var at = playing?.let { places[it] } ?: 0
        val effects = loudness(now.effects)
        for (i in out.indices) {
            var sum = 0f
            if (gain != goal) gain = if (kotlin.math.abs(goal - gain) <= FADE_STEP) goal else gain + step
            if (gain > 0f) { sum += music[at] * gain; at = (at + 1) % music.size }
            for (v in voices) if (v.at < v.samples.size) sum += v.samples[v.at++] * effects
            out[i] = sum.coerceIn(-Short.MAX_VALUE.toFloat(), Short.MAX_VALUE.toFloat()).toInt().toShort()
        }
        playing?.let { places[it] = at }
        voices.removeAll { it.at >= it.samples.size }
    }

    /** El oído nota más los cambios en lo flojo. */
    private fun loudness(level: Int) = (level.toFloat() / Volume.MAX).let { it * it }

    private companion object {
        /** La música va por debajo de los golpes. */
        const val MUSIC = 0.7f
        const val FADE_STEP = 1f / (0.4f * RATE)
    }
}

/** Por donde sale. */
interface Speaker {
    fun open()

    /** Espera a que quepa. */
    fun write(samples: ShortArray)
    fun close()

    /** Pide ser quien suena. Con [force] a false, no si la persona ya está oyendo otra cosa. [onChange] avisa si luego otra app lo quita o lo devuelve. */
    fun claim(force: Boolean, onChange: (Boolean) -> Unit): Boolean
    fun release()
}

class PhoneSpeaker(context: Context) : Speaker {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private var track: AudioTrack? = null
    private var request: AudioFocusRequest? = null

    override fun open() {
        val least = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        track = AudioTrack.Builder().setAudioAttributes(attributes)
            .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(max(least, Sound.BLOCK * 2 * 2)).build().apply { play() }
    }

    override fun write(samples: ShortArray) {
        val written = track!!.write(samples, 0, samples.size)
        check(written >= 0) { "El altavoz contesta $written" }
    }

    override fun close() { track?.release(); track = null }

    override fun claim(force: Boolean, onChange: (Boolean) -> Unit): Boolean {
        release()
        if (!force && manager.isMusicActive) return false
        val asked = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { change ->
                when (change) {
                    AudioManager.AUDIOFOCUS_GAIN -> onChange(true)
                    AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> onChange(false)
                }
            }.build()
        if (manager.requestAudioFocus(asked) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
        request = asked
        return true
    }

    override fun release() { request?.let(manager::abandonAudioFocusRequest); request = null }
}

/**
 * La música y los efectos, que se crean aquí mismo: no hay ningún archivo de sonido. Solo suena con el juego delante, y si la
 * persona ya está oyendo algo, el juego no pone su música encima.
 */
class Sound(private val speaker: Speaker) {
    private val mixer = Mixer()
    private val lock = Object()
    private var scene: Track? = null
    private var isOpen = false
    private var hasFocus = false
    private var volume = Volume(0, 0)

    /** Cambia con cada [start] y [stop], para que un hilo viejo sepa que ya sobra. */
    private var shift = 0
    private var last: Thread? = null

    /** [byHand]: lo acaba de mover la persona, así que quiere oírlo aunque hubiera otra música. */
    fun tune(v: Volume, byHand: Boolean = false) = change {
        val louder = byHand && v.music > 0
        volume = v
        mixer.volume = v
        claim(louder)
    }

    fun scene(track: Track?) = change { scene = track }
    fun play(effect: Effect) = change { if (isOpen) mixer.play(effect) }

    fun start() = change {
        if (isOpen) return@change
        isOpen = true
        claim(false)
        val mine = ++shift
        val before = last
        last = thread(name = "sonido", isDaemon = true) { before?.join(); run(mine) }
    }

    fun stop() = change {
        isOpen = false
        shift++
        hasFocus = false
        speaker.release()
    }

    private fun claim(force: Boolean) {
        if (!isOpen) return
        if (volume.music > 0) { if (!hasFocus) hasFocus = speaker.claim(force) { change { hasFocus = it && isOpen } } } else { hasFocus = false; speaker.release() }
    }

    private fun change(block: () -> Unit) = synchronized(lock) {
        block()
        mixer.track = scene.takeIf { hasFocus }
        lock.notifyAll()
    }

    /** Mientras no hay nada que oír, el altavoz se cierra y el hilo espera sin gastar. */
    private fun run(mine: Int) {
        val block = ShortArray(BLOCK)
        var isPlaying = false
        var silent = 0
        mixer.hush()
        try {
            while (true) {
                synchronized(lock) {
                    silent = if (mixer.isQuiet) silent + 1 else 0
                    // Unos bloques vacíos más, para no cortar lo que aún no ha salido.
                    if (silent > TAIL && isPlaying) { speaker.close(); isPlaying = false }
                    while (shift == mine && mixer.isQuiet && !isPlaying) lock.wait()
                    if (shift != mine) return
                }
                if (!isPlaying) { speaker.open(); isPlaying = true }
                mixer.fill(block)
                speaker.write(block)
            }
        } catch (e: RuntimeException) {
            // El juego sigue igual, pero callado.
            Log.w("RPHealth", "Sin sonido: ${e.javaClass.simpleName}")
        } finally {
            if (isPlaying) speaker.close()
        }
    }

    companion object {
        /** Unos 46 milésimas de segundo. */
        const val BLOCK = 1_024
        private const val TAIL = 8
    }
}
