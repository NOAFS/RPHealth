package io.github.noafs.rphealth.sound

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/** Muestras por segundo. Con ondas tan simples no hace falta más. */
const val RATE = 22_050

/** Las tres voces de una consola de 8 bits: pulso (más nasal cuanto menor es [duty]), triángulo y ruido. */
enum class Wave(val duty: Double) { PULSE(0.5), THIN(0.25), REEDY(0.125), TRIANGLE(0.0), NOISE(0.0) }

/** La altura de una nota como «A4» o «F#5». [shift] la mueve en semitonos. */
fun pitch(note: String, shift: Int = 0): Double {
    val step = NOTES.indexOf(note.dropLast(1))
    require(step >= 0) { "No es una nota: $note" }
    return 440.0 * 2.0.pow((step - 9 + (note.last().digitToInt() - 4) * 12 + shift) / 12.0)
}

val NOTES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

/** Donde se dibuja el sonido. Lo que se pasa del final sigue por el principio, para que al repetirse no se note el corte. */
class Chip(samples: Int, private val loops: Boolean = false) {
    private val out = FloatArray(samples)

    /** Una nota que va de [from] a [to] hercios y se apaga. [fade] más alto la apaga antes. */
    fun tone(wave: Wave, start: Double, seconds: Double, from: Double, to: Double = from, volume: Double, fade: Double = 1.0) {
        val first = (start * RATE).roundToInt()
        val count = (seconds * RATE).toInt()
        var turn = 0.0
        var register = 1
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val before = turn
            turn += (from + (to - from) * t) / RATE
            // El ruido de aquellas consolas: un registro que se mezcla consigo mismo.
            if (wave == Wave.NOISE && turn.toInt() != before.toInt()) register = (register shr 1) or (((register xor (register shr 1)) and 1) shl 14)
            val phase = turn % 1
            val value = when (wave) {
                Wave.TRIANGLE -> 1 - 4 * abs(phase - 0.5)
                Wave.NOISE -> if (register and 1 == 0) 1.0 else -1.0
                // Sin su media: si no, cada nota empieza con un golpe seco.
                else -> (if (phase < wave.duty) 1.0 else -1.0) - (2 * wave.duty - 1)
            }
            // Entra y sale en unos milisegundos, para que no chasquee.
            val edge = minOf(1.0, i / EDGE, (count - i) / EDGE)
            val at = if (loops) (first + i) % out.size else first + i
            if (at < out.size) out[at] += (value * volume * edge * (1 - t).pow(fade)).toFloat()
        }
    }

    /** [peak] es lo más alto que llega, de 0 a 1. */
    fun samples(peak: Double): ShortArray {
        val top = max(1e-6f, out.maxOf { abs(it) })
        return ShortArray(out.size) { (out[it] / top * peak * Short.MAX_VALUE).roundToInt().toShort() }
    }

    private companion object {
        const val EDGE = RATE * 0.004
    }
}
