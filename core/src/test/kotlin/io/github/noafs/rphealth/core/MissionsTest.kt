package io.github.noafs.rphealth.core

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MissionsTest {
    private val engine = Engine(zoneId = ZoneOffset.UTC)
    private val today = LocalDate.of(2027, 3, 20)
    private val now = today.atTime(19, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    /** Días con lo hecho, contando hacia atrás desde hoy. */
    private fun game(vararg days: Pair<Int, Map<Metric, Double>>) = engine.newGame("tejo", now, seed = 7).copy(
        startDate = today.minusDays(65).toString(),
        days = days.associate { (back, metrics) -> today.minusDays(back.toLong()).toString() to DayLedger(metrics) },
    )

    /** Todo lo que puede tocarle a quien ha hecho eso, mirando los retos de muchos días distintos con el mismo pasado. */
    private fun offered(s: GameState): Set<Mission> = (0L..60L).flatMap { shift ->
        engine.missionsFor(s.copy(days = s.days.mapKeys { LocalDate.parse(it.key).plusDays(shift).toString() }), today.plusDays(shift))
    }.toSet()

    private fun credit(s: GameState, vararg m: Pair<Metric, Double>) = engine.creditHealth(s, listOf(DayHealth(today.toString(), mapOf(*m))), now)
    private fun only(s: GameState, vararg ids: String) = s.copy(days = s.days + (today.toString() to DayLedger(missions = ids.toList())))
    private fun done(s: GameState) = s.days.getValue(today.toString()).missionsDone

    @Test
    fun `son tres distintos y uno siempre de pasos`() {
        val all = Metric.entries.associateWith { 30.0 } + mapOf(Metric.STEPS to 9000.0, Metric.SLEEP_MIN to 440.0)
        for (s in listOf(game(), game(1 to mapOf(Metric.STEPS to 4000.0)), game(1 to all, 2 to all))) for (d in 0L..60L) {
            val list = engine.missionsFor(s, today.plusDays(d))
            assertEquals(3, list.size)
            assertEquals(Metric.STEPS, list.first().metric)
            assertEquals(3, list.distinctBy { it.metric ?: it.kind }.size)
        }
    }

    @Test
    fun `solo sale lo que hace y en la cantidad que suele o la siguiente`() {
        val days = (1..8).map { it to mapOf(Metric.STEPS to 8500.0, Metric.RUN_MIN to 12.0) }.toTypedArray()
        val ids = offered(game(*days)).map { it.id }.toSet()
        assertEquals(setOf("pasos8", "pasos10", "correr10", "correr20", "racha3"), ids)
        assertTrue(offered(game(*(1..7).map { it to mapOf(Metric.STEPS to 20000.0) }.toTypedArray())).any { it.id == "pasos12" })
    }

    @Test
    fun `lo que lleva una semana sin hacer vuelve con su reto`() {
        val ids = offered(game(9 to mapOf(Metric.CALM_MIN to 20.0))).map { it.id }
        assertTrue("$ids", "volver-calma" in ids && ids.none { it.startsWith("calma") })
        assertFalse("volver-calma" in offered(game(40 to mapOf(Metric.CALM_MIN to 20.0))).map { it.id })
    }

    @Test
    fun `los ratos del dia se suman`() {
        fun run(hour: Int) = Session(Metric.RUN_MIN, today.atTime(hour, 0).toInstant(ZoneOffset.UTC), today.atTime(hour, 10).toInstant(ZoneOffset.UTC))
        fun minutes(vararg s: Session) = minutesPerDay(s.toList(), ZoneOffset.UTC).getValue(today).getValue(Metric.RUN_MIN)
        val s = only(game(), "pasos5", "correr20", "dormir7")
        val once = credit(s, Metric.RUN_MIN to minutes(run(8)))
        assertEquals(emptySet<String>(), done(once))
        assertEquals(setOf("correr20"), done(credit(once, Metric.RUN_MIN to minutes(run(8), run(18)))))
        assertEquals(setOf("correr10"), done(credit(only(game(), "pasos5", "correr10", "dormir7"), Metric.RUN_MIN to minutes(run(8), run(18)))))
    }

    @Test
    fun `los de hoy no cambian con lo que se va haciendo`() {
        val s = credit(game(1 to mapOf(Metric.STEPS to 6000.0)), Metric.STEPS to 100.0)
        val first = engine.missionsFor(s, today)
        val more = credit(s, Metric.STEPS to 14000.0, Metric.CALM_MIN to 30.0, Metric.RUN_MIN to 40.0)
        assertEquals(first, engine.missionsFor(more, today))
        assertEquals(first, engine.missionsFor(engine.creditHealth(more, listOf(DayHealth(today.minusDays(1).toString(), mapOf(Metric.READING_PAGES to 50.0))), now), today))
    }

    @Test
    fun `tres dias seguidos moviendose`() {
        val walk = mapOf(Metric.STEPS to 5200.0)
        val sport = mapOf(Metric.EXERCISE_MIN to 12.0, Metric.RUN_MIN to 8.0)
        assertTrue(offered(game(1 to walk, 2 to sport)).any { it.id == "racha3" })
        assertFalse("ayer paró y hoy no puede acabarla", offered(game(2 to walk, 3 to sport)).any { it.id == "racha3" })
        val s = only(game(1 to walk, 2 to sport), "pasos12", "racha3", "dormir8")
        val m = engine.missionsFor(s, today)[1]
        assertEquals(Progress(2.0, 3.0), engine.missions.progress(s, m, today))
        assertEquals(setOf("racha3"), done(credit(s, Metric.STEPS to 5000.0)))
    }

    @Test
    fun `las tareas cuentan al acabarlas todas y solo si las hay`() {
        fun day(back: Long, essential: Int, due: Int = 2, rest: Boolean = false) =
            DayTasks(today.minusDays(back).toString(), listOf(TaskLevel("essential", "Esencial", due, essential), TaskLevel("important", "Importante", 1, 0)), rest)
        val linked = engine.connectTasks(game(), emptyMap(), now).copy(tasksSince = today.minusDays(5).toString())
        val before = engine.creditTasks(linked, listOf(day(1, 1)), now)
        assertTrue(offered(before).map { it.id }.containsAll(listOf("esenciales", "importantes")))
        assertFalse(offered(before.copy(tasksEnabled = false)).any { it.kind == MissionKind.TASKS })

        val s = only(before, "pasos12", "esenciales", "dormir8")
        val half = engine.creditTasks(s, listOf(day(0, 1)), now)
        assertEquals(emptySet<String>(), done(half))
        val all = engine.creditTasks(half, listOf(day(0, 2)), now)
        assertEquals(setOf("esenciales"), done(all))
        val again = engine.creditTasks(engine.creditTasks(all, listOf(day(0, 1)), now), listOf(day(0, 2)), now)
        assertEquals("desmarcar y volver a marcar no paga dos veces", all.gold, again.gold)

        val resting = engine.creditTasks(s, listOf(day(0, 2, rest = true)), now)
        assertEquals("descansando también se cobra", setOf("esenciales"), done(resting))
        val nothing = engine.creditTasks(s, listOf(day(0, 0, due = 0, rest = true)), now)
        assertEquals(3, engine.missionsFor(nothing, today).size)
        assertTrue("un día sin esas tareas cambia ese reto por otro", engine.missionsFor(nothing, today).none { it.id == "esenciales" })
    }

    @Test
    fun `a mas cantidad mas premio`() {
        for ((metric, list) in Content.default.missions.filter { it.kind == MissionKind.DAILY }.groupBy { it.metric }) {
            val sorted = list.sortedBy { it.target }
            assertTrue("$metric", sorted.zipWithNext().all { (a, b) -> a.gold < b.gold && a.iron < b.iron })
            assertTrue("$metric", metric!! in Content.default.rules.habitDone)
        }
    }
}
