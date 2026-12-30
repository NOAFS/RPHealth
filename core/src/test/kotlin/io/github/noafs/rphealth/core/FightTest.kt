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
            val hero = engine.heroFighter(engine.newGame("tinta", start, seed = 5)).copy(maxHp = 2000.0, specials = emptyList(), dodge = 0.0)
            Combat.fight(hero, 1000.0, engine.monsterFighter(stage).copy(maxHp = 5000.0), Rng(3), turns)
            return turns.takeWhile { it.hero == 1000 }.size
        }
        assertEquals(engine.content.hero("tinta").fighting.reach, untouched(8))
        assertEquals(0, untouched(9))
    }

    @Test
    fun `quien aguanta a los jefes recibe menos de ellos y lo mismo de los demas`() {
        fun left(stage: Int, fromBoss: Double): Double {
            val hero = engine.heroFighter(engine.newGame("egida", start, seed = 5)).copy(attack = 0.0, maxHp = 1e6, specials = emptyList(), fromBoss = fromBoss)
            return hero.maxHp - Combat.fight(hero, hero.maxHp, engine.monsterFighter(stage), Rng(3)).hpLeft
        }
        assertEquals(left(9, 1.0) * 0.7, left(9, 0.7), 1e-6)
        assertEquals(left(8, 1.0), left(8, 0.7), 1e-6)
    }

    /** Un combate largo contra un enemigo a medida, con los talentos que se digan y nada más. */
    private fun duel(hero: String, monster: Fighter, vararg talents: String, hp: Double = 1.0, change: (Fighter) -> Fighter = { it }): Pair<FightResult, List<Turn>> {
        val all = engine.content.regions.flatMap { it.talents }.filter { it.id in talents }
        assertEquals(talents.toSet(), all.map { it.id }.toSet())
        val fighter = change(engine.heroFighter(engine.newGame(hero, start, seed = 5)).copy(maxHp = 2000.0, dodge = 0.0, reach = 0, specials = all.flatMap { it.specials }))
        val turns = mutableListOf<Turn>()
        return Combat.fight(fighter, fighter.maxHp * hp, monster, Rng(3), turns) to turns
    }
    private val dummy = Fighter("saco", 5000.0, 60.0, 20.0)

    @Test
    fun `cada heroe gasta su recurso en su habilidad`() {
        for (hero in engine.content.heroes) {
            val turns = turns(hero.id)
            val resource = engine.content.resource(hero)
            assertTrue(hero.id, turns.count { it.cast == hero.skill.id } >= 2)
            assertTrue(hero.id, turns.all { it.power in 0..resource.full.toInt() })
            val cost = resource.cost * engine.heroFighter(engine.newGame(hero.id, start, seed = 5)).clumsy
            for (t in turns.filter { it.cast == hero.skill.id }) {
                assertTrue("${hero.id} no lanza sin tener bastante: $t", t.ready >= cost - 0.5)
                // La luna no se vacía de golpe: mengua mientras dura la otra forma.
                if (resource.way == Way.MOON) assertTrue(hero.forms.any { it.id == t.form }) else assertEquals("${hero.id}: $t", cost, (t.ready - t.left).toDouble(), 1.0)
            }
        }
        assertEquals("la furia empieza vacía", null, turns("yunque").first().cast)
        assertEquals("el maná, lleno", "tinta", turns("tinta").first().cast)
    }

    @Test
    fun `el carcaj se vacia, se recarga en un turno y la tercera flecha es la habilidad`() {
        val (_, turns) = duel("tejo", dummy) { it.copy(crit = 0.0, speed = 1.0, rareLeft = 0) }
        val first = turns.take(7)
        assertEquals(listOf(null, null, "tejo", null, null, "tejo", Combat.RELOAD), first.map { it.cast })
        assertEquals(listOf(5, 4, 3, 2, 1, 0, 6), first.map { it.power })
        assertEquals("al recargar no pega", turns[5].enemy, turns[6].enemy)
        val (_, sure) = duel("tejo", dummy) { it.copy(crit = 1.0, speed = 1.0) }
        assertTrue("un crítico recupera su flecha", sure.none { it.cast == Combat.RELOAD } && sure.all { it.power == 6 })
        assertEquals("con el carcaj grande, ocho", 8, duel("tejo", dummy, "arquero-1") { it.copy(crit = 0.0, speed = 1.0) }.second.indexOfFirst { it.cast == Combat.RELOAD })
    }

    @Test
    fun `las flechas especiales se eligen segun el enemigo y se cuentan`() {
        fun rare(monster: Fighter, left: Int = 99) = duel("tejo", monster) { it.copy(rareLeft = left, speed = 1.0) }
        assertEquals(setOf("fuego"), rare(dummy).second.mapNotNull { it.move }.toSet())
        assertEquals(setOf("perforante"), rare(dummy.copy(isArmored = true)).second.mapNotNull { it.move }.toSet())
        assertEquals(1, rare(dummy, left = 1).first.rare)
        assertTrue("sin ellas, la habilidad normal", rare(dummy, left = 0).second.let { all -> all.none { it.move != null } && all.any { it.cast == "tejo" } })
    }

    @Test
    fun `el combo cuenta golpes y se gasta entero`() {
        val (_, turns) = duel("zarza", dummy) { it.copy(speed = 1.0) }
        assertEquals(listOf(1, 2, 3, 4, 5), turns.take(5).map { it.power })
        assertEquals("zarza", turns[5].cast)
        assertEquals("y el golpe de ese turno ya suma", 1, turns[5].power)
        assertEquals("con la máscara empieza con dos", 3, duel("zarza", dummy, "picaro-7") { it.copy(speed = 1.0) }.second.first().power)
    }

    @Test
    fun `la destreza se llena antes cada vez y la estocada mayor siempre es un critico`() {
        val (_, turns) = duel("filo", dummy.copy(maxHp = 20000.0, attack = 0.0)) { it.copy(resource = it.resource!!.copy(parry = 0.0), crit = 0.0) }
        val at = turns.withIndex().filter { it.value.cast == "filo" }.map { it.index }
        val waits = at.zipWithNext { a, b -> b - a }
        assertTrue("$waits", waits.last() < waits.first() && waits.zipWithNext().all { (a, b) -> b <= a })
        val hits = listOf(5000) + turns.map { it.enemy }
        fun damage(i: Int) = (if (i == 0) 20000 else hits[i]) - turns[i].enemy
        assertTrue(damage(at.first()) > 1.8 * damage(at.first() - 1))
    }

    @Test
    fun `cada golpe se usa cuando toca`() {
        fun moves(hero: String, monster: Fighter = dummy, hp: Double = 1.0) = duel(hero, monster, hp = hp).second.filter { it.form == null }.mapNotNull { it.move }
        assertEquals("tajo", moves("filo").first())
        assertEquals("estocada", moves("filo", dummy.copy(isArmored = true)).first())
        assertEquals("pomo", moves("filo", hp = 0.2).first())
        assertEquals("tigre", moves("rocio").first())
        assertEquals("grulla", moves("rocio", dummy.copy(isStrong = true)).first())
        assertEquals("serpiente", moves("rocio", hp = 0.2).first())
        assertEquals("leopardo", moves("rocio", dummy.copy(maxHp = 700.0, attack = 0.0)).last())
        assertEquals("hoguera", moves("bellota").first())
        assertEquals("raices", moves("bellota", dummy.copy(isStrong = true)).first())
        assertEquals("muerdago", moves("bellota", hp = 0.2).first())
    }

    @Test
    fun `con luna llena es un lince tres turnos y con cambiaformas lo que gane al enemigo`() {
        val (_, turns) = duel("bellota", dummy)
        val first = turns.indexOfFirst { it.form != null }
        assertEquals("bellota", turns[first].cast)
        assertEquals(List(Combat.FORM_TURNS) { "lince" } + listOf(null), turns.subList(first, first + Combat.FORM_TURNS + 1).map { it.form })
        assertTrue("mengua a la vista", turns.subList(first, first + Combat.FORM_TURNS).map { it.power }.let { it == listOf(67, 33, 0) })
        val forms = Style.entries.associateWith { style -> duel("bellota", dummy.copy(style = style), "druida-0").second.firstNotNullOf { it.form } }
        assertEquals(mapOf(Style.RANGED to "lince", Style.MAGIC to "lobo", Style.MELEE to "lechuza"), forms)
    }

    @Test
    fun `lo que anula un golpe se gasta de uno en uno y todo junto no hace invencible`() {
        val four = arrayOf("monje-1", "paladin-9", "duelista-2", "umbrio-9")
        val strong = Fighter("jefe", 1e6, 500.0, 20.0, isBoss = true)
        for (hero in engine.content.heroes) {
            val (result, turns) = duel(hero.id, strong, *four)
            assertTrue(hero.id, !result.won)
            val stops = turns.mapNotNull { it.guard }.filter { it in setOf(SpecialType.BELL, SpecialType.HALO, SpecialType.CAPE, SpecialType.CAPTAIN) }
            assertTrue("${hero.id}: $stops", SpecialType.CAPE in stops && stops.count { it == SpecialType.CAPE } == 1 && stops.count { it == SpecialType.BELL } <= 1)
            assertTrue("aguanta más que sin ellos", result.rounds > duel(hero.id, strong).first.rounds)
        }
    }

    @Test
    fun `cualquier talento sirve a cualquier heroe`() {
        // Lo que se nota fuera del combate: las almas y los libros.
        val outside = setOf(SpecialType.SOULS, SpecialType.LIBRARY)
        // El turno de más es de quien se transforma. La vida que da el mismo talento es para todos.
        val lynx = setOf(SpecialType.FORM_TURNS)
        val foes = listOf(dummy.copy(attack = 150.0), dummy.copy(attack = 250.0, isBoss = true, isStrong = true), dummy.copy(attack = 110.0, isArmored = true)).map { it.copy(maxHp = 9000.0) } + dummy.copy(maxHp = 500.0) + dummy.copy(maxHp = 50_000.0)
        val useless = mutableListOf<String>()
        for (hero in engine.content.heroes) for (t in engine.content.regions.flatMap { it.talents }) {
            if (t.specials.isEmpty() || t.specials.all { it.type in outside || it.type in lynx && t.effects.isNotEmpty() }) continue
            fun all(vararg talents: String) = listOf(0.1, 0.4).flatMap { crit -> foes.map { foe -> duel(hero.id, foe, *talents) { it.copy(crit = crit, dodge = 0.1, ally = 0.1, carried = 0.9, rareLeft = 99, speed = 1.0) } } }
            // Al principio ya hay ventaja de estilo fuera del combate, y el séquito lo suma el motor.
            if (t.specials.any { it.type == SpecialType.SHAPESHIFT || it.type == SpecialType.MINION }) continue
            if (all(t.id) == all()) useless += "${t.id} para ${hero.id}"
        }
        assertEquals(emptyList<String>(), useless)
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
