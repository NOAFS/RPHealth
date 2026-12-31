package io.github.noafs.rphealth.core

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lo que pasa por el camino: provisiones, trampas, secretos y aliados. */
class RoadTest {
    private val engine = Engine(zoneId = ZoneOffset.UTC)
    private val day0 = LocalDate.of(2027, 1, 10)
    private val start = day0.atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val day = 86_400_000L
    private fun game(seed: Long = 7) = engine.newGame("egida", start, seed)
    private fun strong(seed: Long = 7) = game(seed).copy(xp = 5_000_000.0, energy = 400.0)

    @Test
    fun `come del huerto antes de acampar`() {
        val hungry = game().copy(energy = 0.0, provisions = 2.0)
        val s = engine.advance(hungry, start + 600_000)
        assertEquals(1.0, s.provisions, 0.0)
        assertEquals(engine.content.rules.provisionEnergy - engine.energyPerFight(hungry), s.energy, 1e-9)
        assertEquals(HeroStatus.CAMPING, engine.advance(game().copy(energy = 0.0, provisions = 0.9), start + 600_000).status)
    }

    @Test
    fun `el huerto llena la bolsa hasta su tope`() {
        val s = strong().copy(village = Village(levels = mapOf("huerto" to 5)), provisions = 0.0, energy = 100_000.0,
            days = (0L..10L).associate { day0.plusDays(it).toString() to DayLedger(villageGrowth = 5.0) })
        assertEquals(2.0, engine.advance(s, start + day).provisions, 1e-9)
        assertEquals("si la persona se para, el huerto también", 0.0, engine.advance(s.copy(days = emptyMap()), start + day).provisions, 1e-9)
        assertEquals(engine.provisionsMax(s).toDouble(), engine.advance(s, start + 10 * day).provisions, 1e-9)
    }

    @Test
    fun `los secretos y las trampas salen de vez en cuando y no tumban a nadie`() {
        var s = strong().copy(xp = 35_000.0, energy = 100_000.0)
        val kinds = mutableListOf<EventKind>()
        for (i in 1..9000) {
            val next = engine.advance(s, start + i * 600_000L)
            if (next.totals.victories > s.totals.victories) assertTrue("una trampa no tumba", next.hpFraction > 0)
            next.chronicle.filter { it.time == next.lastTick }.mapTo(kinds) { it.kind }
            s = next
        }
        assertTrue(EventKind.TRAP in kinds)
        assertTrue("${s.totals}", s.totals.secrets > 0 && s.totals.traps > 0)
        assertTrue(engine.perception(game().copy(attributePoints = mapOf(Attribute.AGILIDAD to 2_000.0))) > engine.perception(game()))
    }

    @Test
    fun `la historia entera se queda en la cronica`() {
        // Con enemigos que no crecen se llega al final en un momento.
        val content = engine.content.run { copy(rules = rules.copy(monsterGrowth = 1.0)) }
        val engine = Engine(content, ZoneOffset.UTC)
        val last = content.zones.size * content.rules.stagesPerZone
        var s = strong().copy(energy = 1_000_000.0, village = Village(levels = mapOf("huerto" to 1, "forja" to 1)))
        var i = 0
        while (s.bestStage < last && i < 2_000) s = engine.advance(s, start + ++i * 600_000L)
        assertTrue("llega al final: ${s.bestStage}", s.bestStage >= last)
        // Después siguen pasando cosas, muchas más de las que caben.
        repeat(20) { n -> s = engine.advance(s, start + (i + (n + 1) * 144L) * 600_000L) }

        val told = s.chronicle.filter { it.page == Page.STORY }.map { it.text }
        assertTrue(told.first().startsWith(s.heroName))
        for (z in content.zones) {
            assertTrue(z.name, told.any { z.intro in it })
            assertTrue(z.boss.name, told.any { z.outro in it })
        }
        assertEquals("los aliados y los jefes que se levantan", s.allies.size + engine.captains(s).size, s.chronicle.count { it.kind == EventKind.ALLY })
        assertEquals(s.neighbors.size, s.chronicle.count { it.kind == EventKind.NEIGHBOR })
        assertEquals(s.familiars.size, s.chronicle.count { it.kind == EventKind.FAMILIAR })
        for (page in listOf(Page.ROAD, Page.GROWTH)) assertTrue("lo demás se olvida: $page", s.chronicle.count { it.page == page && !it.isKept } <= 150)
        // Lo último de cada pantalla está, aunque la otra tenga mucho: antes, lo de cada día se borraba al llegar.
        val day = (s.lastTick / 86_400_000L) * 86_400_000L
        assertTrue(s.chronicle.any { it.kind == EventKind.DUNGEON && it.time >= day - 86_400_000L })
        assertEquals("en orden", s.chronicle.map { it.time }.sorted(), s.chronicle.map { it.time })
    }

    @Test
    fun `los aliados se unen por el camino y ayudan, tambien en partidas ya empezadas`() {
        val s = engine.advance(strong().copy(stage = 48, checkpoint = 45, bestStage = 48), start + 600_000 * 3)
        assertEquals(setOf("lia", "bruno", "nela"), s.allies.keys)
        val alone = s.copy(allies = emptyMap())
        val nela = s.copy(allyChoice = "nela")
        assertEquals("nela", engine.activeAlly(nela)?.id)
        assertTrue(engine.heroFighter(nela).defense > engine.heroFighter(alone).defense)
        assertTrue(engine.heroFighter(nela).ally > 0)
        assertTrue("sube de nivel peleando", engine.allyLevel(200.0) > engine.allyLevel(1.0))
        assertTrue("el familiar sigue aparte", engine.activeFamiliar(s.copy(familiars = mapOf("erizo" to 5.0))) != null)
    }
}
