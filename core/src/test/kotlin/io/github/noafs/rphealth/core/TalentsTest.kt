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
        assertEquals(after.totals.victories * content.rules.practicePerWin, after.regions.getValue("monje").points, 1e-9)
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

    @Test
    fun `hace falta subir la zona para aprovechar un arma buena`() {
        val great = Item(Slot.ARMA, 0, 60, "paladin")
        val beginner = engine.weaponPower(game(), great)
        assertTrue(engine.weaponPower(game().train(8), great) > beginner * 2)
        val hybrid = great.copy(second = "monje")
        assertEquals("la híbrida pide saber de las dos", engine.weaponCap(engine.trainIn(game(), "monje", start), hybrid), engine.weaponCap(engine.trainIn(game().train(8), "monje", start), hybrid))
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
                assertTrue("${t.id} hace algo", t.effects.isNotEmpty() || t.special != null)
                assertTrue("${t.id} explica su efecto", t.special == null || t.text != null)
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
}
