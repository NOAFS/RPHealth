package io.github.noafs.andanza.core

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
    private fun game(hero: String = "roble") = engine.newGame(hero, start, seed = 7)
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
        assertEquals(5, talents.level(moved, "guardian"))
        assertEquals(1, talents.level(moved, "monje"))
        assertEquals(6, talents.learned(moved).size)
        val back = engine.trainIn(moved, "guardian", start)
        assertEquals(s.regions["guardian"], back.regions["guardian"])
        assertEquals("solo cambia el aspecto", s.regions, engine.chooseHero(s, "tinta").regions)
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
    fun `al completar una zona sigue solo por la siguiente`() {
        val s = game().train(10)
        assertTrue(talents.isComplete(s, talents.region("guardian")))
        assertEquals("barbaro", s.region)
    }

    @Test
    fun `se puede aprender todo pero nunca llevarlo todo`() {
        var s = game()
        for (r in content.regions) s = engine.trainIn(s, r.id, start).train(40)
        assertEquals(content.regions.sumOf { it.talents.size }, talents.learned(s).size)
        val strong = s.copy(attributePoints = Attribute.entries.associateWith { 1e6 })
        assertEquals(content.rules.maxTalentSlots, engine.loadout(strong).talents.size)
        assertTrue(talents.mastery(s, "guardian") > 1)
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
    fun `cada zona rinde mas con lo suyo`() {
        val best = mapOf(
            "guardian" to Metric.STEPS, "barbaro" to Metric.STRENGTH_MIN, "cazador" to Metric.FLOORS, "picaro" to Metric.CARDIO_MIN,
            "monje" to Metric.SLEEP_MIN, "druida" to Metric.VARIETY, "arcanista" to Metric.READING_PAGES, "nigromante" to Metric.STREAK,
        )
        for ((id, metric) in best) {
            val points = content.regions.associateWith { talents.points(it, mapOf(metric to 1000.0)) }
            assertEquals(id, points.maxByOrNull { it.value }!!.key.id)
        }
    }

    @Test
    fun `sincronizar dos veces no entrena doble y la constancia cuenta dias seguidos`() {
        var s = game()
        for (back in 3L downTo 0L) s = engine.creditHealth(s, day(Metric.STEPS to 9000.0, back = back), start)
        assertEquals(4.0, s.days.getValue(day0.toString()).metrics.getValue(Metric.STREAK), 0.0)
        assertEquals(s, engine.creditHealth(s, day(Metric.STEPS to 9000.0), start))
    }

    @Test
    fun `los estilos se ganan en circulo y el arma se elige segun el enemigo`() {
        assertTrue(Style.MELEE.beats(Style.RANGED) && Style.RANGED.beats(Style.MAGIC) && Style.MAGIC.beats(Style.MELEE))
        var s = engine.trainIn(game(), "arcanista", start)
        val sword = Item(Slot.ARMA, 0, 5, "guardian")
        val wand = Item(Slot.ARMA, 0, 5, "arcanista")
        s = s.copy(weapons = mapOf("guardian" to sword, "arcanista" to wand))
        assertEquals(sword, engine.weaponFor(s, Style.RANGED))
        assertEquals(wand, engine.weaponFor(s, Style.MELEE))
        assertEquals(1.15, engine.edge(s, sword.copy(second = "arcanista"), Style.MELEE), 1e-9)
    }

    @Test
    fun `hace falta subir la zona para aprovechar un arma buena`() {
        val great = Item(Slot.ARMA, 0, 60, "guardian")
        val beginner = engine.weaponPower(game(), great)
        assertTrue(engine.weaponPower(game().train(8), great) > beginner * 2)
        val hybrid = great.copy(second = "monje")
        assertEquals("la híbrida pide saber de las dos", engine.weaponCap(engine.trainIn(game(), "monje", start), hybrid), engine.weaponCap(engine.trainIn(game().train(8), "monje", start), hybrid))
    }

    @Test
    fun `una partida de la primera version conserva todo`() {
        val old = """{"version":1,"startDate":"2027-01-01","lastTick":$start,"lastDate":"2027-01-10","rng":5,"heroId":"zarza","energy":30.0,
            "attributePoints":{"VIGOR":900.0,"FUERZA":300.0},"stage":12,"checkpoint":10,"bestStage":14,"gold":50,
            "gear":{"ARMA":{"slot":"ARMA","rarity":3,"level":7},"BOTAS":{"slot":"BOTAS","rarity":1,"level":4}},"temper":{"ARMA":4}}"""
        val s = engine.migrate(Json.decodeFromString(GameState.serializer(), old))
        assertEquals("picaro", s.region)
        assertTrue(talents.level(s, "picaro") > 1)
        assertEquals(talents.level(s, "picaro"), s.regions.getValue("picaro").learned.size)
        assertEquals(Item(Slot.ARMA, 3, 7, "picaro"), s.weapons["picaro"])
        assertEquals(setOf(Slot.BOTAS), s.gear.keys)
        assertEquals(12, s.stage)
        assertEquals(s, engine.migrate(s))
        engine.advance(s, start + 86_400_000)
    }

    @Test
    fun `una partida con una zona que ya no existe se abre y conserva lo demas`() {
        fun arm(region: String, level: Int, second: String? = null) = Item(Slot.ARMA, 1, level, region, second)
        val s = engine.newGame("zarza", start, seed = 1).train(4).copy(
            version = 4, stage = 9, gold = 70, region = "antigua", goal = "antigua-7",
            regions = mapOf("antigua" to RegionProgress(900.0, listOf("antigua-0", "antigua-1")), "monje" to RegionProgress(50.0, listOf("monje-0"))),
            builds = listOf(Build("Mía", listOf("antigua-1", "monje-0"))), activeBuild = 0,
            weapons = mapOf("antigua" to arm("antigua", 9), "monje" to arm("monje", 5, "antigua")), unknown = listOf(arm("antigua", 6)),
        )
        val now = engine.migrate(s)
        assertEquals("picaro", now.region)
        assertNull(now.goal)
        assertEquals(mapOf("monje" to s.regions.getValue("monje"), "picaro" to RegionProgress(0.0, listOf("picaro-0"))), now.regions)
        assertEquals(listOf("monje-0"), now.build()!!.talents)
        assertEquals(mapOf("picaro" to arm("picaro", 9), "monje" to arm("monje", 5)), now.weapons)
        assertEquals(listOf(arm("picaro", 6)), now.unknown)
        assertEquals(s.attributePoints to 70L, now.attributePoints to now.gold)
        assertEquals(now, engine.migrate(now))
        engine.advance(now, start + 86_400_000)
        // Quien nunca pisó esa zona no nota nada.
        val other = engine.newGame("roble", start, seed = 1).train(4).copy(version = 4)
        assertEquals(other.copy(version = GameState.VERSION), engine.migrate(other))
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
}
