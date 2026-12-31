package io.github.noafs.rphealth.core

import java.time.LocalDate

/** El héroe al acabar un día. */
data class GrowthPoint(val date: LocalDate, val growth: Growth)

/** Lo que ha crecido el héroe, día a día. No cambia la partida. */
class Evolution(private val stats: Stats) {
    /**
     * Desde el día antes de empezar hasta hoy, sin repetir los días en que nada cambió si ya son antiguos.
     * Lo entrenado sale de lo que se ganó cada día, así que un dato que llega tarde cuenta en su fecha.
     */
    fun points(s: GameState): List<GrowthPoint> {
        val left = s.attributePoints.toMutableMap()
        fun trained() = Attribute.entries.associateWith { stats.trained(left[it] ?: 0.0) }
        val recent = mutableListOf<Pair<String, Map<Attribute, Int>>>()
        for ((date, day) in s.days.entries.sortedByDescending { it.key }) {
            recent += date to trained()
            day.attributePoints.forEach { (a, v) -> left[a] = (left[a] ?: 0.0) - v }
        }
        // Lo de antes de empezar es de donde sale.
        val ledgers = recent.filter { (date, _) -> date >= s.startDate }.reversed()
        val before = s.growth.toSortedMap().map { (date, g) -> GrowthPoint(LocalDate.parse(date), g) }.ifEmpty {
            val base = recent.firstOrNull { (date, _) -> date < s.startDate }?.second ?: trained()
            val isKnown = (s.days[s.startDate]?.level ?: 0) > 0
            listOf(GrowthPoint(LocalDate.parse(s.startDate).minusDays(1), Growth(if (isKnown) 1 else null, base)))
        }
        var level = before.last().growth.level
        return before + ledgers.map { (date, trained) ->
            // Al volver tras unos días se abren todos a la vez, y los últimos pueden llevar un nivel ya pasado.
            val seen = maxOf(s.days.getValue(date).level, if (date == s.lastDate) stats.level(s) else 0, level ?: 0)
            level = seen.takeIf { it > 0 }
            GrowthPoint(LocalDate.parse(date), Growth(level, trained))
        }
    }

    /** Guarda cómo acabaron los días anteriores a [from], que van a borrarse. Solo los que cambiaron algo. */
    fun keep(s: GameState, from: String): GameState {
        val leaving = s.days.filterKeys { it < from && it >= s.startDate }.values
        if (leaving.isEmpty()) return s
        val old = points(s).filter { it.date.toString() < from }
        return s.copy(practiced = Metric.entries.associateWith { (s.practiced[it] ?: 0) + leaving.count(it) }.filterValues { it > 0 }, growth = old.filterIndexed { i, p -> i == 0 || p.growth != old[i - 1].growth }.associate { it.date.toString() to it.growth })
    }

    /** Días desde [from] en los que hizo algo de [m]. Sin [from], desde que empezó. */
    fun days(s: GameState, m: Metric, from: LocalDate?): Int =
        s.days.filterKeys { it >= (from?.toString() ?: s.startDate) }.values.count(m) + if (from == null) s.practiced[m] ?: 0 else 0

    private fun Collection<DayLedger>.count(m: Metric) = count { (it.metrics[m] ?: 0.0) > 0 }
}
