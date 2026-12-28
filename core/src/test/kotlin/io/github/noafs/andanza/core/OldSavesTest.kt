package io.github.noafs.andanza.core

import java.time.ZoneOffset
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** partida-5.json es de la 0.13.0: 24 días con tres zonas entrenadas, un libro y una mezcla propia. */
class OldSavesTest {
    private val engine = Engine(zoneId = ZoneOffset.UTC)
    private val text = javaClass.getResourceAsStream("/partida-5.json")!!.readBytes().decodeToString()
    private val s = engine.migrate(Json.decodeFromString(OldSaves, text))

    @Test
    fun `no se pierde nada de lo ganado`() {
        assertEquals("egida", s.heroId)
        assertEquals("Ana", s.heroName)
        assertEquals(27, engine.heroLevel(s))
        assertEquals(mapOf("paladin" to 3288.5, "arquero" to 1608.0, "umbrio" to 677.5), s.regions.mapValues { it.value.points })
        assertEquals(mapOf("paladin" to 7, "arquero" to 5, "umbrio" to 3), s.regions.mapValues { (_, r) -> r.learned.count { engine.talents.talent(it) != null } })
        assertEquals("paladin", s.region)
        assertEquals("paladin-9", s.goal)
        assertEquals(listOf("paladin-0", "arquero-0"), s.build()!!.talents)
        assertEquals(mapOf("paladin" to 18, "arquero" to 19, "umbrio" to 15), s.weapons.mapValues { it.value.level })
        assertEquals("paladin", s.weapons.getValue("arquero").second)
        assertEquals("el libro que ya enseñó un hechizo lo conserva", listOf("ascua"), engine.spells.known(s).map { it.id })
        assertEquals("todos los puntos siguen ahí", 2040.0 + 2048 + 960 + 1080, s.attributePoints.values.sum(), 1e-6)
        assertTrue(s.attributePoints.getValue(Attribute.FUERZA) > s.attributePoints.getValue(Attribute.AGILIDAD))
        assertEquals(39, s.bestStage)
    }

    @Test
    fun `no sale mas flojo y sigue jugando`() {
        assertTrue("${engine.winChance(s, 400)}", engine.winChance(s, 400) > 0.9)
        assertTrue("antes 117", engine.heroFighter(s).attack > 110)
        assertTrue("antes 577", engine.heroFighter(s).maxHp > 550)
        assertEquals(s, engine.migrate(s))
        engine.advance(s, s.lastTick + 86_400_000)
        engine.talents.learned(s).forEach { assertTrue(it.name.isNotEmpty()) }
    }

    @Test
    fun `leer otra vez los dias ya cobrados no suma`() {
        val again = s.days.map { (date, d) -> DayHealth(date, d.metrics) }
        assertEquals(s.attributePoints, engine.creditHealth(s, again, s.lastTick).attributePoints)
        assertTrue(s.days.values.any { Metric.EXERCISE_MIN in it.metrics } && s.days.values.any { Metric.RUN_MIN in it.metrics })
    }

    @Test
    fun `una partida nueva se lee tal cual`() {
        val now = engine.advance(engine.newGame("tejo", s.lastTick, seed = 4, name = "guardian"), s.lastTick + 86_400_000)
        assertEquals(now, Json.decodeFromString(OldSaves, Json { encodeDefaults = true }.encodeToString(GameState.serializer(), now)))
    }
}
