package io.github.noafs.rphealth.calm

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.delay

/** La respiración guiada. Se suelta el aire más despacio de lo que se toma. Todo va en milisegundos desde el principio. */
object Breath {
    private const val INHALE = 4_000L
    private const val EXHALE = 6_000L

    fun isInhaling(gone: Long) = gone % (INHALE + EXHALE) < INHALE

    /** Lo lleno que está el pecho, de 0 a 1. */
    fun fullness(gone: Long): Float = (gone % (INHALE + EXHALE)).let { if (it < INHALE) it / INHALE.toFloat() else 1 - (it - INHALE) / EXHALE.toFloat() }

    /** Lo que falta para cambiar. */
    fun left(gone: Long): Long = (gone % (INHALE + EXHALE)).let { if (it < INHALE) INHALE - it else INHALE + EXHALE - it }
}

/** Un toque suave para inspirar y dos para espirar, para seguir la respiración con los ojos cerrados. */
class Buzzer(private val vibrator: Vibrator) {
    /** Marca cada cambio hasta que se cancele. */
    suspend fun follow(gone: () -> Long) {
        while (true) {
            val now = gone()
            touch(if (Breath.isInhaling(now)) 1 else 2)
            delay(Breath.left(now))
        }
    }

    private fun touch(times: Int) {
        val beats = (1..times).flatMap { listOf(if (it == 1) 0L else 120L, 70L) }.toLongArray()
        // Sin control de la fuerza, cualquier valor que no sea cero es toda la que hay.
        val effect = VibrationEffect.createWaveform(beats, IntArray(beats.size) { if (it % 2 == 0) 0 else 90 }, -1)
        // Como una alarma: con otro uso, Android puede callarla con la pantalla apagada o con el ahorro de batería.
        if (Build.VERSION.SDK_INT >= 33) vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        else @Suppress("DEPRECATION") vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
    }

    companion object {
        /** null si el teléfono no vibra. */
        fun of(context: Context): Buzzer? {
            val vibrator = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator else context.getSystemService(Vibrator::class.java)
            return vibrator?.takeIf { it.hasVibrator() }?.let(::Buzzer)
        }
    }
}
