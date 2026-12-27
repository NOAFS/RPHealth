package io.github.noafs.andanza.core

import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineTest {
    private val engine = Engine(zoneId = ZoneOffset.UTC)
    private val day0 = LocalDate.of(2027, 1, 10)
    private val hour = 3_600_000L
    private val start = day0.atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun date(offset: Int) = day0.plusDays(offset.toLong()).toString()
    private fun game(hero: String = "roble") = engine.newGame(hero, start, seed = 7)
    private fun health(offset: Int, vararg m: Pair<Metric, Double>) = listOf(DayHealth(date(offset), mapOf(*m)))
    private val fullDay = arrayOf(Metric.STEPS to 9000.0, Metric.SLEEP_MIN to 480.0, Metric.FLOORS to 10.0)

    private val levels = mapOf("esencial" to LevelRule(6, true), "importante" to LevelRule(3, false), "opcional" to LevelRule(1, false))
    private fun tasks(offset: Int, essential: Int, important: Int = 0, updated: Long = 1, rest: Boolean = false) = listOf(
        DayTasks(date(offset), listOf(TaskLevel("esencial", "Esencial", 2, essential), TaskLevel("importante", "Importante", 2, important)), rest, updated),
    )

    @Test
    fun `sincronizar dos veces el mismo dia no cuenta doble`() {
        val once = engine.creditHealth(game(), health(0, *fullDay), start)
        assertEquals(once, engine.creditHealth(once, health(0, *fullDay), start))
    }

    @Test
    fun `sumar a trozos da lo mismo que de una vez`() {
        val whole = engine.creditHealth(game(), health(0, Metric.STEPS to 9000.0), start)
        var parts = game()
        for (steps in listOf(1000.0, 4500.0, 9000.0)) parts = engine.creditHealth(parts, health(0, Metric.STEPS to steps), start)
        Attribute.entries.forEach { assertEquals(whole.attributePoints.getValue(it), parts.attributePoints.getValue(it), 1e-6) }
        assertEquals(whole.energy, parts.energy, 1e-6)
    }

    @Test
    fun `los atributos nunca bajan aunque baje el dato`() {
        val high = engine.creditHealth(game(), health(0, *fullDay), start)
        val low = engine.creditHealth(high, health(0, Metric.STEPS to 100.0), start)
        assertEquals(high.attributePoints, low.attributePoints)
    }

    @Test
    fun `hay techo diario`() {
        val a = engine.creditHealth(game(), health(0, Metric.STEPS to 15000.0), start)
        val b = engine.creditHealth(game(), health(0, Metric.STEPS to 60000.0), start)
        assertEquals(a.attributePoints, b.attributePoints)
    }

    @Test
    fun `los dias anteriores a la partida dan atributos pero no energia, y los muy antiguos o futuros nada`() {
        val before = engine.creditHealth(game(), health(-3, *fullDay), start)
        assertTrue(before.attributePoints.getValue(Attribute.VIGOR) > 0)
        assertEquals(game().energy, before.energy, 0.0)
        assertEquals(game(), engine.creditHealth(game(), health(-20, *fullDay), start))
        assertEquals(game(), engine.creditHealth(game(), health(1, *fullDay), start))
    }

    @Test
    fun `sin datos de salud el juego sigue y el heroe acampa sin perder nada`() {
        val s = engine.advance(game(), start + 72 * hour)
        assertEquals(HeroStatus.CAMPING, s.status)
        assertTrue(s.totals.victories > 0)
        assertEquals(date(3), s.lastDate)
        val rested = engine.advance(engine.creditHealth(s, health(3, *fullDay), start + 72 * hour), start + 78 * hour)
        assertTrue(rested.totals.victories > s.totals.victories)
    }

    @Test
    fun `al perder vuelve al ultimo punto de control y conserva lo ganado`() {
        var s = engine.creditHealth(game(), health(0, *fullDay), start)
        var now = start
        while (s.totals.defeats == 0) {
            now += hour / 6
            s = engine.advance(s, now)
        }
        assertEquals(HeroStatus.RESTING, s.status)
        assertEquals(s.checkpoint, s.stage)
        assertEquals(0, s.checkpoint % 5)
        assertTrue(s.bestStage >= s.stage)
        assertTrue(s.gold > 0 || s.temper.isNotEmpty())
    }

    @Test
    fun `avanzar a saltos o de golpe da el mismo resultado dentro de un dia`() {
        val s = engine.creditHealth(game(), health(0, *fullDay), start)
        val once = engine.advance(s, start + 12 * hour)
        val steps = (1..12).fold(s) { acc, h -> engine.advance(acc, start + h * hour) }
        assertEquals(once, steps)
    }

    @Test
    fun `abrir la app una vez a la semana rinde como abrirla cada dia`() {
        val week = (0..6).flatMap { health(it, *fullDay) }
        val end = start + 6 * 24 * hour + 15 * hour
        val weekly = engine.catchUp(game(), week, emptyList(), end)
        val daily = (0..6).fold(game()) { s, d ->
            engine.catchUp(s, week.take(d + 1), emptyList(), start + d * 24 * hour + 15 * hour)
        }
        assertEquals(daily.attributePoints, weekly.attributePoints)
        assertEquals(daily.totals.victories.toDouble(), weekly.totals.victories.toDouble(), daily.totals.victories * 0.2)
    }

    @Test
    fun `atrasar el reloj no regala combates`() {
        val s = engine.advance(game(), start + 5 * hour)
        assertEquals(s, engine.advance(s, start + hour))
        val farFuture = engine.advance(game(), start + 24 * 400 * hour)
        assertEquals(start, engine.advance(farFuture, start).lastTick)
    }

    @Test
    fun `la energia no pasa del tope`() {
        var s = game()
        for (d in 0..3) s = engine.creditHealth(s, health(d, *fullDay), start + 72 * hour)
        s = engine.advance(s.copy(energy = engine.energyCap(s)), start)
        assertTrue(s.energy <= engine.energyCap(s) + 1e-6)
    }

    @Test
    fun `las tareas hacen crecer el poblado y un dia con esenciales pendientes no`() {
        val s = engine.connectTasks(game(), levels)
        assertEquals(6.0, engine.taskGrowth(s, tasks(0, 2).single()), 0.0)
        assertEquals(7.5, engine.taskGrowth(s, tasks(0, 2, 1).single()), 0.0)
        assertEquals(0.0, engine.taskGrowth(s, tasks(0, 1, 2).single()), 0.0)
        assertEquals(0.0, engine.taskGrowth(s, tasks(0, 2, 2, rest = true).single()), 0.0)
        val grown = engine.creditTasks(s, tasks(0, 2, 2), start)
        assertEquals(1, grown.village.levels.values.sum())
        assertEquals(grown, engine.creditTasks(grown, tasks(0, 2, 2), start))
    }

    @Test
    fun `desmarcar una tarea descuenta crecimiento pero no derriba edificios`() {
        val grown = engine.creditTasks(engine.connectTasks(game(), levels), tasks(0, 2, 2), start)
        val undone = engine.creditTasks(grown, tasks(0, 1, 2, updated = 2), start)
        assertEquals(grown.village.levels, undone.village.levels)
        assertEquals(-8.0, undone.village.growth, 1e-9)
        assertEquals("lo antiguo no pisa lo nuevo", undone, engine.creditTasks(undone, tasks(0, 2, 2, updated = 1), start))
    }

    @Test
    fun `sin app de tareas el poblado crece con la actividad`() {
        val s = engine.creditHealth(game(), health(0, *fullDay), start)
        assertEquals(5.0, s.village.growth, 1e-9)
        val connected = engine.creditHealth(engine.connectTasks(game(), levels), health(0, *fullDay), start)
        assertEquals(0.0, connected.village.growth, 0.0)
    }

    @Test
    fun `un nivel de tareas desconocido no rompe nada`() {
        val day = DayTasks(date(0), listOf(TaskLevel("nuevo", "Nuevo", 1, 1)))
        val s = engine.creditTasks(engine.connectTasks(game(), levels), listOf(day), start)
        assertEquals(1.0, s.village.growth, 0.0)
        assertTrue("nuevo" in s.levelRules)
    }

    @Test
    fun `el edificio elegido se construye primero`() {
        var s = engine.connectTasks(engine.chooseBuilding(game(), "atalaya", start), levels)
        s = engine.creditTasks(s, tasks(0, 2, 2), start)
        assertEquals(mapOf("atalaya" to 1), s.village.levels)
        assertEquals(null, s.village.nextChoice)
    }

    @Test
    fun `los encargos se cobran una vez`() {
        val all = Metric.entries.map { it to 500.0 }.toTypedArray() + (Metric.STEPS to 20000.0)
        val s = engine.creditHealth(game(), health(0, *all), start)
        assertEquals(3, s.totals.missions)
        assertEquals(3, engine.creditHealth(s, health(0, *all), start).totals.missions)
    }

    @Test
    fun `la partida se guarda y se recupera igual`() {
        val s = engine.advance(engine.creditHealth(game("zarza"), health(0, *fullDay), start), start + 30 * hour)
        assertEquals(s, Json.decodeFromString(GameState.serializer(), Json.encodeToString(GameState.serializer(), s)))
    }

    @Test
    fun `cada heroe pelea distinto`() {
        val fighters = Content.default.heroes.map { engine.heroFighter(game(it.id)) }
        assertEquals(fighters.size, fighters.map { Triple(it.maxHp, it.attack, it.crit) to it.passive }.toSet().size)
        assertNotEquals(engine.energyPerFight(game("roble")), engine.energyPerFight(game("trocha")), 0.0)
    }

    @Test
    fun `el contenido es coherente`() {
        val c = Content.default
        fun unique(ids: List<String>) = assertEquals(ids.size, ids.toSet().size)
        unique(c.heroes.map { it.id }); unique(c.zones.map { it.id }); unique(c.buildings.map { it.id })
        unique(c.familiars.map { it.id }); unique(c.missions.map { it.id })
        c.zones.forEach { z -> z.familiar?.let { f -> assertTrue(f, c.familiars.any { it.id == f }) } }
        assertEquals(Slot.entries.toSet(), c.gearNames.keys)
        assertEquals("cada atributo se puede entrenar", Attribute.entries.toSet(), c.conversions.map { it.attribute }.toSet())
        assertFalse(c.upkeep.none { it.group == Engine.ACTIVITY_GROUP } || c.upkeep.none { it.group == Engine.REST_GROUP })
    }
}
