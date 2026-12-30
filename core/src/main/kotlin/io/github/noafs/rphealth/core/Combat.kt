package io.github.noafs.rphealth.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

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
    /** Golpe extra de los que ha levantado, en veces su ataque. */
    val retinue: Double = 0.0,
    /** Golpe extra del aliado cada turno, en veces el ataque del héroe. */
    val ally: Double = 0.0,
    /** Se lanzan por turno, uno cada [spellEvery] rondas. */
    val spells: List<Spell> = emptyList(),
    val spellEvery: Int = 4,
    /** null: no tiene, como los monstruos. */
    val resource: Resource? = null,
    /** Lo que lanza gastando [resource], por turno. */
    val skills: List<Spell> = emptyList(),
    /** Lo que ponen las maldiciones: vida que pierde cada turno, cuánto le curan las curas, cuánto más daño recibe y cuánto más gasta. */
    val bleed: Double = 0.0,
    val healing: Double = 1.0,
    val brittle: Double = 1.0,
    val clumsy: Double = 1.0,
    /** Golpes por turno. Cada uno es más flojo cuantos más da, así que lo que cambia es el ritmo. */
    val speed: Double = 1.0,
    /** Parte de la defensa del otro que no cuenta contra sus golpes. */
    val pierce: Double = 0.0,
    /** Turnos que un enemigo normal tarda en llegar a tocarle. */
    val reach: Int = 0,
    /** Por cuánto se multiplican los golpes de un jefe. */
    val fromBoss: Double = 1.0,
    val isBoss: Boolean = false,
)

/** Cómo queda todo al acabar un turno. [cast] es lo que ha lanzado el héroe, y [windup], que no ha llegado a golpear porque su arma pesa.
 * De su recurso, [ready] es lo que tiene al ir a actuar, ya recuperado; [left], lo que le queda tras lanzar, y [power], con lo que acaba.
 */
@Serializable
data class Turn(val hero: Int, val enemy: Int, val power: Int = 0, val cast: String? = null, val windup: Boolean = false, val ready: Int = power, val left: Int = ready)

data class FightResult(val won: Boolean, val hpLeft: Double, val rounds: Int)

object Combat {
    const val MAX_ROUNDS = 40
    private const val CRIT_MULTIPLIER = 1.75
    private const val BOLT_EVERY = 3
    private const val FIRST_SPELL = 2
    private const val HEAL_BELOW = 0.7

    /** Combate por turnos sin intervención. El héroe pega primero; agotar los turnos cuenta como derrota. */
    fun fight(hero: Fighter, heroHp: Double, monster: Fighter, rng: Rng, turns: MutableList<Turn>? = null): FightResult {
        var hp = heroHp
        var enemy = monster.maxHp
        var windUsed = false
        var casts = 0
        var weakened = 1.0
        val specials = hero.specials
        val resource = hero.resource
        var power = resource?.start ?: 0.0
        var ready = power
        var left = power
        var used = 0
        var answer = 0.0
        // Cualquier arma golpea en el primer turno.
        var swing = 1 - hero.speed
        var strikes = 0
        fun note(cast: Spell?) { turns?.add(Turn(max(0.0, hp).roundToInt(), max(0.0, enemy).roundToInt(), power.roundToInt(), cast?.id, strikes == 0, ready.roundToInt(), left.roundToInt())) }
        fun heal(amount: Double) { hp = min(hero.maxHp, hp + hero.maxHp * amount * hero.healing) }
        for (round in 1..MAX_ROUNDS) {
            swing += hero.speed
            strikes = (swing + 1e-9).toInt()
            swing -= strikes
            var blow = 0.0
            repeat(strikes) { blow += hit(hero, monster, rng) / hero.speed }
            if (round == 1) specials[SpecialType.FIRST_BLOW]?.let { blow *= it }
            specials[SpecialType.RAGE]?.let { blow *= 1 + it * (1 - (hp / hero.maxHp).coerceIn(0.0, 1.0)) }
            blow += hero.attack * hero.edge * hero.retinue * 100 / (100 + monster.defense)
            blow += hero.attack * hero.ally * 100 / (100 + monster.defense)
            if (round % BOLT_EVERY == 0) specials[SpecialType.BOLT]?.let { blow += hero.attack * hero.edge * it }
            var shield = 1.0
            fun cast(spell: Spell) = when (spell.effect) {
                SpellEffect.BOLT -> blow += hero.attack * hero.edge * spell.value
                SpellEffect.HEAL -> heal(spell.value)
                SpellEffect.SHIELD -> shield *= 1 - spell.value
                SpellEffect.WEAKEN -> weakened *= 1 - spell.value
            }
            var cast: Spell? = null
            if (resource != null) {
                if (round > 1) power = min(Resource.FULL, power + resource.perTurn)
                ready = power
                val cost = resource.cost * hero.clumsy
                if (power >= cost) {
                    // Una cura se guarda hasta que haga falta.
                    cast = hero.skills.indices.map { hero.skills[(used + it) % hero.skills.size] }.firstOrNull { it.effect != SpellEffect.HEAL || hp < hero.maxHp * HEAL_BELOW }
                    cast?.let { used = hero.skills.indexOf(it) + 1; power -= cost; cast(it) }
                }
                left = power
            }
            if (hero.spells.isNotEmpty() && round % hero.spellEvery == FIRST_SPELL) {
                val spell = hero.spells[casts++ % hero.spells.size]
                cast(spell)
                if (cast == null) cast = spell
            }
            if (resource != null && strikes > 0 && blow > 0) power = min(Resource.FULL, power + resource.perHit * strikes / hero.speed)
            // La respuesta al golpe que paró en el turno anterior.
            blow += answer
            answer = 0.0
            enemy -= blow
            specials[SpecialType.LIFESTEAL]?.let { hp = min(hero.maxHp, hp + blow * it * hero.healing) }
            if (enemy <= 0) {
                note(cast)
                return FightResult(true, hp, round)
            }

            var taken = hit(monster, hero, rng) * shield * weakened * hero.brittle
            specials[SpecialType.COUNTER]?.let {
                if (rng.nextDouble() < it) taken = 0.0
                if (taken == 0.0) answer = hero.attack * hero.edge / 2 * 100 / (100 + monster.defense)
            }
            if (monster.isBoss) taken *= hero.fromBoss
            if (round <= (if (monster.isBoss) 0 else hero.reach) + (specials[SpecialType.DISTANCE] ?: 0.0)) taken = 0.0
            if (resource != null && taken > 0) power = (power + resource.perWound).coerceIn(0.0, Resource.FULL)
            hp -= taken + hero.maxHp * hero.bleed
            if (!windUsed && hp > 0 && hp < hero.maxHp / 4) specials[SpecialType.SECOND_WIND]?.let {
                heal(it)
                windUsed = true
            }
            note(cast)
            if (hp <= 0) return FightResult(false, 0.0, round)
        }
        return FightResult(false, hp, MAX_ROUNDS)
    }

    private fun hit(from: Fighter, to: Fighter, rng: Rng): Double {
        val roll = rng.nextInt(20) + 1
        if (rng.nextDouble() < to.dodge) return 0.0
        var damage = from.attack * from.edge * 100 / (100 + to.defense * (1 - from.pierce))
        damage *= when (roll) {
            1 -> 0.5
            20 -> 1.5
            else -> 0.85 + roll * 0.015
        }
        if (rng.nextDouble() < from.crit) damage *= CRIT_MULTIPLIER
        return damage
    }
}
