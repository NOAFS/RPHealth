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
    private val little = mapOf(Metric.STEPS to 3000.0, Metric.SLEEP_MIN to 360.0, Metric.FLOORS to 2.0)
    private val average = mapOf(Metric.STEPS to 8000.0, Metric.SLEEP_MIN to 430.0, Metric.FLOORS to 8.0, Metric.CARDIO_MIN to 12.0)
    private val active = mapOf(
        Metric.STEPS to 13000.0, Metric.SLEEP_MIN to 460.0, Metric.FLOORS to 20.0,
        Metric.CARDIO_MIN to 35.0, Metric.STRENGTH_MIN to 20.0, Metric.CALM_MIN to 8.0,
    )
    private val storyLength = Content.default.zones.size * Content.default.rules.stagesPerZone

    @Test
    fun `mas actividad llega mas lejos`() {
        val reached = listOf(emptyMap(), little, average, active).map { play(it, "roble", 90).last() }
        assertTrue("$reached", reached.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun `una persona con actividad media termina la historia entre dos y seis meses con cualquier heroe`() {
        for (hero in Content.default.heroes) {
            val stages = play(average, hero.id, 180)
            val day = stages.indexOfFirst { it >= storyLength } + 1
            assertTrue("${hero.name} termina el día $day", day in 60..180)
        }
    }

    @Test
    fun `la primera semana se conoce la segunda zona`() {
        for (hero in Content.default.heroes) assertTrue(hero.name, play(average, hero.id, 7).last() >= Content.default.rules.stagesPerZone)
    }

    /** Etapa más lejana al acabar cada día. */
    private fun play(day: Map<Metric, Double>, hero: String, days: Int): List<Int> {
        val engine = Engine(zoneId = ZoneOffset.UTC)
        val start = LocalDate.of(2027, 1, 1)
        fun at(d: Int, hour: Int) = start.plusDays(d.toLong()).atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        var s = engine.newGame(hero, at(0, 8), seed = 42)
        val stages = (0 until days).map { d ->
            val date = start.plusDays(d.toLong()).toString()
            val sleep = day.filterKeys { it == Metric.SLEEP_MIN }
            s = engine.advance(engine.creditHealth(s, listOf(DayHealth(date, sleep)), at(d, 9)), at(d, 9))
            s = engine.advance(engine.creditHealth(s, listOf(DayHealth(date, day)), at(d, 21)), at(d, 21))
            s.bestStage
        }
        val marks = listOf(1, 3, 7, 14, 30, 60, 90, 180).filter { it <= days }.joinToString { "día $it: ${stages[it - 1]}" }
        println("${day[Metric.STEPS]?.toInt() ?: 0} pasos, $hero: $marks | nivel ${engine.heroLevel(s)}, energía ${s.energy.toInt()}, derrotas ${s.totals.defeats}, poblado ${s.village.levels}")
        return stages
    }
}
