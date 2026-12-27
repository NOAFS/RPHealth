package io.github.noafs.andanza.core

import kotlin.math.min

/** SplitMix64. Su estado se guarda en la partida, así el mismo guardado da siempre el mismo resultado. */
class Rng(var state: Long) {
    fun nextLong(): Long {
        state += -0x61c8864680b583ebL
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    fun nextDouble(): Double = (nextLong() ushr 11) * (1.0 / (1L shl 53))
    fun nextInt(bound: Int): Int = (nextDouble() * bound).toInt()
}

data class Fighter(
    val name: String,
    val maxHp: Double,
    val attack: Double,
    val defense: Double,
    val crit: Double = 0.05,
    val dodge: Double = 0.0,
    val specials: Map<SpecialType, Double> = emptyMap(),
    /** Por la ventaja o desventaja de estilo. */
    val edge: Double = 1.0,
    /** Golpe extra del aliado cada turno, en veces el ataque del héroe. */
    val ally: Double = 0.0,
    /** Se lanzan por turno, uno cada [spellEvery] rondas. */
    val spells: List<Spell> = emptyList(),
    val spellEvery: Int = 4,
)

data class FightResult(val won: Boolean, val hpLeft: Double, val rounds: Int)

object Combat {
    const val MAX_ROUNDS = 40
    private const val CRIT_MULTIPLIER = 1.75
    private const val BOLT_EVERY = 3
    private const val FIRST_SPELL = 2

    /** Combate por turnos sin intervención. El héroe pega primero; agotar los turnos cuenta como derrota. */
    fun fight(hero: Fighter, heroHp: Double, monster: Fighter, rng: Rng): FightResult {
        var hp = heroHp
        var enemy = monster.maxHp
        var windUsed = false
        var casts = 0
        var weakened = 1.0
        val specials = hero.specials
        for (round in 1..MAX_ROUNDS) {
            var blow = hit(hero, monster, rng)
            if (round == 1) specials[SpecialType.FIRST_BLOW]?.let { blow *= it }
            specials[SpecialType.RAGE]?.let { blow *= 1 + it * (1 - (hp / hero.maxHp).coerceIn(0.0, 1.0)) }
            specials[SpecialType.MINION]?.let { blow += hero.attack * hero.edge * it * 100 / (100 + monster.defense) }
            blow += hero.attack * hero.ally * 100 / (100 + monster.defense)
            if (round % BOLT_EVERY == 0) specials[SpecialType.BOLT]?.let { blow += hero.attack * hero.edge * it }
            var shield = 1.0
            if (hero.spells.isNotEmpty() && round % hero.spellEvery == FIRST_SPELL) {
                val spell = hero.spells[casts++ % hero.spells.size]
                when (spell.effect) {
                    SpellEffect.BOLT -> blow += hero.attack * hero.edge * spell.value
                    SpellEffect.HEAL -> hp = min(hero.maxHp, hp + hero.maxHp * spell.value)
                    SpellEffect.SHIELD -> shield = 1 - spell.value
                    SpellEffect.WEAKEN -> weakened *= 1 - spell.value
                }
            }
            enemy -= blow
            if (enemy <= 0) return FightResult(true, hp, round)

            var taken = hit(monster, hero, rng) * shield * weakened
            specials[SpecialType.THICK_SKIN]?.let { if (hp < hero.maxHp / 2) taken *= 1 - it }
            hp -= taken
            if (!windUsed && hp > 0 && hp < hero.maxHp / 4) specials[SpecialType.SECOND_WIND]?.let {
                hp += hero.maxHp * it
                windUsed = true
            }
            if (hp <= 0) return FightResult(false, 0.0, round)
        }
        return FightResult(false, hp, MAX_ROUNDS)
    }

    private fun hit(from: Fighter, to: Fighter, rng: Rng): Double {
        val roll = rng.nextInt(20) + 1
        if (rng.nextDouble() < to.dodge) return 0.0
        var damage = from.attack * from.edge * 100 / (100 + to.defense)
        damage *= when (roll) {
            1 -> 0.5
            20 -> 1.5
            else -> 0.85 + roll * 0.015
        }
        if (rng.nextDouble() < from.crit) damage *= CRIT_MULTIPLIER
        return damage
    }
}
