package io.github.noafs.rphealth.core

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
    private fun town(hero: String = "egida") = engine.newGame(hero, start, seed = 7).copy(
        energy = 0.0, provisions = 0.0, bestStage = 120, village = Village(levels = content.buildings.associate { it.id to 1 }),
        neighbors = content.neighbors.associate { it.id to emptyMap() },
    )

    private fun move(s: GameState, steps: Double, now: Long = start) = engine.creditHealth(s, listOf(DayHealth(engine.dateOf(now).toString(), mapOf(Metric.STEPS to steps))), now).copy(energy = 0.0)

    @Test
    fun `los edificios se descubren por el camino`() {
        val new = engine.newGame("egida", start, seed = 7)
        assertTrue(engine.trades.canBuild(new, building("fragua")))
        assertFalse(engine.trades.canBuild(new, building("mina")))
        assertTrue(engine.trades.canBuild(new.copy(bestStage = building("mina").stage), building("mina")))
        assertTrue("lo ya construido no se esconde", engine.trades.canBuild(new.copy(village = Village(levels = mapOf("mina" to 1))), building("mina")))
    }

    @Test
    fun `sin edificio libre no aparece nadie, y con uno tarda`() {
        val busy = engine.newGame("egida", start, seed = 7).copy(xp = 100_000.0, energy = 1e6)
        val empty = engine.advance(busy, start + 10 * 86_400_000L)
        assertTrue(empty.neighbors.isEmpty() && empty.chronicle.none { it.kind == EventKind.NEIGHBOR })
        assertEquals(0, empty.vacancy)

        val waits = (1L..12L).map { seed ->
            var s = busy.copy(rng = seed * 977, village = Village(levels = mapOf("ermita" to 1, "mina" to 1)))
            while (s.neighbors.isEmpty()) s = engine.advance(s, s.lastTick + 600_000L)
            val wins = s.totals.victories
            assertEquals("llega quien sabe del edificio libre", setOf("telmo"), s.neighbors.keys)
            assertEquals(1, s.chronicle.count { it.kind == EventKind.NEIGHBOR })
            val later = engine.advance(s, s.lastTick + 5 * 86_400_000L)
            assertEquals("no hay más sitio", 1, later.neighbors.size)
            wins
        }
        assertTrue("$waits", waits.average() in 60.0..350.0)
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
        var bow = false
        for (d in 0L..60L) {
            s = move(engine.advance(s, start + d * day), 9_000.0, start + d * day)
            potions = maxOf(potions, s.potions)
            bow = bow || s.weapons.values.any { "arquero" in listOf(it.region, it.second) }
            assertTrue("sin arcos no hacen falta flechas", bow || s.fletching == 0)
            assertTrue("${s.store}", s.store.values.all { it > -1e-9 && it <= content.rules.storeMax })
        }
        assertTrue("$potions", potions in 1..content.rules.potionsMax)
        assertEquals(setOf(Slot.ARMADURA, Slot.BOTAS, Slot.AMULETO), s.gear.keys)
        assertTrue("${s.enchants}", s.enchants.isNotEmpty())
    }

    @Test
    fun `cada personaje lleva su peso y la persona puede pedir otro`() {
        fun dressed(hero: String, seed: Long = 7): GameState {
            var s = town(hero).copy(rng = seed)
            for (d in 0L..20L) s = move(engine.advance(s, start + d * day), 9_000.0, start + d * day)
            return s
        }
        // Alguna vez encuentra una pieza de otro peso tan buena que se la queda.
        val metalheads = (1L..9L).count { dressed("yunque", it * 977).gear.getValue(Slot.ARMADURA).weight == Weight.HEAVY }
        assertTrue("$metalheads de 9", metalheads >= 6)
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
        assertEquals("a quien no es mago no le cuesta más su habilidad", 1.0, fighter("egida", Weight.HEAVY).clumsy, 0.0)
        assertEquals(listOf(3, 4, 5), Weight.entries.map { fighter("egida", it).spellEvery })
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
    fun `una pocion si va malherido`() {
        val s = town("tejo").copy(energy = 3.5, hpFraction = 0.3, potions = 2)
        assertEquals(1, engine.advance(s, start + 600_000).potions)
    }

    @Test
    fun `sin quien las haga las flechas especiales se cuentan`() {
        val alone = town("tejo").copy(neighbors = emptyMap(), energy = 1e6, hpFraction = 1.0)
        val most = content.rules.rareArrows
        assertEquals(most, engine.rareLeft(alone))
        var s = alone
        for (h in 1L..10L) s = engine.advance(s.copy(hpFraction = 1.0, stage = 30), start + h * 3_600_000)
        val used = s.days.getValue(engine.dateOf(start).toString()).rare
        assertTrue("$used", used in 1..most)
        assertEquals(most - used, engine.rareLeft(s))
        assertEquals("al día siguiente vuelve a tenerlas", most, engine.rareLeft(engine.advance(s.copy(status = HeroStatus.CAMPING, energy = 0.0, provisions = 0.0), start + day)).coerceAtLeast(most))
        assertEquals(Int.MAX_VALUE, engine.rareLeft(town("tejo")))

        val bow = mapOf("arquero" to Item(Slot.ARMA, 0, 5, "arquero"))
        fun attack(g: GameState) = engine.heroFighter(g).attack
        val plain = town("tejo").copy(weapons = bow)
        assertEquals(1 + 5 * content.rules.arrowBonus, attack(plain.copy(fletching = 5)) / attack(plain), 1e-9)
        val sword = plain.copy(weapons = mapOf("paladin" to Item(Slot.ARMA, 0, 5, "paladin")))
        assertEquals("solo en los arcos", attack(sword), attack(sword.copy(fletching = 5)), 1e-9)
    }

    /** Lo que hay hecho tras unos días moviéndose, con los encargos que se digan. */
    private fun after(days: Long, s: GameState, vararg orders: Pair<String, String>): GameState {
        var g = orders.fold(s) { g, (b, o) -> engine.order(g, b, o) }
        for (d in 0 until days) g = move(engine.advance(g, start + d * day), 9_000.0, start + d * day)
        return g
    }

    @Test
    fun `el primer encargo es lo de siempre y los demas existen`() {
        val plain = after(20, town())
        val said = after(20, town(), *content.buildings.filter { it.orders.isNotEmpty() }.map { it.id to it.orders.first().id }.toTypedArray())
        assertEquals(plain.copy(orders = said.orders), said)
        for (b in content.buildings) {
            assertEquals(b.id, b.orders.size, b.orders.map { it.id }.toSet().size)
            assertTrue(b.id, b.orders.mapNotNull { it.saves }.all { save -> content.materials.any { it.id == save.material } && content.buildings.any { it.id == save.building } })
            // Quien recoge otra cosa no recoge más.
            val usual = b.trade?.gathers.orEmpty().values.sum()
            for (o in b.orders) assertTrue("${b.id}, ${o.id}", o.gathers.values.sum() <= usual + 1e-9 && o.gathers.keys.all { it in b.trade!!.gathers })
        }
        assertEquals(emptyMap<String, String>(), engine.order(said, "mina", "gemas").let { g -> content.buildings.fold(g) { x, b -> engine.order(x, b.id, null) } }.orders)
    }

    @Test
    fun `el encargo cambia que se recoge`() {
        val usual = move(town(), 8_000.0).store
        val gems = move(engine.order(town(), "mina", "gemas"), 8_000.0).store
        assertTrue(gems.getValue("gemas") > usual.getValue("gemas") && gems.getValue("mineral") < usual.getValue("mineral"))
    }

    @Test
    fun `el encargo cambia que se hace antes`() {
        val rich = town().copy(store = content.materials.associate { it.id to 30.0 })
        val alone = rich.copy(village = Village(levels = mapOf("sastreria" to 1)), neighbors = mapOf("ramiro" to emptyMap()), wears = Weight.LIGHT)
        for ((o, slot) in listOf("armaduras" to Slot.ARMADURA, "botas" to Slot.BOTAS)) {
            var g = engine.order(alone, "sastreria", o)
            var d = 0L
            while (g.gear.isEmpty()) g = move(g, 9_000.0, start + d++ * day)
            assertEquals(setOf(slot), g.gear.keys)
        }
        val tower = rich.copy(village = Village(levels = mapOf("torre" to 1)), neighbors = mapOf("elvira" to mapOf("torre" to 200.0)), gear = Slot.entries.drop(1).associateWith { Item(it, 0, 1) }, store = mapOf("gemas" to 100.0, "hierbas" to 100.0))
        for (slot in Slot.entries.drop(1)) {
            val done = (1L..9L).map { after(it, tower, "torre" to slot.name.lowercase()).enchants }.first { it.isNotEmpty() }
            assertEquals(setOf(slot), done.keys)
        }
    }

    @Test
    fun `cocinar para vender da oro y no provisiones`() {
        val inn = town().copy(village = Village(levels = mapOf("posada" to 1)), neighbors = mapOf("olalla" to emptyMap()), store = mapOf("pescado" to 40.0, "grano" to 40.0), bench = mapOf("posada" to 8.0))
        val usual = move(inn, 9_000.0)
        val sold = move(engine.order(inn, "posada", "venta"), 9_000.0)
        assertTrue(usual.provisions > 0 && sold.provisions == 0.0)
        assertTrue(sold.gold > usual.gold)
    }

    @Test
    fun `lo que se guarda para otro edificio no se gasta, salvo que sobre o no haya nadie`() {
        val s = town().copy(village = Village(levels = mapOf("botica" to 1, "torre" to 1)), neighbors = mapOf("benita" to emptyMap(), "elvira" to emptyMap()), store = mapOf("hierbas" to 30.0))
        assertTrue(after(6, s).potions > 0)
        assertEquals(0, after(6, s, "botica" to "torre").potions)
        assertTrue("sin encantador no se guarda", after(6, s.copy(neighbors = mapOf("benita" to emptyMap())), "botica" to "torre").potions > 0)
        assertTrue("con medio almacén sobra", after(6, s.copy(store = mapOf("hierbas" to 70.0)), "botica" to "torre").potions > 0)
    }

    @Test
    fun `el altar puede ir de una en una, y con mas de dos no sale a cuenta`() {
        fun cursed(slot: Slot, level: Int) = Item(slot, 0, level, aura = Aura.CURSED, weight = Weight.LIGHT.takeIf { slot != Slot.AMULETO })
        val gear = listOf(cursed(Slot.ARMADURA, 6), cursed(Slot.BOTAS, 6), cursed(Slot.AMULETO, 6))
        val worst = engine.relics.worst(gear)
        // Sin nada que encontrar por el camino, que cambiaría lo que lleva puesto.
        val engine = Engine(content.copy(rules = content.rules.copy(dropChance = 0.0, energyPerFight = 1e6)), ZoneOffset.UTC)
        fun days(n: Int, order: String): List<Double> {
            var g = engine.order(town().copy(neighbors = emptyMap(), gear = gear.take(n).associateBy { it.slot }), "altar", order)
            val ends = mutableListOf<Double>()
            while (ends.size < n) {
                g = engine.advance(g, g.lastTick + 600_000L)
                val left = g.gear.values.count { it.aura == Aura.CURSED }
                repeat(n - ends.size - left) { ends += (g.lastTick - start) / 86_400_000.0 }
                if (order == "peor" && n == 3 && left == 2) assertEquals(Aura.NORMAL, g.gear.getValue(worst.slot).aura)
            }
            return ends
        }
        assertEquals(days(2, "todas").average(), days(2, "peor").average(), 0.1)
        assertTrue(days(3, "peor").first() < days(3, "todas").first())
        assertTrue(days(3, "peor").average() > days(3, "todas").average())
    }

    @Test
    fun `cada encargo se explica y dice lo que le falta`() {
        for (b in content.buildings) for (o in b.orders) assertTrue("${b.id} ${o.id}", o.text.isNotEmpty())
        val s = town()
        fun order(b: String, o: String) = building(b).orders.first { it.id == o }
        fun lacks(s: GameState, b: String, o: String) = engine.trades.lacks(s, building(b), order(b, o)).map { Triple(it.material.id, it.building.id, it.site) }
        assertTrue(lacks(s, "huerto", "grano").isEmpty())
        val alone = s.copy(bestStage = 0, village = Village(levels = mapOf("huerto" to 1)))
        assertEquals(listOf(Triple("grano", "posada", Site.UNBUILT)), lacks(alone, "huerto", "grano"))
        assertEquals(listOf(Triple("lino", "sastreria", Site.HIDDEN)), lacks(alone, "huerto", "lino"))
        val inn = alone.copy(village = Village(levels = mapOf("huerto" to 1, "posada" to 1)))
        assertEquals(listOf(Triple("pescado", "embarcadero", Site.HIDDEN)), lacks(inn, "posada", "camino"))
        assertTrue("con pescado guardado sí puede", lacks(inn.copy(store = mapOf("pescado" to 3.0)), "posada", "camino").isEmpty())
        assertEquals(listOf(Triple("hierbas", "torre", Site.EMPTY)), lacks(s.copy(neighbors = s.neighbors - content.neighbors.first { it.home == "torre" }.id), "botica", "torre"))
        assertNull(engine.trades.unfit(s.copy(wears = Weight.LIGHT), building("sastreria"), order("sastreria", "falta")))
        assertEquals(Product.ARMOR, engine.trades.unfit(s.copy(wears = Weight.HEAVY), building("sastreria"), order("sastreria", "falta")))
        assertEquals(Product.ARROWS, engine.trades.unfit(s.copy(weapons = emptyMap()), building("taller"), order("taller", "flechas")))
    }

    @Test
    fun `de la joyeria y la torre no se dice nada hasta descubrirlas`() {
        val secret = mapOf(
            Language.ES to listOf(Regex("joyer|gema|amulet", RegexOption.IGNORE_CASE), Regex("torre|encant", RegexOption.IGNORE_CASE)),
            Language.EN to listOf(Regex("jewel|\\bgem|amulet", RegexOption.IGNORE_CASE), Regex("\\btower|enchant", RegexOption.IGNORE_CASE)),
        )
        for ((language, words) in secret) {
            val game = Engine(Content.of(language), ZoneOffset.UTC)
            val trades = game.trades
            /** Todo lo que se puede leer del poblado con lo descubierto construido y sin nadie, que es cuando más avisos hay. */
            fun said(stage: Int): String {
                val open = game.content.buildings.filter { it.stage <= stage }
                val s = town().copy(bestStage = stage, village = Village(levels = open.associate { it.id to 1 }), neighbors = emptyMap(), store = game.content.materials.associate { it.id to 1.0 })
                return (trades.materials(s).map { it.name } + open.flatMap { b ->
                    listOfNotNull(b.name, trades.told(s, b.text, b.later), b.trade?.let { "${it.name}. ${trades.told(s, it.text, it.later)}" }) +
                        // Con un solo encargo no hay nada que elegir y solo se ven sus avisos.
                        trades.orders(s, b).let { all -> if (all.size > 1) all.flatMap { listOf(it.name, trades.told(s, it.text, it.later)) } else emptyList() } +
                        trades.orders(s, b).flatMap { o -> trades.lacks(s, b, o).flatMap { listOf(it.material.name, it.building.name) } }
                }).joinToString("\n")
            }
            val (jewels, magic) = words
            for (stage in listOf(0, 10, 94)) for (word in words) assertEquals("$language, etapa $stage", null, word.find(said(stage))?.value)
            assertTrue(jewels.containsMatchIn(said(95)))
            for (stage in listOf(95, 114)) assertEquals("$language, etapa $stage", null, magic.find(said(stage))?.value)
            assertTrue(magic.containsMatchIn(said(115)))
        }
        assertEquals("un encargo que no se ofrece tampoco vale", null, engine.trades.order(engine.order(engine.newGame("egida", start, seed = 7), "botica", "torre"), building("botica")))
    }

    @Test
    fun `quien trabaja en un edificio secreto no llega antes de descubrirlo`() {
        val trades = content.neighbors.filter { building(it.home).secret }.map { it.id }.toSet()
        // La labradora está en la mina y su huerto, vacío: puede venir cualquiera.
        val s = town().copy(bestStage = 40, village = Village(levels = mapOf("huerto" to 1, "mina" to 1)), neighbors = mapOf("casilda" to emptyMap()), posts = mapOf("mina" to "casilda"), xp = 100_000.0, energy = 1e6)
        val came = (1L..30L).map { engine.advance(s.copy(rng = it * 7919), start + 5 * day).neighbors.keys - "casilda" }
        assertTrue("$came", came.count { it.isNotEmpty() } >= 10 && came.none { all -> all.any { it in trades } })
    }

    @Test
    fun `un edificio que cambia de identificador conserva su nivel, su gente y su experiencia`() {
        fun old(id: String) = if (id == "taller") "de-antes" else id
        val s = town().copy(bestStage = 40, energy = 0.0, provisions = 0.0)
        val iria = content.neighbors.first { it.home == "taller" }.id
        val now = s.copy(
            village = Village(levels = mapOf("huerto" to 3, "taller" to 4), levelsBefore = mapOf("taller" to 3), nextChoice = "taller"),
            neighbors = mapOf(iria to mapOf("taller" to 90.0, "huerto" to 2.0)), posts = mapOf("taller" to iria), orders = mapOf("aserradero" to "taller", "taller" to "flechas"), bench = mapOf("taller" to 1.5),
        )
        fun <V> Map<String, V>.before() = mapKeys { old(it.key) }
        val before = now.copy(
            edition = 0, village = now.village.copy(levels = now.village.levels.before(), levelsBefore = now.village.levelsBefore.before(), nextChoice = "de-antes"),
            neighbors = now.neighbors.mapValues { it.value.before() }, posts = now.posts.before(), orders = now.orders.before().mapValues { old(it.value) }, bench = now.bench.before(),
        )
        val back = engine.advance(before, before.lastTick)
        assertEquals(listOf<Any?>(now.village, now.neighbors, now.posts, now.orders, now.bench), listOf<Any?>(back.village, back.neighbors, back.posts, back.orders, back.bench))
        assertEquals(iria, engine.trades.workers(back).getValue(building("taller")).id)
    }

    @Test
    fun `la ropa elegida se lleva siempre, mejora con la de su peso y se puede soltar`() {
        fun boots(rarity: Int, level: Int, w: Weight) = Item(Slot.BOTAS, rarity, level, weight = w)
        val (cloth, metal) = boots(3, 20, Weight.LIGHT) to boots(1, 10, Weight.HEAVY)
        val s = town("tinta").copy(gear = mapOf(Slot.BOTAS to cloth), spare = listOf(metal), keeps = emptyMap())
        assertEquals(listOf(cloth, metal), engine.wardrobe(s, Slot.BOTAS))
        assertEquals("no tiene nada de cuero", s, engine.keep(s, Slot.BOTAS, Weight.MEDIUM))
        val kept = engine.keep(s, Slot.BOTAS, Weight.HEAVY)
        assertEquals(metal, kept.gear[Slot.BOTAS])
        assertEquals(listOf(cloth), kept.spare)
        assertEquals("el peso del equipo no la cambia", metal, engine.wear(kept, Weight.LIGHT).gear[Slot.BOTAS])
        assertEquals(Weight.HEAVY, engine.trades.wears(kept, Slot.BOTAS))
        assertEquals(Weight.LIGHT, engine.trades.wears(kept, Slot.ARMADURA))
        val better = boots(2, 12, Weight.HEAVY)
        val found = engine.wear(kept.copy(spare = kept.spare + better), null)
        assertEquals("otra mejor del mismo peso ocupa su sitio", better, found.gear[Slot.BOTAS])
        assertEquals(listOf(cloth), found.spare)
        assertEquals(cloth, engine.keep(found, Slot.BOTAS, null).gear[Slot.BOTAS])
        val unknown = engine.wearUnknown(kept.copy(spare = emptyList(), unknown = listOf(boots(0, 1, Weight.MEDIUM))), 0, start)
        assertEquals("ponerse otra cosa no deshace la elegida", listOf(metal), unknown.spare)
        val cursed = s.copy(gear = mapOf(Slot.BOTAS to cloth.copy(aura = Aura.CURSED)))
        assertEquals("lo maldito no se quita", cursed, engine.keep(cursed, Slot.BOTAS, Weight.HEAVY))
    }

    @Test
    fun `al deshacerse la maldicion vuelve a la ropa elegida`() {
        val kept = Item(Slot.BOTAS, 0, 2, weight = Weight.HEAVY)
        val cursed = Item(Slot.BOTAS, 4, 40, aura = Aura.CURSED, weight = Weight.LIGHT, lifted = 0.9999, covers = kept)
        val s = town().copy(gear = mapOf(Slot.BOTAS to cursed), spare = emptyList(), village = Village(levels = mapOf("altar" to 1)), keeps = mapOf(Slot.BOTAS to Weight.HEAVY))
        assertEquals(kept, engine.advance(s, start + 3_600_000).gear[Slot.BOTAS])
    }

    @Test
    fun `se empieza con el arma mas basica de su clase`() {
        for (hero in content.heroes) {
            val s = engine.newGame(hero.id, start)
            assertEquals(mapOf(hero.region to Item(Slot.ARMA, 0, 1, hero.region)), s.weapons)
            assertEquals(content.regions.first { it.id == hero.region }.weapons.first(), engine.gearName(s.weapons.getValue(hero.region)))
        }
        val s = engine.newGame("tinta", start)
        val axe = Item(Slot.ARMA, 0, 1, "barbaro")
        assertEquals("un hacha que maneja peor no la sustituye", "arcanista", engine.weaponFor(s.copy(weapons = s.weapons + ("barbaro" to axe), attributePoints = mapOf(Attribute.INTELIGENCIA to 400.0)), null)?.region)
        val old = engine.advance(s.copy(weapons = mapOf("barbaro" to axe)), start)
        assertEquals("quien no tenia de su clase la recibe", setOf("barbaro", "arcanista"), old.weapons.keys)
        val hybrid = mapOf("barbaro" to axe.copy(second = "arcanista"))
        assertEquals("una hibrida ya es de su clase", hybrid, engine.advance(s.copy(weapons = hybrid), start).weapons)
        assertTrue("monje" in engine.chooseHero(s, "rocio").weapons)
    }
}
