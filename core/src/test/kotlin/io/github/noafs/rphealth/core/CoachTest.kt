package io.github.noafs.rphealth.core

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachTest {
    private val engine = Engine(zoneId = ZoneOffset.UTC)
    private val today = LocalDate.of(2027, 1, 20)

    /** Lleva [days] días en la etapa 40 y la persona hace siempre lo mismo. */
    private fun stuck(hero: String, days: Long, day: Map<Metric, Double>): GameState {
        val now = today.atTime(20, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val ledgers = (0L..3L).associate { today.minusDays(it).toString() to DayLedger(metrics = day) }
        return engine.newGame(hero, now, seed = 3).copy(stage = 40, bestStage = 40, checkpoint = 40, bestSince = today.minusDays(days).toString(), xp = engine.stats.xpFor(25), days = ledgers)
    }

    private val rested = mapOf(Metric.STEPS to 8000.0, Metric.SLEEP_MIN to 480.0)

    @Test
    fun `solo aconseja a quien esta atascado`() {
        assertNull(engine.coach.advice(stuck("egida", 0, rested)))
        assertEquals(5, engine.coach.stuckDays(stuck("egida", 5, rested)))
    }

    @Test
    fun `quien no anda necesita andar`() {
        for (hero in engine.content.heroes) assertEquals(Advice.WALK, engine.coach.advice(stuck(hero.id, 5, mapOf(Metric.STEPS to 500.0))))
    }

    @Test
    fun `a cada clase le pide algo suyo`() {
        val sports = mapOf(Attribute.FUERZA to Advice.EXERCISE, Attribute.AGILIDAD to Advice.RUN, Attribute.INTELIGENCIA to Advice.CALM)
        for (hero in engine.content.heroes) {
            val region = engine.content.regions.first { it.id == hero.region }
            val advice = engine.coach.advice(stuck(hero.id, 5, rested))
            assertTrue("${hero.id}: $advice", advice in listOfNotNull(sports[region.main], region.second?.let(sports::get)))
        }
    }

    @Test
    fun `quien ya entrena pero duerme poco necesita dormir`() {
        val s = stuck("egida", 5, rested + (Metric.SLEEP_MIN to 200.0))
        assertEquals(Advice.SLEEP, engine.coach.advice(s.copy(attributePoints = Attribute.entries.associateWith { 5000.0 })))
    }
}
