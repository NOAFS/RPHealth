package io.github.noafs.rphealth.core

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EvolutionTest {
    private val engine = Engine(zoneId = ZoneOffset.UTC)
    private val day0 = LocalDate.of(2027, 1, 1)
    private fun at(d: Int, hour: Int) = day0.plusDays(d.toLong()).atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val busy = mapOf(Metric.STEPS to 9_000.0, Metric.SLEEP_MIN to 450.0, Metric.EXERCISE_MIN to 40.0, Metric.CALM_MIN to 10.0)

    private fun play(from: GameState, days: IntRange, each: (Int, GameState) -> Unit = { _, _ -> }): GameState = days.fold(from) { s, d ->
        engine.advance(engine.creditHealth(s, listOf(DayHealth(day0.plusDays(d.toLong()).toString(), busy)), at(d, 21)), at(d, 23) + 3_540_000L).also { each(d, it) }
    }

    private fun trained(s: GameState) = Attribute.entries.associateWith { engine.stats.trained(s.attributePoints[it] ?: 0.0) }

    @Test
    fun `cuenta lo mismo que se vio cada dia, tambien lo que ya no esta en los dias`() {
        val seen = mutableMapOf<LocalDate, Growth>()
        val s = play(engine.newGame("egida", at(0, 8), seed = 7), 0..99) { d, g -> seen[day0.plusDays(d.toLong())] = Growth(engine.heroLevel(g), trained(g)) }
        assertTrue(s.days.size < 80 && s.growth.isNotEmpty())
        val points = engine.evolution.points(s)
        assertEquals(points.map { it.date }.sorted(), points.map { it.date })
        assertEquals(GrowthPoint(day0.minusDays(1), Growth(1, trained(GameState(startDate = "", lastTick = 0, lastDate = "", rng = 0, heroId = "", heroName = "", energy = 0.0)))), points.first())
        for ((date, growth) in seen) assertEquals("$date", growth, points.last { it.date <= date }.growth)
        // Lo antiguo se guarda solo cuando cambia, y sin datos de salud.
        assertTrue(s.growth.values.zipWithNext().all { (a, b) -> a != b })
        assertEquals(listOf(100, 100, 0), listOf(Metric.EXERCISE_MIN, Metric.CALM_MIN, Metric.RUN_MIN).map { engine.evolution.days(s, it, null) })
        assertEquals(7, engine.evolution.days(s, Metric.CALM_MIN, day0.plusDays(93)))
    }

    @Test
    fun `lo que llega tarde sube en su dia`() {
        val s = play(engine.newGame("egida", at(0, 8), seed = 7), 0..4)
        val late = day0.plusDays(1)
        val more = engine.creditHealth(s, listOf(DayHealth(late.toString(), busy + (Metric.RUN_MIN to 60.0))), at(4, 23) + 3_540_000L)
        fun agility(g: GameState, date: LocalDate) = engine.evolution.points(g).last { it.date <= date }.growth.trained.getValue(Attribute.AGILIDAD)
        assertEquals(0, agility(more, late.minusDays(1)))
        assertTrue(agility(more, late) > agility(s, late))
    }

    @Test
    fun `volver tras unos dias no hace bajar el nivel`() {
        val s = engine.advance(play(engine.newGame("egida", at(0, 8), seed = 7), 0..1), at(6, 21))
        val levels = engine.evolution.points(s).mapNotNull { it.growth.level }
        assertEquals(levels.sorted(), levels)
        assertEquals(engine.heroLevel(s), levels.last())
    }

    @Test
    fun `los hitos no se borran`() {
        val s = play(engine.newGame("egida", at(0, 8), seed = 7), 0..99)
        val levels = s.chronicle.filter { it.kind == EventKind.LEVEL }
        assertTrue(levels.first().text, levels.first().text.endsWith("sube al nivel 2.") && levels.last().text.endsWith(" ${engine.heroLevel(s)}."))
        assertTrue(s.chronicle.count { it.kind == EventKind.LEARN } >= s.regions.values.sumOf { it.learned.size } - 1)
    }
}
