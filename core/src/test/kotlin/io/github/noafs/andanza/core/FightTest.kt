package io.github.noafs.andanza.core

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FightTest {
    private val engine = Engine(zoneId = ZoneOffset.UTC)
    private val start = LocalDate.of(2027, 1, 10).atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun turns(hero: String, change: (GameState) -> GameState = { it }): List<Turn> {
        val s = change(engine.newGame(hero, start, seed = 5))
        val fighter = engine.heroFighter(s).copy(maxHp = 2000.0)
        val turns = mutableListOf<Turn>()
        Combat.fight(fighter, 1000.0, engine.monsterFighter(40).copy(attack = 15.0), Rng(3), turns)
        return turns
    }

    @Test
    fun `cada heroe gasta su recurso en su habilidad`() {
        for (hero in engine.content.heroes) {
            val turns = turns(hero.id)
            assertTrue(hero.id, turns.count { it.cast == hero.skill.id } >= 3)
            assertTrue(hero.id, turns.all { it.power in 0..100 })
        }
        assertEquals("la furia empieza vacía", null, turns("yunque").first().cast)
        assertEquals("el maná, lleno", "tinta", turns("tinta").first().cast)
    }

    @Test
    fun `los magos lanzan con mana lo que aprenden y los demas de vez en cuando`() {
        val learn = { s: GameState -> s.copy(library = s.library.copy(learned = listOf("ascua", "velo"))) }
        val mage = turns("tinta", learn).mapNotNull { it.cast }
        assertEquals(setOf("tinta", "ascua", "velo"), mage.toSet())
        val barbarian = turns("yunque", learn).mapNotNull { it.cast }
        assertTrue(barbarian.count { it != "yunque" } < mage.count { it != "tinta" } + barbarian.size)
        assertTrue("ascua" in barbarian)
    }

    @Test
    fun `cada combate deja un resumen y el ultimo se puede volver a ver`() {
        val s = engine.advance(engine.newGame("egida", start, seed = 5, name = "Ana"), start + 60 * 60_000)
        assertEquals(s.totals.victories + s.totals.defeats, s.fights.size)
        val won = s.fights.first { it.won }
        val text = engine.fightText(s, won)
        assertTrue(text, text.startsWith("Ana vence a ${engine.monsterAt(won.stage).name}: −${won.lost} de vida, +${won.xp} de experiencia, +${won.gold} de oro"))
        assertTrue(engine.fightText(s, won.copy(won = false)).endsWith("Vuelve al punto de control."))
        val replay = s.replay!!
        val last = s.fights.last()
        assertEquals(last.time, replay.time)
        assertEquals(last.won, replay.turns.last().enemy == 0)
        assertEquals(last.lost.toDouble(), (replay.heroStart - replay.turns.last().hero).toDouble(), 1.0)
    }
}
