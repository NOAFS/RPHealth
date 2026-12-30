package io.github.noafs.rphealth.core

import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.roundToInt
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
    fun `un enemigo normal tarda en llegar y un jefe no`() {
        fun untouched(stage: Int): Int {
            val turns = mutableListOf<Turn>()
            val hero = engine.heroFighter(engine.newGame("tinta", start, seed = 5)).copy(maxHp = 2000.0, specials = emptyMap(), dodge = 0.0)
            Combat.fight(hero, 1000.0, engine.monsterFighter(stage).copy(maxHp = 5000.0), Rng(3), turns)
            return turns.takeWhile { it.hero == 1000 }.size
        }
        assertEquals(engine.content.hero("tinta").fighting.reach, untouched(8))
        assertEquals(0, untouched(9))
    }

    @Test
    fun `quien aguanta a los jefes recibe menos de ellos y lo mismo de los demas`() {
        fun left(stage: Int, fromBoss: Double): Double {
            val hero = engine.heroFighter(engine.newGame("egida", start, seed = 5)).copy(attack = 0.0, maxHp = 1e6, specials = emptyMap(), fromBoss = fromBoss)
            return hero.maxHp - Combat.fight(hero, hero.maxHp, engine.monsterFighter(stage), Rng(3)).hpLeft
        }
        assertEquals(left(9, 1.0) * 0.7, left(9, 0.7), 1e-6)
        assertEquals(left(8, 1.0), left(8, 0.7), 1e-6)
    }

    @Test
    fun `cada heroe gasta su recurso en su habilidad`() {
        for (hero in engine.content.heroes) {
            val turns = turns(hero.id)
            assertTrue(hero.id, turns.count { it.cast == hero.skill.id } >= 3)
            assertTrue(hero.id, turns.all { it.power in 0..100 })
            val cost = engine.content.resource(hero).cost * engine.heroFighter(engine.newGame(hero.id, start, seed = 5)).clumsy
            for (t in turns) {
                val paid = if (t.cast == null) 0.0 else cost
                assertTrue("${hero.id} no lanza sin tener bastante: $t", t.ready >= paid - 0.5)
                assertEquals("${hero.id}: $t", paid, (t.ready - t.left).toDouble(), 1.0)
            }
        }
        assertEquals("la furia empieza vacía", null, turns("yunque").first().cast)
        assertEquals("el maná, lleno", "tinta", turns("tinta").first().cast)
    }

    @Test
    fun `los magos lanzan con mana lo que aprenden y los demas de vez en cuando`() {
        val learn = { s: GameState -> s.copy(library = s.library.copy(books = listOf("ascua", "velo").map { id -> engine.content.spells.first { it.id == id }.let { BookSpell(id, id, "2027-01-10", it.effect, it.value, id) } })) }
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

    @Test
    fun `el primer combate empieza enseguida`() {
        val now = 1_800_000_000_000
        val new = engine.newGame("egida", now, seed = 3)
        assertTrue(engine.advance(new, now).fights.isEmpty())
        val s = engine.advance(engine.hurry(new, now), now)
        assertEquals(listOf(now), s.fights.map { it.time })
        assertEquals("quien descansa sigue descansando", s.copy(status = HeroStatus.RESTING), engine.hurry(s.copy(status = HeroStatus.RESTING), now))
    }

    @Test
    fun `por muchos dias que pasen el enemigo es el mismo`() {
        val s = engine.newGame("egida", 1_800_000_000_000, seed = 3).copy(stage = 25, bestStage = 25, checkpoint = 25)
        val later = engine.advance(s.copy(energy = 1e6), s.lastTick + 10 * 86_400_000L)
        assertEquals(25, later.bestStage)
        assertEquals(engine.monsterFighter(25).maxHp.roundToInt(), later.replay!!.enemyMax)
    }

    @Test
    fun `lo que cura la pocion queda apuntado y al descansar la vida sube poco a poco`() {
        val new = engine.newGame("egida", 1_800_000_000_000, seed = 3)
        fun next(s: GameState) = engine.advance(s, s.lastTick + 600_000)
        assertEquals(0, next(new).replay!!.potion)
        val drunk = next(new.copy(hpFraction = 0.2, potions = 1)).replay!!
        assertEquals(0.4 * drunk.heroMax, drunk.potion.toDouble(), 1.0)
        assertEquals(0.6 * drunk.heroMax, drunk.heroStart.toDouble(), 1.0)

        var s = next(new.copy(hpFraction = 0.01))
        assertEquals(HeroStatus.RESTING, s.status)
        val life = mutableListOf<Double>()
        while (s.status == HeroStatus.RESTING) { life += engine.recovered(s); s = next(s) }
        assertEquals(0.0, life.first(), 0.0)
        assertTrue("$life", life.size > 1 && life.zipWithNext().all { (a, b) -> b > a } && life.last() < 1)
        assertEquals(1.0, engine.recovered(s), 0.0)
    }
}
