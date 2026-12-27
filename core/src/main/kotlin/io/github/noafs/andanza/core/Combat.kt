package io.github.noafs.andanza.core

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
    val passive: Passive? = null,
)

data class FightResult(val won: Boolean, val hpLeft: Double, val rounds: Int)

object Combat {
    const val MAX_ROUNDS = 40
    private const val CRIT_MULTIPLIER = 1.75

    /** Combate por turnos sin intervención. El héroe pega primero; agotar los turnos cuenta como derrota. */
    fun fight(hero: Fighter, heroHp: Double, monster: Fighter, rng: Rng): FightResult {
        var hp = heroHp
        var enemy = monster.maxHp
        var windUsed = false
        for (round in 1..MAX_ROUNDS) {
            var blow = hit(hero, monster, rng)
            if (round == 1 && hero.passive?.type == PassiveType.FIRST_BLOW) blow *= hero.passive.value
            enemy -= blow
            if (enemy <= 0) return FightResult(true, hp, round)

            var taken = hit(monster, hero, rng)
            if (hero.passive?.type == PassiveType.THICK_SKIN && hp < hero.maxHp / 2) taken *= 1 - hero.passive.value
            hp -= taken
            if (!windUsed && hero.passive?.type == PassiveType.SECOND_WIND && hp > 0 && hp < hero.maxHp / 4) {
                hp += hero.maxHp * hero.passive.value
                windUsed = true
            }
            if (hp <= 0) return FightResult(false, 0.0, round)
        }
        return FightResult(false, hp, MAX_ROUNDS)
    }

    private fun hit(from: Fighter, to: Fighter, rng: Rng): Double {
        val roll = rng.nextInt(20) + 1
        if (rng.nextDouble() < to.dodge) return 0.0
        var damage = from.attack * 100 / (100 + to.defense)
        damage *= when (roll) {
            1 -> 0.5
            20 -> 1.5
            else -> 0.85 + roll * 0.015
        }
        if (rng.nextDouble() < from.crit) damage *= CRIT_MULTIPLIER
        return damage
    }
}
