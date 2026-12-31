package io.github.noafs.rphealth.core

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** El nivel del héroe y sus tres stats. El nivel sale de los combates; las stats, de entrenar y de un punto por nivel. */
class Stats(private val content: Content) {
    private val rules = content.rules

    fun level(s: GameState): Int = 1 + ((s.xp / rules.levelCurveBase).pow(1 / rules.levelCurvePower) + 1e-9).toInt()
    fun xpFor(level: Int): Double = rules.levelCurveBase * (level - 1).toDouble().pow(rules.levelCurvePower)

    /** Cuánto lleva del nivel siguiente, de 0 a 1. */
    fun progress(s: GameState): Double = level(s).let { ((s.xp - xpFor(it)) / (xpFor(it + 1) - xpFor(it))).coerceIn(0.0, 1.0) }

    /** Experiencia por ganar en [stage]. */
    fun xpFrom(stage: Int, isBoss: Boolean): Double = (rules.xpBase + rules.xpPerStage * stage) * if (isBoss) rules.xpBoss else 1.0

    /** La clase del personaje, que dice adónde van los puntos que nadie reparte. */
    fun calling(s: GameState): Region = content.hero(s.heroId).region.let { id -> content.regions.first { it.id == id } }

    /** Puntos de nivel sin repartir a mano. */
    fun spare(s: GameState): Int = max(0, level(s) - 1 - s.given.values.sum())

    /** Lo que ha subido entrenando. */
    fun trained(points: Double): Int = ((points / rules.attributeCurveBase).pow(1 / rules.attributeCurvePower) + 1e-9).toInt()
    fun pointsFor(level: Int): Double = rules.attributeCurveBase * level.toDouble().pow(rules.attributeCurvePower)

    fun of(s: GameState, a: Attribute): Int =
        trained(s.attributePoints[a] ?: 0.0) + (s.given[a] ?: 0) + if (calling(s).main == a) spare(s) else 0

    /** Las stats que cuentan para las armas de [r]: dos partes de la principal y una de la segunda. */
    fun fit(s: GameState, r: Region): Double = r.second?.let { (2.0 * of(s, r.main) + of(s, it)) / 3 } ?: of(s, r.main).toDouble()

    /** Lo que suman las stats al golpe de un arma de [r]. */
    fun power(s: GameState, r: Region): Double = fit(s, r) * if (r.second == null) rules.purePower else rules.mixedPower

    fun affinity(s: GameState, r: Region): Affinity = when {
        fit(s, r) < need(s, Affinity.NORMAL) -> Affinity.LOW
        fit(s, r) < need(s, Affinity.HIGH) -> Affinity.NORMAL
        else -> Affinity.HIGH
    }

    /** Se compara con el nivel, así que el listón sube con el héroe. */
    private fun need(s: GameState, to: Affinity): Double = level(s) * when (to) {
        Affinity.LOW -> 0.0
        Affinity.NORMAL -> rules.affinityFrom
        Affinity.HIGH -> rules.affinityHigh
    }

    /** Cuánto le falta de cada stat para manejar un arma de [r] como dice [to], si solo subiera esa. */
    fun missing(s: GameState, r: Region, to: Affinity): Map<Attribute, Int> {
        val gap = need(s, to) - fit(s, r)
        if (gap <= 0) return emptyMap()
        fun points(share: Double) = ceil(gap / share - 1e-9).toInt()
        return r.second?.let { mapOf(r.main to points(2.0 / 3), it to points(1.0 / 3)) } ?: mapOf(r.main to points(1.0))
    }

    /** Pone o quita puntos de nivel en una stat. */
    fun give(s: GameState, a: Attribute, amount: Int): GameState {
        val now = s.given[a] ?: 0
        val next = amount.coerceIn(0, now + spare(s))
        return s.copy(given = if (next == 0) s.given - a else s.given + (a to next))
    }

    /** Parte de su vida que tiene hoy según lo dormido. */
    fun life(s: GameState, minutes: Double?): Double {
        if (minutes == null || minutes <= 0) return s.noSleepLife / 100.0
        val points = rules.sleep
        val above = points.indexOfFirst { it.minutes >= minutes }
        if (above == 0) return points.first().life
        if (above < 0) return points.last().life
        val (from, to) = points[above - 1] to points[above]
        return from.life + (to.life - from.life) * (minutes - from.minutes) / (to.minutes - from.minutes)
    }

    fun stepEnergy(metrics: Map<Metric, Double>): Double = min(metrics[Metric.STEPS] ?: 0.0, rules.stepsCap) / rules.stepsPerEnergy
    val stepEnergyMax: Double get() = rules.stepsCap / rules.stepsPerEnergy

    /** De 0 a 1, lo que se ha movido ese día. */
    fun activity(metrics: Map<Metric, Double>): Double = rules.activeDay.maxOf { (m, full) -> min(1.0, (metrics[m] ?: 0.0) / full) }

    /** Lo que vale para las stats lo hecho en un día. */
    fun earned(metrics: Map<Metric, Double>): Map<Attribute, Double> = Attribute.entries.associateWith { a ->
        content.conversions.filter { it.attribute == a }.sumOf { min(metrics[it.metric] ?: 0.0, it.dailyCap) / it.per * it.points }
    }
}
