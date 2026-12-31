package io.github.noafs.rphealth.calm

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import io.github.noafs.rphealth.sound.RATE
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** El cuenco que marca el principio y el final. Se calcula aquí, como el resto de sonidos del juego. */
object Bowl {
    const val SECONDS = 7

    /** Cada voz: cuántas veces más aguda que la grave, lo fuerte que suena y lo pronto que se apaga. */
    private val voices = listOf(Triple(1.0, 1.0, 0.45), Triple(1.004, 0.6, 0.45), Triple(2.76, 0.45, 0.9), Triple(5.4, 0.18, 1.8))
    private const val LOW = 196.0

    fun samples(): ShortArray {
        val out = DoubleArray(SECONDS * RATE)
        for (i in out.indices) {
            val t = i.toDouble() / RATE
            for ((times, volume, fade) in voices) out[i] += volume * exp(-t * fade) * sin(2 * PI * LOW * times * t)
            // Entra sin chasquido y se apaga del todo antes de acabar.
            out[i] *= min(1.0, t / 0.02) * min(1.0, SECONDS - t)
        }
        val top = out.maxOf(::abs)
        return ShortArray(out.size) { (out[it] / top * 0.7 * Short.MAX_VALUE).toInt().toShort() }
    }

    /** Suena como suena la música, también con la pantalla apagada, y baja un momento lo demás que se oiga. */
    suspend fun strike(manager: AudioManager) {
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes).build()
        var track: AudioTrack? = null
        try {
            val samples = samples()
            track = AudioTrack.Builder().setAudioAttributes(attributes).setTransferMode(AudioTrack.MODE_STATIC)
                .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(samples.size * 2).build()
            track.write(samples, 0, samples.size)
            manager.requestAudioFocus(focus)
            track.play()
            kotlinx.coroutines.delay(SECONDS * 1_000L)
        } catch (e: RuntimeException) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            // La meditación sigue igual, pero callada.
            Log.w("RPHealth", "Sin cuenco: ${e.javaClass.simpleName}")
        } finally {
            manager.abandonAudioFocusRequest(focus)
            track?.release()
        }
    }
}
