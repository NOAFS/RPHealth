package io.github.noafs.andanza.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Lo que puede hacer la persona para que el héroe pase de donde está. */
enum class Advice { WALK, EXERCISE, RUN, CALM, SLEEP }

/** Si el héroe se atasca nadie se lo pone fácil: mira qué le ayudaría más y lo dice. */
class Coach(private val engine: Engine) {
    private val rules = engine.content.rules

    /** Días que lleva sin llegar más lejos. */
    fun stuckDays(s: GameState): Int = s.bestSince?.let { ChronoUnit.DAYS.between(LocalDate.parse(it), LocalDate.parse(s.lastDate)).toInt() } ?: 0

    /** null si no está atascado. */
    fun advice(s: GameState): Advice? {
        if (stuckDays(s) < rules.stuckDays) return null
        if (recentSteps(s) < rules.fewSteps) return Advice.WALK
        val now = margin(s)
        val training = listOf(Metric.EXERCISE_MIN to Advice.EXERCISE, Metric.RUN_MIN to Advice.RUN, Metric.CALM_MIN to Advice.CALM)
            .associate { (metric, advice) -> advice to margin(trained(s, metric)) - now }
        val rested = if (engine.life(s) < 1) mapOf(Advice.SLEEP to margin(s, 1 / engine.life(s)) - now) else emptyMap()
        return (training + rested).maxBy { it.value }.key
    }

    /** Media de pasos de los últimos tres días completos. */
    private fun recentSteps(s: GameState): Double = LocalDate.parse(s.lastDate).let { today ->
        (1L..3L).map { s.days[today.minusDays(it).toString()]?.metrics?.get(Metric.STEPS) ?: 0.0 }.average()
    }

    /** Como estaría tras una semana con tres sesiones de media hora. */
    private fun trained(s: GameState, metric: Metric): GameState {
        val week = engine.stats.earned(mapOf(metric to 30.0)).mapValues { it.value * 3 }
        return s.copy(attributePoints = Attribute.entries.associateWith { (s.attributePoints[it] ?: 0.0) + (week[it] ?: 0.0) })
    }

    /** Lo cerca que está de vencer a quien le cierra el paso: la vida que le sobra, o en negativo la que le queda al otro. */
    private fun margin(s: GameState, health: Double = 1.0): Double {
        val monster = engine.monsterFighter(s.bestStage)
        val hero = engine.heroFighter(s, engine.monsterAt(s.bestStage).style).let { it.copy(maxHp = it.maxHp * health) }
        val rng = Rng(s.bestStage.toLong())
        return (1..FIGHTS).map {
            val turns = mutableListOf<Turn>()
            val result = Combat.fight(hero, hero.maxHp, monster, rng, turns)
            if (result.won) result.hpLeft / hero.maxHp else -turns.last().enemy / monster.maxHp
        }.average()
    }

    private companion object {
        const val FIGHTS = 80
    }
}
