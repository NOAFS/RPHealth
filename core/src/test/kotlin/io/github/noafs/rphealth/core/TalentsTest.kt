package io.github.noafs.rphealth.core

import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TalentsTest {
    private val engine = Engine(zoneId = ZoneOffset.UTC)
    private val talents = engine.talents
    private val content = engine.content
    private val day0 = LocalDate.of(2027, 1, 10)
    private val start = day0.atTime(20, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun game(hero: String = "egida") = engine.newGame(hero, start, seed = 7)
    private fun day(vararg m: Pair<Metric, Double>, back: Long = 0) = listOf(DayHealth(day0.minusDays(back).toString(), mapOf(*m)))
    private fun GameState.train(levels: Int) = talents.train(this, talents.pointsForLevel(levels) + 1).first

    @Test
    fun `cada heroe empieza en su zona con el primer talento`() {
        for (hero in content.heroes) {
            val s = game(hero.id)
            assertEquals(hero.region, s.region)
            assertEquals(listOf(talents.region(hero.region).talents.first()), engine.loadout(s).talents)
        }
        assertEquals(content.regions.size, content.heroes.map { it.region }.toSet().size)
    }

    @Test
    fun `irse a otra zona empieza de cero alli y no pierde nada`() {
        val s = game().train(5)
        val moved = engine.trainIn(s, "monje", start)
        assertEquals(5, talents.level(moved, "paladin"))
        assertEquals(0, talents.level(moved, "monje"))
        assertEquals(5, talents.learned(moved).size)
        val back = engine.trainIn(moved, "paladin", start)
        assertEquals(s.regions["paladin"], back.regions["paladin"])
        assertEquals("no pierde ramas", s.regions, engine.chooseHero(s, "tinta").regions)
    }

    @Test
    fun `el primer talento de otra zona se gana peleando alli`() {
        var s = game()
        for (r in content.regions) s = engine.trainIn(s, r.id, start)
        assertEquals("pasar por todas no enseña nada", 1, talents.learned(s).size)
        s = engine.trainIn(s, "monje", start)
        repeat(content.rules.firstTalentWins - 1) { s = talents.train(s, content.rules.practicePerWin).first }
        assertEquals(0, talents.level(s, "monje"))
        val (after, news) = talents.train(s, content.rules.practicePerWin)
        assertEquals(listOf("monje-0"), news.map { it.second.id })
        assertEquals(1, talents.level(after, "monje"))
    }

    @Test
    fun `va hacia la meta por el camino mas corto y luego la quita`() {
        var s = engine.aimFor(game(), "picaro-7", start)
        assertEquals("picaro", s.region)
        val path = talents.pathTo("picaro-7", setOf("picaro-0")).map { it.id }
        assertEquals("picaro-7", path.last())
        s = s.train(1 + path.size)
        assertEquals(listOf("picaro-0") + path, s.regions.getValue("picaro").learned)
        assertNull(s.goal)
    }

    @Test
    fun `al completar una zona sigue solo, primero por las de sus stats`() {
        val s = game().train(10)
        assertTrue(talents.isComplete(s, talents.region("paladin")))
        assertEquals("umbrio", s.region)
        assertEquals("el último de la lista no vuelve al principio", "umbrio", game("tinta").train(10).region)
        assertEquals("sin más de las suyas, cualquiera", "barbaro", listOf("umbrio", "druida").fold(game("tinta").train(10)) { g, r -> engine.trainIn(g, r, start).train(10) }.region)
    }

    @Test
    fun `se puede aprender todo pero nunca llevarlo todo`() {
        var s = game()
        for (r in content.regions) s = engine.trainIn(s, r.id, start).train(40)
        assertEquals(content.regions.sumOf { it.talents.size }, talents.learned(s).size)
        val strong = s.copy(xp = 1e7)
        assertEquals(content.rules.maxTalentSlots, engine.loadout(strong).talents.size)
        assertTrue(talents.mastery(s, "paladin") > 1)
    }

    @Test
    fun `las combinaciones se guardan y los huecos se llenan solos`() {
        var s = game().train(6)
        val slots = talents.slots(engine.heroLevel(s))
        s = engine.useBuild(s, 1)
        assertEquals(listOf("Mezcla 1", "Mezcla 2"), s.builds.map { it.name })
        val pick = talents.learned(s).last().id
        s = engine.toggleTalent(s, pick)
        assertEquals(pick, engine.loadout(s).talents.first().id)
        assertEquals(slots, engine.loadout(s).talents.size)
        assertEquals("sin aprender no se puede llevar", s, engine.toggleTalent(s, "monje-3"))
        talents.learned(s).forEach { if (it.id != pick) s = engine.toggleTalent(s, it.id) }
        assertEquals(slots, s.build()!!.talents.size)
        assertNull(engine.useBuild(s, null).build())
    }

    @Test
    fun `una rama sube peleando con ella y no con los datos de salud`() {
        val s = game()
        assertEquals(s.regions, engine.creditHealth(s, day(Metric.STEPS to 9000.0, Metric.EXERCISE_MIN to 60.0), start).regions)
        val moved = engine.trainIn(s, "monje", start).copy(energy = 60.0)
        val after = engine.advance(moved, start + 3 * 3_600_000L)
        assertTrue(after.totals.victories > 0)
        assertEquals("sin correr, la mitad", after.totals.victories * content.rules.practicePerWin * content.rules.practiceIdle, after.regions.getValue("monje").points, 1e-9)
        assertEquals(s.regions["paladin"], after.regions["paladin"])
    }

    @Test
    fun `los estilos se ganan en circulo y el arma se elige segun el enemigo`() {
        assertTrue(Style.MELEE.beats(Style.RANGED) && Style.RANGED.beats(Style.MAGIC) && Style.MAGIC.beats(Style.MELEE))
        var s = engine.trainIn(game(), "arcanista", start)
        val sword = Item(Slot.ARMA, 0, 5, "paladin")
        val wand = Item(Slot.ARMA, 0, 5, "arcanista")
        s = s.copy(weapons = mapOf("paladin" to sword, "arcanista" to wand))
        assertEquals(sword, engine.weaponFor(s, Style.RANGED))
        assertEquals(wand, engine.weaponFor(s, Style.MELEE))
        assertEquals(1.15, engine.edge(s, sword.copy(second = "arcanista"), Style.MELEE), 1e-9)
    }

    /** Un héroe de nivel [level] con las stats justas que se piden, todas puestas a mano. */
    private fun fit(level: Int, strength: Int, agility: Int, mind: Int = 0) = game().copy(
        xp = engine.stats.xpFor(level), given = mapOf(Attribute.FUERZA to level - 1), attributePoints = mapOf(
            Attribute.FUERZA to engine.stats.pointsFor(maxOf(0, strength - level + 1)), Attribute.AGILIDAD to engine.stats.pointsFor(agility), Attribute.INTELIGENCIA to engine.stats.pointsFor(mind),
        ),
    )

    @Test
    fun `lo bien que maneja un arma sale de sus stats y del nivel`() {
        val bow = Item(Slot.ARMA, 0, 5, "arquero")
        val pure = content.regions.first { it.second == null && it.main == Attribute.AGILIDAD }
        val item = bow.copy(region = pure.id)
        fun at(agility: Int) = engine.affinity(fit(20, 19, agility), item)
        assertEquals(listOf(Affinity.LOW, Affinity.NORMAL, Affinity.NORMAL, Affinity.HIGH), listOf(9, 10, 24, 25).map(::at))
        assertEquals(mapOf(Attribute.AGILIDAD to 2), engine.missing(fit(20, 19, 8), item))
        assertEquals(mapOf(Attribute.AGILIDAD to 15), engine.missing(fit(20, 19, 10), item))
        assertEquals(emptyMap<Attribute, Int>(), engine.missing(fit(20, 19, 25), item))
        assertEquals(0.85 / 1.1, engine.affinityFactor(Affinity.LOW) / engine.affinityFactor(Affinity.HIGH), 1e-9)
    }

    @Test
    fun `lo que dice que falta basta para subir de rango`() {
        for (r in content.regions) for (agility in listOf(0, 4, 8, 12)) for (mind in listOf(0, 5, 9)) {
            val item = Item(Slot.ARMA, 0, 5, r.id)
            val stats = mapOf(Attribute.FUERZA to 19, Attribute.AGILIDAD to agility, Attribute.INTELIGENCIA to mind)
            fun hero(m: Map<Attribute, Int>) = fit(20, m.getValue(Attribute.FUERZA), m.getValue(Attribute.AGILIDAD), m.getValue(Attribute.INTELIGENCIA))
            val before = engine.affinity(hero(stats), item)
            for ((a, n) in engine.missing(hero(stats), item)) {
                assertTrue("${r.id} $stats $a $n", engine.affinity(hero(stats + (a to stats.getValue(a) + n)), item) > before)
                assertEquals("${r.id} $stats $a $n", before, engine.affinity(hero(stats + (a to stats.getValue(a) + n - 1)), item))
            }
        }
    }

    @Test
    fun `elige arma por afinidad y de una hibrida cuenta lo mejor`() {
        val s = fit(20, 19, 0)
        val axe = Item(Slot.ARMA, 0, 5, "barbaro")
        val wand = Item(Slot.ARMA, 0, 5, "arcanista")
        assertEquals(Affinity.LOW, engine.affinity(s, wand))
        assertEquals(engine.affinity(s, axe), engine.affinity(s, wand.copy(second = "barbaro")))
        assertEquals(axe, engine.weaponFor(s.copy(weapons = mapOf("barbaro" to axe, "arcanista" to wand)), null))
        assertEquals(wand, engine.weaponFor(fit(20, 19, 0, 60).copy(weapons = mapOf("barbaro" to axe, "arcanista" to wand)), null))
    }

    @Test
    fun `el arma se puede elegir a mano, salvo con una maldita pegada`() {
        val axe = Item(Slot.ARMA, 0, 5, "barbaro")
        val wand = Item(Slot.ARMA, 0, 5, "arcanista")
        val s = fit(20, 19, 0).copy(weapons = mapOf("barbaro" to axe, "arcanista" to wand))
        val chosen = engine.wield(s, "arcanista")
        for (style in Style.entries + null) assertEquals(wand, engine.weaponFor(chosen, style))
        assertEquals("otra mejor de la misma zona la sustituye", 3, engine.weaponFor(chosen.copy(weapons = chosen.weapons + ("arcanista" to wand.copy(rarity = 3))), null)!!.rarity)
        assertEquals(s, engine.wield(chosen, null))
        assertEquals("solo de las que tiene", s, engine.wield(s, "druida"))
        val cursed = s.copy(weapons = s.weapons + ("barbaro" to axe.copy(aura = Aura.CURSED)))
        assertEquals(cursed, engine.wield(cursed, "arcanista"))
    }

    @Test
    fun `a dos manos la daga y el escudo dan golpe en vez de lo suyo`() {
        val sword = Item(Slot.ARMA, 0, 15, "paladin")
        val bow = Item(Slot.ARMA, 0, 15, "arquero")
        assertTrue(engine.isTwoHanded(bow) && !engine.isTwoHanded(sword))
        val plain = fit(20, 19, 19, 19).copy(activeBuild = 0, builds = listOf(Build("a")), regions = mapOf("paladin" to RegionProgress(0.0, listOf("paladin-0"))))
        val shield = plain.copy(regions = mapOf("paladin" to RegionProgress(0.0, listOf("paladin-0", "paladin-1"))))
        val both = shield.copy(regions = shield.regions + ("duelista" to RegionProgress(0.0, listOf("duelista-1"))))
        fun hero(s: GameState, item: Item) = engine.heroFighter(s.copy(weapons = mapOf(item.region!! to item)))
        assertEquals(hero(plain, bow).defense, hero(shield, bow).defense, 1e-9)
        assertEquals(1.1, hero(shield, bow).attack / hero(plain, bow).attack, 1e-9)
        assertEquals("no se acumula", hero(shield, bow).attack, hero(both, bow).attack, 1e-9)
        assertEquals(0, hero(both, bow).specials.count { it.type == SpecialType.PARRY })
        assertTrue(hero(shield, sword).defense > hero(plain, sword).defense && hero(shield, sword).attack == hero(plain, sword).attack)
    }

    @Test
    fun `cada arma dice que clase de arma es`() {
        for (r in content.regions) assertEquals(r.id, r.weapons.size, r.kinds.size)
        assertEquals(WeaponKind.entries.toSet(), content.regions.flatMap { it.kinds }.toSet())
        assertEquals("Arma extraña: arco", engine.strangeName(Item(Slot.ARMA, 0, 5, "arquero")))
    }

    @Test
    fun `el mapa esta bien dibujado`() {
        val ids = content.regions.flatMap { it.talents }.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (r in content.regions) {
            assertEquals("${r.id} tiene una entrada", 1, r.talents.count { it.requires.isEmpty() })
            for (t in r.talents) {
                assertTrue(t.id, r.talents.map { it.id }.containsAll(t.requires))
                assertEquals("se llega a ${t.id}", t, talents.pathTo(t.id, emptySet()).last())
                assertTrue("${t.id} hace algo", t.effects.isNotEmpty() || t.specials.isNotEmpty())
                assertTrue("${t.id} explica su efecto", t.specials.isEmpty() || t.text != null)
            }
        }
    }

    private fun camp(s: GameState) = s.copy(status = HeroStatus.CAMPING, resets = 1)
    /** Con el primer talento ya ganado en todas las zonas. */
    private fun GameState.traveled() = copy(regions = content.regions.associate { it.id to RegionProgress(80.0, listOf(it.talents.first().id)) } + regions)
    private fun GameState.names() = regions.mapValues { it.value.learned }

    @Test
    fun `reiniciar solo parado, uno por nivel y dos guardados como mucho`() {
        val s = game().train(4)
        assertEquals(1, s.resets)
        val picks = listOf("paladin-0") + talents.region("paladin").talents.filter { it.requires == listOf("paladin-0") }.map { it.id }.reversed().take(1)
        assertEquals("peleando no", s, engine.resetTalents(s, "paladin", emptyMap(), picks, start))
        assertEquals("sin reinicios no", camp(s).copy(resets = 0), engine.resetTalents(camp(s).copy(resets = 0), "paladin", emptyMap(), picks, start))
        for (status in listOf(HeroStatus.CAMPING, HeroStatus.RESTING)) {
            val next = engine.resetTalents(camp(s).copy(status = status), "paladin", emptyMap(), picks, start)
            assertEquals(0, next.resets)
            assertEquals("lo elegido va antes y el resto lo completa el héroe", picks, next.regions.getValue("paladin").learned.take(2))
            assertEquals(4, next.regions.getValue("paladin").learned.size)
            assertEquals(s.regions.getValue("paladin").points, next.regions.getValue("paladin").points, 0.0)
        }
        assertNull("no se salta el orden", talents.reset(s, "paladin", emptyMap(), listOf("paladin-0", talents.region("paladin").talents.last().id)))
        val strong = engine.advance(game().copy(xp = 0.0, energy = 1e6), start + 20 * 86_400_000L)
        assertTrue(engine.heroLevel(strong) > 4)
        assertEquals(content.rules.maxResets, strong.resets)
    }

    @Test
    fun `los puntos valen enteros, la mitad o nada`() {
        fun worth(a: String, b: String) = talents.worth(talents.region(a), talents.region(b))
        assertEquals(1.0, worth("arcanista", "druida"), 0.0)
        assertEquals("la stat principal de una es la segunda de la otra", 0.5, worth("arcanista", "monje"), 0.0)
        assertEquals(0.0, worth("arcanista", "barbaro"), 0.0)
        val new = camp(game("tinta").train(6))
        val s = new.traveled()
        val home = s.region
        val before = s.regions.getValue(home).points
        val cost = talents.pointsForLevel(3) - 80
        val same = talents.reset(s, home, mapOf("druida" to 2), emptyList())!!
        assertEquals(3, talents.level(same, "druida"))
        assertEquals(before - cost, same.regions.getValue(home).points, 1e-6)
        val half = talents.reset(s, home, mapOf("monje" to 2), emptyList())!!
        assertEquals(3, talents.level(half, "monje"))
        assertEquals(before - 2 * cost, half.regions.getValue(home).points, 1e-6)
        assertNull(talents.reset(s, home, mapOf("barbaro" to 1), emptyList()))
        assertNull("el primer talento de una zona se gana allí", talents.reset(new, home, mapOf("druida" to 1), emptyList()))
    }

    @Test
    fun `repartir los puntos no los inventa ni deja una zona vacia`() {
        val s = camp(game("tinta").train(9)).traveled()
        val home = s.region
        val near = content.regions.filter { it.id != home && talents.worth(talents.region(home), it) > 0 }
        for (a in near) for (b in near) if (a != b) for (x in 0..10) for (y in 0..10) {
            val next = talents.reset(s, home, mapOf(a.id to x, b.id to y), emptyList()) ?: continue
            assertTrue("$a $x $b $y", next.regions.values.sumOf { it.points } <= s.regions.values.sumOf { it.points } + 1e-6)
            assertTrue(next.regions.getValue(home).learned.isNotEmpty())
            for (r in next.regions.keys) assertEquals("$r", minOf(10, talents.level(next, r)), next.regions.getValue(r).learned.size)
        }
        assertNull("lo del primer nivel no se mueve", talents.reset(camp(game("tinta")).traveled(), home, mapOf("druida" to 1), emptyList()))
    }

    @Test
    fun `reiniciar quita de las mezclas lo olvidado y la meta ya cumplida`() {
        val s = camp(game("tinta").train(6)).copy(builds = listOf(Build("Mezcla 1", listOf("arcanista-0", "arcanista-5"))), goal = "druida-1").traveled()
        val next = engine.resetTalents(s, "arcanista", mapOf("druida" to 3), listOf("arcanista-0"), start)
        assertTrue(next.names().getValue("druida").contains("druida-1"))
        assertNull(next.goal)
        assertTrue(next.builds.single().talents.all { id -> talents.learned(next).any { it.id == id } })
        assertEquals(EventKind.TALENT, next.chronicle.last().kind)
        assertEquals(s.region, next.region)
    }

    /** Gana unos cuantos combates esa tarde, entrenando donde esté. */
    private fun fight(s: GameState) = engine.advance(s.copy(energy = 60.0, restTicks = 0, hpFraction = 1.0), s.lastTick + 2 * 3_600_000L)
    private fun GameState.points(r: String) = regions.getValue(r).points

    @Test
    fun `cada zona pide lo que sube su stat`() {
        assertEquals(mapOf(Attribute.FUERZA to Metric.EXERCISE_MIN, Attribute.AGILIDAD to Metric.RUN_MIN, Attribute.INTELIGENCIA to Metric.CALM_MIN), content.regions.associate { it.main to content.habit(it) })
        for (r in content.regions) {
            val goal = content.rules.habitDone.getValue(content.habit(r))
            assertTrue(talents.isHabitDone(r, DayLedger(mapOf(content.habit(r) to goal))))
            assertTrue(!talents.isHabitDone(r, DayLedger(mapOf(content.habit(r) to goal - 1))) && !talents.isHabitDone(r, null))
        }
    }

    @Test
    fun `al cumplir el habito se completan las victorias de ese dia, una sola vez y donde se ganaron`() {
        val win = content.rules.practicePerWin
        val first = fight(engine.trainIn(game(), "tejo".let { h -> content.hero(h).region }, start))
        val bow = first.region
        val n = first.totals.victories
        assertTrue(n > 0)
        assertEquals(n * win / 2, first.points(bow), 1e-9)
        assertEquals(Owed(n, n * win / 2), first.days.getValue(day0.toString()).owed[bow])

        // Se cambia de zona antes de correr, y allí no hace falta.
        val moved = engine.trainIn(first, "arcanista", start)
        assertEquals("con poco no basta", first.points(bow), engine.creditHealth(moved, day(Metric.RUN_MIN to 19.0), start).points(bow), 0.0)
        assertEquals("lo de otra zona tampoco", first.points(bow), engine.creditHealth(moved, day(Metric.CALM_MIN to 60.0), start).points(bow), 0.0)
        val ran = engine.creditHealth(moved, day(Metric.RUN_MIN to 25.0), start)
        assertEquals(n * win, ran.points(bow), 1e-9)
        assertEquals("arcanista", ran.region)
        assertTrue(ran.chronicle.any { it.kind == EventKind.TALENT && it.text.startsWith("Has corrido 25 minutos. ") && ran.heroName in it.text && "los combates de hoy" in it.text })
        assertEquals("ni repitiendo ni corriendo más", ran.regions, engine.creditHealth(engine.creditHealth(ran, day(Metric.RUN_MIN to 25.0), start), day(Metric.RUN_MIN to 60.0), start).regions)

        // Lo que gana después ese día ya va entero.
        val more = fight(engine.trainIn(ran, bow, start))
        assertEquals(more.totals.victories * win, more.points(bow), 1e-9)
        assertTrue(more.days.getValue(day0.toString()).owed.isEmpty())
    }

    @Test
    fun `los datos que llegan al dia siguiente completan el dia de antes y no el nuevo`() {
        val win = content.rules.practicePerWin
        val first = fight(game("tejo"))
        val r = first.region
        val before = first.totals.victories
        val next = fight(first.copy(lastTick = start + 86_400_000L, lastDate = day0.toString()).let { engine.advance(it, it.lastTick) })
        val after = next.totals.victories - before
        assertTrue(after > 0)
        val late = engine.creditHealth(next, day(Metric.RUN_MIN to 30.0), start + 86_400_000L)
        assertEquals(before * win + after * win / 2, late.points(r), 1e-9)
        assertTrue(late.chronicle.any { "El día 10 habías corrido 30 minutos" in it.text && "de ese día" in it.text })
        assertEquals(setOf(day0.plusDays(1).toString()), late.days.filterValues { it.owed.isNotEmpty() }.keys)
    }

    @Test
    fun `reiniciar una zona no pierde ni duplica lo que falta por sumar`() {
        val s = camp(fight(game("tinta").train(6))).traveled()
        val home = s.region
        val owed = s.days.getValue(day0.toString()).owed.getValue(home)
        val reset = engine.resetTalents(s, home, mapOf("druida" to 2), emptyList(), start)
        assertTrue(reset.points(home) < s.points(home))
        val calm = engine.creditHealth(reset, day(Metric.CALM_MIN to 10.0), start)
        assertEquals(reset.points(home) + owed.points, calm.points(home), 1e-9)
        assertEquals(reset.points("druida"), calm.points("druida"), 0.0)
        assertEquals(minOf(10, talents.level(calm, home)), calm.regions.getValue(home).learned.size)
    }

    @Test
    fun `lo que se completa puede ensenar un talento sin combate`() {
        val s = fight(game("tinta"))
        val r = s.region
        val owed = Owed(20, talents.pointsForLevel(3))
        val calm = engine.creditHealth(s.copy(days = s.days.mapValues { it.value.copy(owed = mapOf(r to owed)) }), day(Metric.CALM_MIN to 12.0), start)
        assertTrue(calm.regions.getValue(r).learned.size >= 3)
        val told = calm.chronicle.map { it.text }
        assertTrue("primero se cuenta por qué", told.indexOfFirst { "Has meditado 12 minutos. " in it } < told.indexOfLast { "aprende" in it })
    }

    @Test
    fun `al cambiar los talentos cada zona se reparte otra vez gratis y sin perder nada`() {
        val old = game().train(6).copy(edition = 0, resets = 0, status = HeroStatus.FIGHTING)
        val s = engine.advance(old, old.lastTick)
        assertEquals(old.regions, s.regions)
        assertEquals(setOf("paladin"), s.renewed)
        assertEquals(1, s.chronicle.count { "los talentos han cambiado" in it.text })
        assertTrue("también peleando y sin reinicios guardados", engine.canReset(s, "paladin"))
        val next = engine.resetTalents(s, "paladin", emptyMap(), listOf("paladin-0", "paladin-3"), start)
        assertEquals(listOf("paladin-0", "paladin-3"), next.regions.getValue("paladin").learned.take(2))
        assertEquals(6, next.regions.getValue("paladin").learned.size)
        assertTrue("una sola vez", !engine.canReset(next, "paladin"))
        assertEquals(next, engine.advance(next, next.lastTick))
        assertTrue("quien empieza ahora no tiene nada que repartir", engine.advance(game(), start).renewed.isEmpty())
    }

    @Test
    fun `ningun talento da oro, botin, energia ni descanso`() {
        val fight = setOf(Stat.HP, Stat.ATTACK, Stat.DEFENSE, Stat.CRIT, Stat.DODGE)
        for (t in content.regions.flatMap { it.talents }) assertTrue(t.id, fight.containsAll(t.effects.keys))
        assertEquals("tres por clase se ven en el dibujo", listOf(3), content.regions.map { r -> r.talents.count { it.isSeen } }.distinct())
        for (t in content.regions.flatMap { it.talents }) Regex("\\{#?(\\w+)\\}").findAll(t.text.orEmpty()).forEach { m ->
            assertTrue("${t.id}: ${m.value}", t.specials.any { it.type.name == m.groupValues[1] })
        }
    }
}
