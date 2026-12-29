package io.github.noafs.rphealth.core

import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

/** Cuánto lleva de un reto. Con [target] a cero aún no se sabe qué hace falta. */
data class Progress(val now: Double, val target: Double) {
    val isDone get() = target > 0 && now >= target
    val share get() = if (target > 0) min(1.0, now / target) else 0.0
}

/** Los retos de cada día: tres, uno siempre de pasos, y de lo que la persona hace de verdad. */
class Missions(private val content: Content) {
    private val rules = content.rules
    private val byId = content.missions.associateBy { it.id }

    fun of(s: GameState, date: LocalDate): List<Mission> {
        val day = s.days[date.toString()]
        val kept = day?.missions.orEmpty().mapNotNull(byId::get).filter { it.id in day!!.missionsDone || isPossible(s, it, day) }
        if (kept.size >= COUNT) return kept
        return (kept + choices(s, date).filter { isPossible(s, it, day) }).distinctBy(::about).take(COUNT)
    }

    /** Dos retos de lo mismo no salen el mismo día. */
    private fun about(m: Mission): Any = m.metric ?: m.kind

    /** Un día sin tareas de esas no puede pedir que se acaben. */
    private fun isPossible(s: GameState, m: Mission, day: DayLedger?): Boolean =
        m.kind != MissionKind.TASKS || s.tasksEnabled && day?.tasks.let { it == null || due(it, m) > 0 }

    private fun due(tasks: DayTasks, m: Mission): Int = if (tasks.rest) 0 else tasks.levels.filter { it.id in m.levels }.sumOf { it.due }

    /** De lo que ha hecho antes de [date], por orden de preferencia. */
    private fun choices(s: GameState, date: LocalDate): List<Mission> {
        val rng = Rng(date.toEpochDay() * 7919)
        fun before(m: Metric, days: IntRange) = days.mapNotNull { back -> s.days[date.minusDays(back.toLong()).toString()]?.metrics?.get(m)?.takeIf { it > 0 } }
        val others = Metric.entries.filter { it != Metric.STEPS }.mapNotNull { m ->
            if (before(m, LATELY).isNotEmpty()) amount(m, before(m, HISTORY), rng)
            else if (before(m, HISTORY).isNotEmpty()) content.missions.firstOrNull { it.kind == MissionKind.AGAIN && it.metric == m }
            else null
        } + listOfNotNull(streak(s, date), tasks(s, date, rng))
        // A quien solo anda, o acaba de llegar, le faltan retos: se completa con lo más llevadero.
        return listOf(amount(Metric.STEPS, before(Metric.STEPS, HISTORY), rng)) + others.map { it to rng.nextLong() }.sortedBy { it.second }.map { it.first } +
            listOf(Metric.SLEEP_MIN, Metric.EXERCISE_MIN).map { daily(it).first() }
    }

    private fun daily(m: Metric) = content.missions.filter { it.kind == MissionKind.DAILY && it.metric == m }.sortedBy { it.target }

    /** Dos de cada tres veces, lo que suele hacer. La otra, el paso siguiente. */
    private fun amount(m: Metric, before: List<Double>, rng: Rng): Mission {
        val all = daily(m)
        val usual = before.sorted().getOrNull(before.size / 2) ?: all.first().target
        val same = all.lastOrNull { it.target <= usual }
        val next = all.firstOrNull { it.target > usual }
        return if (rng.nextInt(3) > 0) same ?: next!! else next ?: same!!
    }

    /** Sale cuando hoy puede acabarla, y no vuelve a salir hasta que junta otros tantos días. */
    private fun streak(s: GameState, date: LocalDate): Mission? = content.missions.firstOrNull { it.kind == MissionKind.STREAK }
        ?.takeIf { (row(s, date.minusDays(1), HISTORY.last) + 1) % it.target.toInt() == 0 }

    private fun tasks(s: GameState, date: LocalDate, rng: Rng): Mission? {
        val last = LATELY.firstNotNullOfOrNull { back -> s.days[date.minusDays(back.toLong()).toString()]?.tasks?.takeIf { !it.rest } } ?: s.days[date.toString()]?.tasks ?: return null
        val all = content.missions.filter { m -> m.kind == MissionKind.TASKS && m.levels.all { id -> last.levels.any { it.id == id && it.due > 0 } } }
        return if (all.isEmpty()) null else all[rng.nextInt(all.size)]
    }

    /** De 0 a 1, lo que lleva para que ese día cuente como moverse. */
    private fun moved(s: GameState, date: LocalDate): Double {
        val metrics = s.days[date.toString()]?.metrics.orEmpty()
        val minutes = (metrics[Metric.EXERCISE_MIN] ?: 0.0) + (metrics[Metric.RUN_MIN] ?: 0.0)
        return min(1.0, max((metrics[Metric.STEPS] ?: 0.0) / rules.movedSteps, minutes / rules.movedMinutes))
    }

    /** Días seguidos moviéndose que acaban en [date], hasta [most]. */
    private fun row(s: GameState, date: LocalDate, most: Int): Int = (0 until most).takeWhile { moved(s, date.minusDays(it.toLong())) >= 1 }.size

    fun progress(s: GameState, m: Mission, date: LocalDate): Progress {
        val day = s.days[date.toString()]
        return when (m.kind) {
            MissionKind.DAILY, MissionKind.AGAIN -> Progress(day?.metrics?.get(m.metric) ?: 0.0, m.target)
            // Mientras hoy no se haya movido, valen los días que ya lleva.
            MissionKind.STREAK -> Progress((if (moved(s, date) >= 1) row(s, date, m.target.toInt()) else row(s, date.minusDays(1), m.target.toInt() - 1)).toDouble(), m.target)
            MissionKind.TASKS -> day?.tasks?.let { t -> Progress(t.levels.filter { it.id in m.levels }.sumOf { min(it.done, it.due) }.toDouble(), due(t, m).toDouble()) } ?: Progress(0.0, 0.0)
        }
    }

    /** De 0 a 1, lo que lleva hecho de lo que le toca hoy. */
    fun share(s: GameState, m: Mission, date: LocalDate): Double = if (m.kind == MissionKind.STREAK) moved(s, date) else progress(s, m, date).share

    private companion object {
        const val COUNT = 3

        /** Días hacia atrás en los que algo cuenta como que lo hace, y en los que se mira cuánto suele hacer. */
        val LATELY = 1..7
        val HISTORY = 1..28
    }
}
