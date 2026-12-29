package io.github.noafs.andanza.core

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlancesTest {
    private val engine = Engine(zoneId = ZoneOffset.UTC)
    private val glances = Glances(engine)
    private val today = LocalDate.of(2027, 3, 20)
    private val now = today.atTime(20, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    /** Días con lo hecho, contando hacia atrás desde hoy. */
    private fun game(vararg days: Pair<Int, Map<Metric, Double>>) = engine.newGame("tejo", now, seed = 7).copy(
        startDate = today.minusDays(65).toString(),
        days = days.associate { (back, metrics) -> today.minusDays(back.toLong()).toString() to DayLedger(metrics) },
    )

    private fun said(s: GameState) = (0..9).map { glances.praise(s, today, it) }.distinct()

    @Test
    fun `las barras acaban hoy y senalan lo grande`() {
        val s = game(0 to mapOf(Metric.STEPS to 15000.0), 1 to mapOf(Metric.RUN_MIN to 80.0, Metric.CALM_MIN to 20.0, Metric.SLEEP_MIN to 450.0)).let { s -> s.copy(days = s.days + (today.toString() to s.days.getValue(today.toString()).copy(marks = setOf(EventKind.LEVEL)))) }
        val bars = glances.bars(s, today, 7)
        assertEquals(7, bars.size)
        assertEquals(DayBar(today, mapOf(Metric.STEPS to 1.0), setOf(EventKind.LEVEL)), bars.last())
        assertEquals(mapOf(Metric.RUN_MIN to 1.0, Metric.CALM_MIN to 0.5), bars[5].parts)
        assertEquals(0.0, bars[0].total, 0.0)
    }

    @Test
    fun `subir de nivel deja marca en su dia`() {
        val s = engine.advance(engine.newGame("tejo", now, seed = 7), now + 40 * 3_600_000L)
        assertTrue(s.days.values.any { EventKind.LEVEL in it.marks })
    }

    @Test
    fun `propone el encargo mas cercano y cuanto falta`() {
        val steps = engine.missionsFor(today.toString()).first { it.metric == Metric.STEPS }
        val line = glances.suggestion(game(0 to mapOf(Metric.STEPS to steps.target - 800)), today)
        assertEquals("Te faltan 800 pasos para el encargo de hoy.", line.text)
        assertFalse(line.quiet.any(Char::isDigit))
    }

    @Test
    fun `recuerda lo que llevas dias sin hacer`() {
        val run = mapOf(Metric.RUN_MIN to 30.0)
        assertEquals("Hace 6 días que no corres. Un rato le da agilidad.", glances.suggestion(game(6 to run, 9 to run), today).text)
        assertFalse("lo de una vez suelta no", "corres" in glances.suggestion(game(6 to run), today).text)
        assertFalse("ni lo que dejó hace mucho", "corres" in glances.suggestion(game(30 to run, 33 to run), today).text)
    }

    @Test
    fun `compara la semana con las de antes y nunca dice nada malo`() {
        val week = { calm: Double, from: Int -> (from..from + 6).map { it to mapOf(Metric.CALM_MIN to calm) } }
        val better = game(*(week(20.0, 0) + (1..8).flatMap { week(10.0, 7 * it) }).toTypedArray())
        assertTrue(said(better).toString(), said(better).any { it.text == "Tu semana con más meditación en dos meses." })
        val three = game(*(week(20.0, 0) + week(10.0, 7) + week(10.0, 14) + week(30.0, 21)).toTypedArray())
        assertTrue(said(three).any { it.text == "Tu semana con más meditación en 3 semanas." })
        val worse = game(*(week(5.0, 0) + week(10.0, 7)).toTypedArray())
        assertTrue(said(worse).none { "semana" in it.text })
    }

    @Test
    fun `lo conseguido se agradece solo a quien ha hecho algo`() {
        fun day(vararg metrics: Pair<Metric, Double>) = game(0 to mapOf(*metrics)).let { s -> s.copy(days = s.days.mapValues { it.value.copy(marks = setOf(EventKind.VICTORY)) }) }
        assertTrue(said(day(Metric.RUN_MIN to 40.0)).any { it.text == "Con tus 40 minutos de carrera, ha caído un jefe." })
        assertTrue(said(day()).none { "jefe" in it.text })
    }

    @Test
    fun `sin nada de hoy cuenta el camino hecho`() {
        val s = game()
        assertEquals("Lleváis 66 días de camino.", said(s).single().text)
        val walked = s.copy(totals = s.totals.copy(habits = mapOf(Metric.STEPS to 730_000.0)))
        assertEquals("Has andado de Madrid a Lisboa.", said(walked).single().text)
    }

    @Test
    fun `lo hecho se suma una sola vez desde que empezo`() {
        val s = engine.newGame("tejo", now, seed = 7)
        val before = DayHealth(today.minusDays(3).toString(), mapOf(Metric.STEPS to 9000.0))
        fun steps(n: Double) = DayHealth(today.toString(), mapOf(Metric.STEPS to n))
        val after = listOf(4000.0, 4000.0, 7000.0).fold(s) { g, n -> engine.creditHealth(g, listOf(before, steps(n)), now) }
        assertEquals(7000.0, after.totals.habits[Metric.STEPS]!!, 1e-9)
    }

    @Test
    fun `ninguna frase discreta lleva cifras`() {
        for (language in Language.entries) {
            val engine = Engine(Content.of(language), ZoneOffset.UTC)
            val glances = Glances(engine)
            val all = Metric.entries.associateWith { 90.0 } + (Metric.STEPS to 9000.0)
            val s = game(0 to all, 5 to all, 8 to all).copy(totals = Totals(habits = Metric.entries.associateWith { 900_000.0 }))
            val lines = (0..11).flatMap { listOf(glances.praise(s, today, it), glances.praise(s.copy(days = emptyMap()), today, it)) } + glances.gained(s, today) + glances.suggestion(s, today)
            for (line in lines) assertFalse(line.quiet, line.quiet.any(Char::isDigit))
        }
    }
}
