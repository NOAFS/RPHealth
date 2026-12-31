package io.github.noafs.rphealth.core

import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineTest {
    private val engine = Engine(zoneId = ZoneOffset.UTC)
    private val day0 = LocalDate.of(2027, 1, 10)
    private val hour = 3_600_000L
    private val start = day0.atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun date(offset: Int) = day0.plusDays(offset.toLong()).toString()
    private fun game(hero: String = "egida") = engine.newGame(hero, start, seed = 7)
    private fun health(offset: Int, vararg m: Pair<Metric, Double>) = listOf(DayHealth(date(offset), mapOf(*m)))
    private val fullDay = arrayOf(Metric.STEPS to 9000.0, Metric.EXERCISE_MIN to 30.0, Metric.RUN_MIN to 10.0, Metric.SLEEP_MIN to 480.0)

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
        fun day(steps: Double, minutes: Double) = engine.creditHealth(game(), health(0, Metric.STEPS to steps, Metric.EXERCISE_MIN to minutes), start)
        val a = day(15_000.0, 90.0)
        val b = day(60_000.0, 600.0)
        assertEquals(a.attributePoints, b.attributePoints)
        assertEquals(a.energy, b.energy, 0.0)
    }

    @Test
    fun `los dias anteriores a la partida dan stats pero no energia, y los muy antiguos o futuros nada`() {
        val before = engine.creditHealth(game(), health(-3, *fullDay), start)
        assertTrue(before.attributePoints.getValue(Attribute.FUERZA) > 0)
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
        assertTrue(s.totals.goldEarned > 0)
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
        s = engine.advance(s.copy(energy = engine.energyCap), start)
        assertTrue(s.energy <= engine.energyCap + 1e-6)
    }

    @Test
    fun `las tareas hacen crecer el poblado y un dia con esenciales pendientes no`() {
        val s = engine.connectTasks(game(), levels, start)
        assertEquals(6.0, engine.taskGrowth(s, tasks(0, 2).single()), 0.0)
        assertEquals(7.5, engine.taskGrowth(s, tasks(0, 2, 1).single()), 0.0)
        assertEquals(0.0, engine.taskGrowth(s, tasks(0, 1, 2).single()), 0.0)
        assertEquals("un descanso no exige nada y lo hecho suma", 4.5, engine.taskGrowth(s, tasks(0, 1, 1, rest = true).single()), 0.0)
        assertEquals(0.0, engine.taskGrowth(s, tasks(0, 0, 0, rest = true).single()), 0.0)
        assertEquals(mapOf("esencial" to 1), engine.stillNeeded(s, tasks(0, 1, 2).single()).mapKeys { it.key.id })
        assertTrue(engine.stillNeeded(s, tasks(0, 1, 2, rest = true).single()).isEmpty())
        val grown = engine.creditTasks(s, tasks(0, 2, 2), start)
        assertEquals(1, grown.village.levels.values.sum())
        assertEquals(grown, engine.creditTasks(grown, tasks(0, 2, 2), start))
    }

    @Test
    fun `el margen perdona alguna imprescindible, redondeando hacia arriba`() {
        fun needed(margin: Int) = listOf(1, 2, 3, 6, 10, 11, 20).map(LevelRule(6, true, margin)::needed)
        assertEquals(listOf(1, 2, 3, 6, 10, 11, 20), needed(0))
        assertEquals("apagado si no se pide", 0, LevelRule(6, true).margin)
        assertEquals("con 6 basta con 5", listOf(1, 1, 2, 5, 9, 9, 18), needed(10))
        assertEquals("nunca menos de la mitad", listOf(1, 1, 2, 3, 5, 6, 10), needed(50))
        assertEquals(needed(50), needed(100))

        val s = engine.connectTasks(game(), mapOf("e" to LevelRule(6, true, margin = 10)), start)
        fun growth(done: Int) = engine.taskGrowth(s, DayTasks(day0.toString(), listOf(TaskLevel("e", "Esencial", 6, done))))
        assertEquals("lo que falta no se regala", 5.0, growth(5), 1e-9)
        assertEquals(0.0, growth(4), 0.0)
    }

    @Test
    fun `desmarcar una tarea quita lo que crecio el poblado y marcarla lo devuelve`() {
        val new = engine.connectTasks(game(), levels, start)
        val grown = engine.creditTasks(new, tasks(0, 2, 2), start)
        val undone = engine.creditTasks(grown, tasks(0, 1, 2, updated = 2), start)
        assertEquals("lo levantado ese día se deshace", emptyMap<String, Int>(), undone.village.levels)
        assertEquals(0.0, undone.village.growth, 1e-9)
        assertTrue(undone.chronicle.any { "Has desmarcado algo" in it.text })
        assertEquals(grown.village, engine.creditTasks(undone, tasks(0, 2, 2, updated = 3), start).village)

        val later = start + 24 * hour
        val next = engine.creditTasks(grown, tasks(1, 2, 2), later)
        val old = engine.creditTasks(next, tasks(0, 1, 2, updated = 2), later)
        assertEquals("lo de otro día queda a deber", next.village.growth - 9, old.village.growth, 1e-9)
        assertEquals("una tarea nueva sin hacer no es desmarcar", grown.village.levels, engine.creditTasks(grown, listOf(tasks(0, 2, 2).single().let { d -> d.copy(levels = d.levels.map { it.copy(due = 3) }) }), start).village.levels)
    }

    @Test
    fun `sin app de tareas el poblado crece con la actividad`() {
        val s = engine.creditHealth(game(), health(0, *fullDay), start)
        assertEquals(5.0, s.village.growth, 1e-9)
        val connected = engine.creditHealth(engine.connectTasks(game(), levels, start), health(0, *fullDay), start)
        assertEquals(0.0, connected.village.growth, 0.0)
    }

    @Test
    fun `conectar tareas no quita lo ganado moviendose ni cuenta dias anteriores`() {
        val later = start + 48 * hour
        var s = engine.catchUp(game(), health(0, *fullDay) + health(2, *fullDay), emptyList(), later)
        val before = s.village
        s = engine.connectTasks(s, levels, later)
        s = engine.creditTasks(s, tasks(0, 2, 2) + tasks(1, 2, 2) + tasks(2, 0), later)
        assertEquals(before, s.village)
        s = engine.creditTasks(s, tasks(2, 2, 2, updated = 2), later)
        assertEquals(9.0, s.days.getValue(date(2)).villageGrowth, 1e-9)
        assertEquals(5.0, s.days.getValue(date(0)).villageGrowth, 1e-9)
    }

    @Test
    fun `cambiar lo que aporta un nivel vale para el ultimo dia y no para los ya cerrados`() {
        val later = start + 24 * hour
        val days = tasks(0, 2) + tasks(1, 2)
        var s = engine.catchUp(engine.connectTasks(game(), levels, start), emptyList(), days, later)
        s = engine.changeLevelRule(s, "esencial", LevelRule(10, true), later)
        s = engine.catchUp(s, emptyList(), days, later)
        assertEquals(6.0, s.days.getValue(date(0)).villageGrowth, 1e-9)
        assertEquals(10.0, s.days.getValue(date(1)).villageGrowth, 1e-9)
    }

    @Test
    fun `si dejan de llegar tareas crece con la actividad y al volver se recupera lo pendiente`() {
        var s = engine.connectTasks(game(), levels, start)
        s = engine.pauseTasks(s)
        s = engine.creditHealth(s, health(0, *fullDay), start)
        assertEquals(5.0, s.days.getValue(date(0)).villageGrowth, 1e-9)
        s = engine.connectTasks(s, levels, start + 24 * hour)
        assertEquals(date(0), s.tasksSince)
        s = engine.creditTasks(s, tasks(0, 2, 2), start + 24 * hour)
        assertEquals(9.0, s.days.getValue(date(0)).villageGrowth, 1e-9)
    }

    @Test
    fun `un nivel de tareas desconocido no rompe nada`() {
        val day = DayTasks(date(0), listOf(TaskLevel("nuevo", "Nuevo", 1, 1)))
        val s = engine.creditTasks(engine.connectTasks(game(), levels, start), listOf(day), start)
        assertEquals(1.0, s.village.growth, 0.0)
        assertTrue("nuevo" in s.levelRules)
    }

    @Test
    fun `el edificio elegido se construye primero`() {
        var s = engine.connectTasks(engine.chooseBuilding(game(), "atalaya", start), levels, start)
        s = engine.creditTasks(s, tasks(0, 2, 2), start)
        assertEquals(mapOf("atalaya" to 1), s.village.levels)
        assertEquals(null, s.village.nextChoice)
    }

    @Test
    fun `los retos se cobran una vez`() {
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
    fun `los pasos son energia y nada mas`() {
        val s = engine.creditHealth(game(), health(0, Metric.STEPS to 8000.0), start)
        assertEquals(game().energy + 80, s.energy, 1e-9)
        assertEquals(0.0, s.attributePoints.values.sum(), 0.0)
        assertEquals("dormir no da energía", game().energy, engine.creditHealth(game(), health(0, Metric.SLEEP_MIN to 480.0), start).energy, 0.0)
    }

    @Test
    fun `cada actividad sube su stat`() {
        fun ups(m: Metric) = engine.creditHealth(game(), health(0, m to 30.0), start).attributePoints.filterValues { it > 0 }.keys
        assertEquals(setOf(Attribute.FUERZA), ups(Metric.EXERCISE_MIN))
        assertEquals(setOf(Attribute.AGILIDAD), ups(Metric.RUN_MIN))
        assertEquals(setOf(Attribute.INTELIGENCIA), ups(Metric.CALM_MIN))
        assertEquals(emptySet<Attribute>(), ups(Metric.READING_PAGES))
    }

    @Test
    fun `lo dormido es el tope de vida de ese dia`() {
        val full = engine.heroFighter(engine.creditHealth(game(), health(0, Metric.SLEEP_MIN to 450.0), start)).maxHp
        fun life(minutes: Double, day: Int = 0) = engine.heroFighter(engine.creditHealth(game(), health(day, Metric.SLEEP_MIN to minutes), start)).maxHp / full
        for ((minutes, part) in listOf(600.0 to 1.0, 405.0 to 0.9, 360.0 to 0.8, 300.0 to 0.65, 240.0 to 0.5, 60.0 to 0.5)) assertEquals("$minutes", part, life(minutes), 1e-9)
        assertEquals("sin datos", 0.5, engine.heroFighter(game()).maxHp / full, 1e-9)
        assertEquals("sin datos, lo que diga la persona", 0.73, engine.heroFighter(game().copy(noSleepLife = 73)).maxHp / full, 1e-9)
        assertEquals("hasta que llega lo de hoy vale lo de ayer", 0.5, life(200.0, day = -1), 1e-9)
    }

    @Test
    fun `la experiencia sale solo de los combates y cada nivel da un punto`() {
        assertEquals(0.0, engine.creditHealth(game(), health(0, *fullDay), start).xp, 0.0)
        val played = engine.advance(game(), start + 3 * hour)
        assertTrue(played.xp > 0)
        assertEquals(played.fights.sumOf { it.xp }.toDouble(), played.xp, played.fights.size / 2.0)
        assertTrue(played.chronicle.any { it.kind == EventKind.LEVEL })
        val s = game().copy(xp = 900.0)
        val level = engine.heroLevel(s)
        assertEquals("sin tocar nada van a la de su clase", level - 1, engine.stats.of(s, Attribute.FUERZA))
        val given = engine.stats.share(s, mapOf(Attribute.INTELIGENCIA to 2))
        assertEquals(listOf(level - 3, 0, 2), Attribute.entries.map { engine.stats.of(given, it) })
        assertEquals("no se puede repartir lo que no hay", level - 1, engine.stats.of(engine.stats.share(s, mapOf(Attribute.AGILIDAD to 99)), Attribute.AGILIDAD))
        assertEquals("quitar lo devuelve", s, engine.stats.shareAlone(given))
        val more = given.copy(xp = engine.stats.xpFor(1 + 2 * (level - 1)))
        assertEquals("los nuevos siguen la proporción", listOf(2 * (level - 3), 0, 4), Attribute.entries.map { engine.stats.of(more, it) })
        var last = given
        for (l in level..60) {
            val now = given.copy(xp = engine.stats.xpFor(l))
            assertEquals(l - 1, engine.stats.points(now).values.sum())
            assertTrue("ninguna baja", Attribute.entries.all { engine.stats.of(now, it) >= engine.stats.of(last, it) })
            last = now
        }
        val before = s.copy(given = mapOf(Attribute.INTELIGENCIA to 2))
        assertEquals("un reparto de antes se queda como estaba", engine.stats.points(given), engine.stats.points(before))
        assertEquals("y los próximos ya lo siguen", engine.heroLevel(before) - 1, engine.advance(before, before.lastTick).givenAt)
        assertEquals("y siguen a su personaje", level - 1, engine.stats.of(engine.chooseHero(s, "tinta"), Attribute.INTELIGENCIA))
    }

    @Test
    fun `el progreso del nivel va de cero a uno`() {
        var last = 1 to 0.0
        for (xp in 0..9000 step 7) {
            val s = game().copy(xp = xp.toDouble())
            val now = engine.heroLevel(s) to engine.stats.progress(s)
            assertTrue("$last $now", now.second in 0.0..1.0 && (now.first > last.first || now.first == last.first && now.second >= last.second))
            last = now
        }
    }

    @Test
    fun `el contenido es coherente`() {
        val c = Content.default
        fun unique(ids: List<String>) = assertEquals(ids.size, ids.toSet().size)
        unique(c.heroes.map { it.id }); unique(c.zones.map { it.id }); unique(c.buildings.map { it.id })
        unique(c.familiars.map { it.id }); unique(c.missions.map { it.id })
        c.zones.forEach { z -> z.familiar?.let { f -> assertTrue(f, c.familiars.any { it.id == f }) } }
        assertEquals(setOf(Slot.AMULETO), c.gearNames.keys)
        for (w in Weight.entries) {
            assertEquals(setOf(Slot.ARMADURA, Slot.BOTAS), c.armorNames.getValue(w).keys)
            assertTrue(w in c.armor && w in c.arms)
        }
        unique(c.neighbors.map { it.id }); unique(c.materials.map { it.id })
        val trades = c.buildings.mapNotNull { it.trade }
        assertEquals("cada profesión tiene a alguien que la trae", c.buildings.filter { it.trade != null }.map { it.id }.toSet(), c.neighbors.map { it.home }.toSet())
        assertEquals("todo lo que se gasta se recoge y al revés", trades.flatMap { it.gathers.keys }.toSet(), trades.flatMap { t -> t.recipes.flatMap { it.cost.keys } }.toSet())
        assertEquals(c.materials.map { it.id }.toSet(), trades.flatMap { it.gathers.keys }.toSet())
        assertEquals("cada atributo se puede entrenar", Attribute.entries.toSet(), c.conversions.map { it.attribute }.toSet())
        for (a in Attribute.entries) assertEquals("tres clases de ${a.name}, una pura", listOf(false, true, true), c.regions.filter { it.main == a }.map { it.second != null }.sorted())
        assertTrue(c.regions.none { it.second == it.main })
        assertEquals("las armas de metal las hace un edificio y las demás otro", listOf(false, true), trades.flatMap { t -> t.recipes.filter { it.makes == Product.WEAPON }.map { it.metal } }.sorted())
        for (r in c.regions) assertTrue(r.id, r.metal.all { it in r.weapons.indices })
        val barbarian = c.regions.first { it.id == "barbaro" }
        assertEquals("la primera es un garrote", listOf(null, 9), listOf(barbarian.weaponLevel(6, true), barbarian.weaponLevel(25, false)))
        assertEquals(25, barbarian.weaponLevel(25, true))
    }

    @Test
    fun `la cronica dice lo que se ha hecho y habla de tu`() {
        fun last(back: Int, m: Metric, v: Double) = engine.creditHealth(game(), listOf(DayHealth(day0.minusDays(back.toLong()).toString(), mapOf(m to v))), start).chronicle.last { it.kind == EventKind.HEALTH }.text
        assertTrue(last(0, Metric.CALM_MIN, 10.0), Regex("Has meditado 10 minutos: sube tu inteligencia, \\+\\d+\\.").matches(last(0, Metric.CALM_MIN, 10.0)))
        assertTrue(last(0, Metric.EXERCISE_MIN, 30.0).startsWith("Has entrenado 30 minutos: sube tu fuerza, +"))
        assertTrue(last(0, Metric.RUN_MIN, 25.0).startsWith("Has corrido 25 minutos: sube tu agilidad, +"))
        assertTrue(last(1, Metric.RUN_MIN, 25.0).startsWith("El día ${day0.minusDays(1).dayOfMonth} habías corrido 25 minutos: "))
    }
}
