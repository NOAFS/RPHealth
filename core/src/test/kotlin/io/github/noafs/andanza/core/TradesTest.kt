package io.github.noafs.andanza.core

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TradesTest {
    private val engine = Engine(zoneId = ZoneOffset.UTC)
    private val content = engine.content
    private val start = LocalDate.of(2026, 3, 2).atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val day = 86_400_000L

    private fun building(id: String) = content.buildings.first { it.id == id }
    private fun neighbor(id: String) = content.neighbors.first { it.id == id }

    /** Un poblado con todo el mundo y todo construido, sin energía para que el héroe no cambie nada peleando. */
    private fun town(hero: String = "roble") = engine.newGame(hero, start, seed = 7).copy(
        energy = 0.0, provisions = 0.0, bestStage = 40, village = Village(levels = content.buildings.associate { it.id to 1 }),
        neighbors = content.neighbors.associate { it.id to emptyMap() },
    )

    private fun move(s: GameState, steps: Double, now: Long = start) = engine.creditHealth(s, listOf(DayHealth(engine.dateOf(now).toString(), mapOf(Metric.STEPS to steps))), now).copy(energy = 0.0)

    @Test
    fun `quien vive en el poblado se encuentra por el camino y trae su edificio`() {
        val new = engine.newGame("roble", start, seed = 7)
        assertTrue(new.neighbors.isEmpty())
        assertFalse(engine.trades.canBuild(new, building("mina")))
        assertTrue("los de siempre se construyen sin esperar a nadie", engine.trades.canBuild(new, building("fragua")))
        val strong = new.copy(attributePoints = Attribute.entries.associateWith { 20_000.0 }, energy = 100_000.0)
        val s = engine.advance(strong, start + 2 * 3_600_000)
        assertTrue(s.bestStage in 9..14)
        assertEquals(content.neighbors.filter { it.stage <= s.bestStage }.map { it.id }.toSet(), s.neighbors.keys)
        assertTrue(engine.trades.canBuild(s, building("mina")))
        assertFalse(engine.trades.canBuild(s, building("torre")))
        assertTrue(s.chronicle.any { it.kind == EventKind.NEIGHBOR && "Ya se puede construir: mina." in it.text })
    }

    @Test
    fun `cada cual va a lo suyo si no se dice nada`() {
        val s = town()
        assertTrue(engine.trades.workers(s).all { (b, n) -> n.home == b.id })
        assertEquals(content.buildings.count { it.trade != null }, engine.trades.workers(s).size)
        val alone = s.copy(neighbors = mapOf("telmo" to emptyMap()), village = Village(levels = mapOf("fragua" to 1)))
        assertEquals("sin mina, echa una mano en la forja", "telmo", engine.trades.workers(alone)[building("fragua")]?.id)
    }

    @Test
    fun `se puede elegir quien trabaja donde y nadie esta en dos sitios`() {
        var s = engine.post(town(), "mina", "jacinta")
        assertEquals("jacinta", engine.trades.workers(s)[building("mina")]?.id)
        assertEquals("el hueco lo llena otra persona", "telmo", engine.trades.workers(s)[building("fragua")]?.id)
        s = engine.post(s, "fragua", "jacinta")
        assertEquals(mapOf("fragua" to "jacinta"), s.posts)
        assertTrue(engine.trades.workers(s).values.let { it.size == it.toSet().size })
        assertEquals(emptyMap<String, String>(), engine.post(s, "fragua", null).posts)
    }

    @Test
    fun `trabajando se aprende la profesion y lo aprendido no se pierde al cambiar de sitio`() {
        var s = town()
        for (d in 0L..20L) s = move(engine.advance(s, start + d * day), 9_000.0, start + d * day)
        val mina = building("mina")
        assertTrue(engine.trades.level(s, neighbor("telmo"), mina) >= 5)
        val moved = engine.post(s, "fragua", "telmo")
        assertEquals(1, engine.trades.level(moved, neighbor("telmo"), building("fragua")))
        assertEquals(engine.trades.level(s, neighbor("telmo"), mina), engine.trades.level(engine.post(moved, "mina", "telmo"), neighbor("telmo"), mina))
    }

    @Test
    fun `moverse da mas trabajo y contar dos veces lo mismo no`() {
        val little = move(town(), 2_000.0)
        val lot = move(town(), 8_000.0)
        assertTrue(lot.store.getValue("madera") > little.store.getValue("madera"))
        assertEquals(lot.store, move(lot, 8_000.0).store)
        assertEquals("da igual que llegue en dos veces", lot.store.getValue("madera"), move(little, 8_000.0).store.getValue("madera"), 1e-9)
    }

    @Test
    fun `desmarcar y volver a marcar una tarea no da mas trabajo`() {
        val s = engine.connectTasks(town(), Urdimbre.defaultRules, start)
        fun tasks(g: GameState, done: Int) = engine.creditTasks(g, listOf(DayTasks(engine.dateOf(start).toString(), listOf(TaskLevel("essential", "Esencial", 3, done)))), start)
        val once = tasks(s, 3)
        assertTrue(once.store.getValue("madera") > 0)
        assertEquals(once.store, tasks(tasks(once, 0), 3).store)
    }

    @Test
    fun `el almacen no pasa del tope ni baja de cero`() {
        var s = town()
        var potions = 0
        for (d in 0L..60L) {
            s = move(engine.advance(s, start + d * day), 9_000.0, start + d * day)
            potions = maxOf(potions, s.potions)
            assertTrue("${s.store}", s.store.values.all { it > -1e-9 && it <= content.rules.storeMax })
        }
        assertTrue("$potions", potions in 1..content.rules.potionsMax)
        assertEquals(setOf(Slot.ARMADURA, Slot.BOTAS, Slot.AMULETO), s.gear.keys)
        assertTrue("${s.enchants}", s.enchants.isNotEmpty())
        assertTrue("sin arcos no hacen falta flechas", s.arrows == 0)
    }

    @Test
    fun `cada personaje lleva su peso y la persona puede pedir otro`() {
        fun dressed(hero: String): GameState {
            var s = town(hero)
            for (d in 0L..20L) s = move(engine.advance(s, start + d * day), 9_000.0, start + d * day)
            return s
        }
        assertEquals(Weight.HEAVY, dressed("roble").gear.getValue(Slot.ARMADURA).weight)
        val mage = dressed("tinta")
        assertEquals(Weight.LIGHT, mage.gear.getValue(Slot.ARMADURA).weight)
        val metal = Item(Slot.ARMADURA, 0, 5, weight = Weight.HEAVY)
        val asked = engine.wear(mage.copy(spare = listOf(metal)), Weight.HEAVY)
        assertEquals(metal, asked.gear[Slot.ARMADURA])
        assertEquals("la tela se guarda", listOf(mage.gear.getValue(Slot.ARMADURA)), asked.spare)
        assertEquals(mage.gear, engine.wear(asked, null).gear)
    }

    @Test
    fun `lo maldito no se quita por cambiar de peso`() {
        val cursed = Item(Slot.BOTAS, 1, 10, aura = Aura.CURSED, weight = Weight.HEAVY)
        val s = town().copy(gear = mapOf(Slot.BOTAS to cursed), spare = listOf(Item(Slot.BOTAS, 4, 40, weight = Weight.LIGHT)))
        assertEquals(cursed, engine.wear(s, Weight.LIGHT).gear[Slot.BOTAS])
    }

    @Test
    fun `el metal protege mas y la tela deja lanzar mas hechizos`() {
        fun fighter(hero: String, w: Weight) = engine.heroFighter(town(hero).copy(gear = listOf(Slot.ARMADURA, Slot.BOTAS).associateWith { Item(it, 1, 20, weight = w) }))
        val (cloth, leather, metal) = Weight.entries.map { fighter("tinta", it) }
        assertTrue(cloth.defense < leather.defense && leather.defense < metal.defense)
        assertTrue(cloth.dodge > leather.dodge && leather.dodge > metal.dodge)
        assertTrue(cloth.clumsy < leather.clumsy && leather.clumsy < metal.clumsy)
        assertEquals("a quien no es mago no le cuesta más su habilidad", 1.0, fighter("roble", Weight.HEAVY).clumsy, 0.0)
        assertEquals(listOf(3, 4, 5), Weight.entries.map { fighter("roble", it).spellEvery })
    }

    @Test
    fun `el ritmo del arma cambia cuantos golpes da y no cuanto pega en total`() {
        val dummy = Fighter("saco", 1e9, 0.0, 0.0)
        fun damage(speed: Double): Pair<Double, Int> {
            val turns = mutableListOf<Turn>()
            Combat.fight(Fighter("héroe", 1000.0, 1000.0, 0.0, speed = speed), 1000.0, dummy, Rng(3), turns)
            return (1e9 - turns.last().enemy) to turns.count { it.windup }
        }
        val (fast, none) = damage(1.5)
        val (slow, waits) = damage(0.6667)
        assertEquals(0, none)
        assertTrue("$waits", waits in 12..14)
        assertEquals(1.0, fast / slow, 0.12)
    }

    @Test
    fun `una pocion si va malherido y una flecha por combate`() {
        val s = town("trocha").copy(energy = 3.5, hpFraction = 0.3, potions = 2, arrows = 5, weapons = mapOf("cazador" to Item(Slot.ARMA, 0, 5, "cazador")))
        assertTrue(engine.heroFighter(s).attack > engine.heroFighter(s.copy(arrows = 0)).attack)
        val after = engine.advance(s, start + 600_000)
        assertEquals(1, after.potions)
        assertEquals(4, after.arrows)
        assertEquals(0, engine.advance(s.copy(hpFraction = 1.0, weapons = emptyMap(), potions = 0), start + 600_000).let { it.arrows - 5 })
    }

    @Test
    fun `una partida de antes conserva todo y la gente ya conocida se instala`() {
        val boots = Item(Slot.BOTAS, 2, 20)
        val old = engine.newGame("tinta", start, seed = 7).copy(version = 3, bestStage = 20, gear = mapOf(Slot.BOTAS to boots, Slot.AMULETO to Item(Slot.AMULETO, 1, 9)), days = mapOf("2026-03-02" to DayLedger(villageGrowth = 5.0)))
        val s = engine.migrate(old)
        assertEquals(boots.copy(weight = Weight.LIGHT), s.gear[Slot.BOTAS])
        assertNull(s.gear.getValue(Slot.AMULETO).weight)
        assertEquals(content.neighbors.filter { it.stage <= 20 }.map { it.id }.toSet(), s.neighbors.keys)
        assertEquals(5.0, s.days.getValue("2026-03-02").worked, 0.0)
        assertEquals(s, engine.migrate(s))
    }
}
