package io.github.noafs.rphealth.calm

import android.content.SharedPreferences
import android.os.SystemClock
import kotlin.math.min
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Un rato de meditación en marcha. [planned] son minutos, o 0 si es libre. [since] es la hora del reloj que nunca salta. */
data class Round(val start: Long, val planned: Int, val isGuided: Boolean, val since: Long) {
    /** Lo que dura como mucho, en milisegundos. */
    val length get() = (if (planned > 0) planned else Meditation.LONGEST) * 60_000L
}

/**
 * La meditación hecha aquí. Mientras dura se apunta en el teléfono hasta dónde ha llegado: si Android cierra el juego a la mitad,
 * al volver cuenta lo que se hizo. [onDone] recibe cuándo empezó y cuándo acabó, si ha sido al menos un minuto.
 */
class Meditation(
    private val notes: SharedPreferences,
    private val clock: () -> Long = System::currentTimeMillis,
    private val ticks: () -> Long = SystemClock::elapsedRealtime,
    private val onDone: (Long, Long) -> Unit,
) {
    private val mutableRound = MutableStateFlow<Round?>(null)
    val round = mutableRound.asStateFlow()

    /** Los minutos enteros del último rato, hasta que la persona lo cierre. */
    private val mutableDone = MutableStateFlow<Int?>(null)
    val done = mutableDone.asStateFlow()

    fun gone(r: Round): Long = min(ticks() - r.since, r.length)

    @Synchronized
    fun begin(planned: Int, isGuided: Boolean) {
        if (mutableRound.value != null) return
        val r = Round(clock(), planned, isGuided, ticks())
        notes.edit().putLong(START, r.start).putLong(REACHED, 0).apply()
        mutableDone.value = null
        mutableRound.value = r
    }

    /** Apunta hasta dónde va. */
    @Synchronized
    fun mark() { mutableRound.value?.let { notes.edit().putLong(REACHED, gone(it)).apply() } }

    @Synchronized
    fun end() {
        val r = mutableRound.value ?: return
        mutableRound.value = null
        finish(r.start, gone(r))
    }

    /** Lo que se quedó a medias porque Android cerró el juego. */
    @Synchronized
    fun recover() {
        if (mutableRound.value == null && START in notes) finish(notes.getLong(START, 0), notes.getLong(REACHED, 0))
    }

    fun dismiss() { mutableDone.value = null }

    private fun finish(start: Long, lasted: Long) {
        notes.edit().remove(START).remove(REACHED).apply()
        mutableDone.value = (lasted / 60_000).toInt()
        if (lasted >= 60_000) onDone(start, start + lasted)
    }

    companion object {
        val CHOICES = listOf(5, 10, 15, 0)

        /** En minutos. La libre acaba sola aquí, por si alguien se queda dormido. */
        const val LONGEST = 120
        private const val START = "empieza"
        private const val REACHED = "llega"
    }
}
