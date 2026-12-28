package io.github.noafs.andanza.core

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Juega meses enteros con varios perfiles para que un cambio en content.json no rompa el ritmo del juego.
 * Con `./gradlew :core:test --tests '*BalanceTest*' -i` se ve el progreso de cada perfil.
 */
class BalanceTest {
    private val little = mapOf(Metric.STEPS to 3000.0, Metric.SLEEP_MIN to 360.0)
    private val average = mapOf(Metric.STEPS to 8000.0, Metric.SLEEP_MIN to 430.0, Metric.EXERCISE_MIN to 8.0, Metric.RUN_MIN to 6.0, Metric.CALM_MIN to 4.0)
    private val active = mapOf(
        Metric.STEPS to 13000.0, Metric.SLEEP_MIN to 460.0,
        Metric.RUN_MIN to 35.0, Metric.EXERCISE_MIN to 20.0, Metric.CALM_MIN to 8.0,
    )
    private val storyLength = Content.default.zones.size * Content.default.rules.stagesPerZone

    @Test
    fun `mas actividad llega mas lejos`() {
        val reached = listOf(emptyMap(), little, average, active).map { play(it, "egida", 90).last() }
        assertTrue("$reached", reached.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun `una persona con actividad media termina la historia entre dos y seis meses con cualquier heroe`() {
        for (hero in Content.default.heroes) {
            val stages = play(average, hero.id, 180)
            val day = stages.indexOfFirst { it >= storyLength } + 1
            assertTrue("${hero.id} termina el día $day", day in 60..180)
        }
    }

    @Test
    fun `la primera semana se conoce la segunda zona`() {
        for (hero in Content.default.heroes) assertTrue(hero.id, play(average, hero.id, 7).last() >= Content.default.rules.stagesPerZone)
    }

    @Test
    fun `entrenar lo suyo se nota en cada clase`() {
        val sports = mapOf(Attribute.FUERZA to Metric.EXERCISE_MIN, Attribute.AGILIDAD to Metric.RUN_MIN, Attribute.INTELIGENCIA to Metric.CALM_MIN)
        val walks = mapOf(Metric.STEPS to 8000.0, Metric.SLEEP_MIN to 430.0)
        for (hero in Content.default.heroes) {
            val region = Content.default.regions.first { it.id == hero.region }
            fun far(more: Map<Metric, Double>) = (1..3).map { play(walks + more, hero.id, 60, seed = it * 977L).takeLast(30).average() }.average()
            val trained = far(mapOf(sports.getValue(region.main) to 30.0))
            val idle = far(emptyMap())
            assertTrue("${hero.id}: entrenando $trained, solo andando $idle", trained > idle * 1.1)
        }
    }

    @Test
    fun `ningun peso deja atras a un personaje`() {
        for (hero in Content.default.heroes) {
            val reached = Weight.entries.associateWith { w -> (1..4).map { play(average, hero.id, 60, w, it * 977L).takeLast(30).average() }.average() }
            assertTrue("${hero.id}: $reached", reached.values.min() >= reached.values.max() * 0.8)
        }
    }

    /** Etapa más lejana al acabar cada día. */
    private fun play(day: Map<Metric, Double>, hero: String, days: Int, wears: Weight? = null, seed: Long = 42): List<Int> {
        val engine = Engine(zoneId = ZoneOffset.UTC)
        val start = LocalDate.of(2027, 1, 1)
        fun at(d: Int, hour: Int) = start.plusDays(d.toLong()).atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        var s = engine.wear(engine.newGame(hero, at(0, 8), seed = seed), wears)
        val stages = (0 until days).map { d ->
            val date = start.plusDays(d.toLong()).toString()
            val sleep = day.filterKeys { it == Metric.SLEEP_MIN }
            s = engine.advance(engine.creditHealth(s, listOf(DayHealth(date, sleep)), at(d, 9)), at(d, 9))
            s = engine.advance(engine.creditHealth(s, listOf(DayHealth(date, day)), at(d, 21)), at(d, 21))
            s.bestStage
        }
        val marks = listOf(1, 3, 7, 14, 30, 60, 90, 180).filter { it <= days }.joinToString { "día $it: ${stages[it - 1]}" }
        println("${day[Metric.STEPS]?.toInt() ?: 0} pasos, $hero: $marks | nivel ${engine.heroLevel(s)}, energía ${s.energy.toInt()}, derrotas ${s.totals.defeats}, poblado ${s.village.levels}, ropa ${wears ?: "suya"} ${s.gear.mapValues { "${it.value.rarity}/${it.value.level}" }}, profesiones ${engine.trades.workers(s).map { (b, n) -> "${b.id} ${engine.trades.level(s, n, b)}" }}, almacén ${s.store.mapValues { it.value.toInt() }}, pociones ${s.potions}, flechas ${s.arrows}, encantos ${s.enchants}")
        return stages
    }
}
