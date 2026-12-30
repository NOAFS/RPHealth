package io.github.noafs.rphealth.core

import kotlin.math.ceil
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
    val specials: List<Special> = emptyList(),
    /** Por la ventaja o desventaja de estilo. */
    val edge: Double = 1.0,
    /** Golpe extra de los que ha levantado, en veces su ataque. */
    val retinue: Double = 0.0,
    /** Golpe extra del aliado cada turno, en veces el ataque del héroe. */
    val ally: Double = 0.0,
    /** Se lanzan por turno, uno cada [spellEvery] rondas, y no gastan. */
    val spells: List<Spell> = emptyList(),
    val spellEvery: Int = 4,
    /** null: no tiene, como los monstruos. */
    val resource: Resource? = null,
    /** Lo que lanza gastando [resource], por turno. */
    val skills: List<Spell> = emptyList(),
    /** Lo que lanza, por turno y sin gastar, cada vez que la barra llega a la mitad. */
    val halfway: List<Spell> = emptyList(),
    /** Sus golpes, los de su otra forma y los que lleva contados para el día. */
    val moves: List<Move> = emptyList(),
    val forms: List<Move> = emptyList(),
    val rare: List<Move> = emptyList(),
    val rareLeft: Int = 0,
    /** Parte de la barra que le quedó del combate anterior. */
    val carried: Double = 0.0,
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
    /** Si pega más fuerte o va más protegido que los de su etapa, y con qué estilo pelea. */
    val isStrong: Boolean = false,
    val isArmored: Boolean = false,
    val style: Style = Style.MELEE,
) {
    private val totals = specials.filter { it.on.isEmpty() }.groupBy { it.type }.mapValues { (_, all) -> all.sumOf { it.value } }

    fun has(type: SpecialType) = type in totals
    fun of(type: SpecialType): Double = totals[type] ?: 0.0

    /** Lo que cabe en su barra, y con cuánto empieza. Lo que sobra al empezar rebosa. */
    val full: Double = resource?.let { it.full + if (it.way == Way.QUIVER) of(SpecialType.QUIVER) else 0.0 } ?: 0.0
    val start: Double = resource?.let { r ->
        val more = of(SpecialType.HEADSTART) * full + of(SpecialType.CARRY) * carried * full
        // En las barras que se cuentan de una en una no hay medios puntos.
        r.start + (full - r.full) + if (r.full < Resource.FULL) ceil(more - 1e-9) else more
    } ?: 0.0

    /** Lo que vale [type] ahora. Un talento de un golpe que este héroe no tiene se aplica a su habilidad. */
    fun on(type: SpecialType, doing: Set<String>, paid: Boolean): Double = specials.sumOf { sp ->
        if (sp.type != type) 0.0
        else if (sp.on.any { it in known }) { if (sp.on.any { it in doing }) sp.value else 0.0 }
        else if (paid) sp.value else 0.0
    }

    /** Si [type] es de un golpe que este héroe sí tiene. */
    fun knows(type: SpecialType) = specials.any { sp -> sp.type == type && sp.on.any { it in known } }

    private val known: Set<String> = (moves + forms + rare).map { it.id }.toSet() + skills.map { it.id }
}

/**
 * Cómo queda todo al acabar un turno. [cast] es lo que ha lanzado el héroe; [move], con qué golpe ha pegado, y [windup], que no ha llegado a golpear porque su arma pesa.
 * De su recurso, [ready] es lo que tiene al ir a actuar, ya recuperado; [left], lo que le queda tras lanzar, y [power], con lo que acaba.
 * [form] es el animal en que se ha convertido, [guard], lo que ha parado el golpe del enemigo, y [helped], los talentos que han salido.
 */
@Serializable
data class Turn(
    val hero: Int, val enemy: Int, val power: Int = 0, val cast: String? = null, val windup: Boolean = false, val ready: Int = power, val left: Int = ready,
    val move: String? = null, val form: String? = null, val guard: SpecialType? = null, val helped: Set<SpecialType> = emptySet(),
)

/** [rare] son los golpes contados que ha gastado, y [power], la parte de la barra que le queda. */
data class FightResult(val won: Boolean, val hpLeft: Double, val rounds: Int, val rare: Int = 0, val power: Double = 0.0)

object Combat {
    const val MAX_ROUNDS = 40

    /** Cada cuántas flechas sale la habilidad. */
    const val SKILL_ARROW = 3

    /** Lo que dura la otra forma del druida. */
    const val FORM_TURNS = 3

    /** Lo que recarga el carcaj, para contarlo en pantalla. */
    const val RELOAD = "recarga"

    /** Combate por turnos sin intervención. El héroe pega primero; agotar los turnos cuenta como derrota. */
    fun fight(hero: Fighter, heroHp: Double, monster: Fighter, rng: Rng, turns: MutableList<Turn>? = null): FightResult = Duel(hero, heroHp, monster, rng, turns).fight()
}

private class Duel(private val hero: Fighter, private var hp: Double, private val monster: Fighter, private val rng: Rng, private val turns: MutableList<Turn>?) {
    private val resource = hero.resource
    private var enemy = monster.maxHp
    private var round = 0

    // ---------- La barra ----------
    private var power = hero.start
    private val isQuiver = resource?.way == Way.QUIVER
    private val isMoon = resource?.way == Way.MOON

    /** Su barra se cuenta de uno en uno: puntos o flechas. */
    private val counts = resource != null && resource.full < Resource.FULL

    /** A quien gasta la barra entera, la torpeza se la llena más despacio; a los demás les cuesta más. */
    private val isWhole = resource != null && resource.cost >= resource.full
    private val cost = resource?.let { it.cost * (1 - hero.of(SpecialType.CHEAP)) * if (isWhole) 1.0 else hero.clumsy } ?: 0.0
    private var pace = (1 + hero.of(SpecialType.FILL)) / if (isWhole) hero.clumsy else 1.0
    private var ready = power
    private var left = power
    private var used = 0
    private var halves = 0
    private var isPastHalf = false
    private var paidOnce = false
    private var justShook = false
    private var arrows = 0
    private var rareUsed = 0
    private var formLeft = 0
    private var form: Move? = null

    // ---------- Lo que arrastra cada uno ----------
    private var weakened = 1.0
    private var dazed = 0.0
    private var dazeLeft = 0
    private var broken = 0.0
    private var brokenLeft = 0
    private val burns = mutableListOf<Burn>()
    private var venom = 0
    private var stolen = 1.0
    private var answer = 0.0
    private var parried = false
    private var scars = 0
    private var steppedBack = false
    private var swing = 1 - hero.speed
    private var strikes = 0
    private var blows = 0
    private var spellsCast = 0
    private var halo = false
    private var isHit = false
    private val spent = mutableSetOf<SpecialType>()

    private class Burn(val each: Double, var left: Int)

    private fun gain(amount: Double) {
        if (power < hero.full || amount < 0) power = (power + amount * if (amount > 0) pace else 1.0).coerceIn(0.0, hero.full)
    }

    private fun heal(amount: Double) { hp = min(hero.maxHp, hp + hero.maxHp * amount * hero.healing) }

    /** Una vez por combate. */
    private fun once(type: SpecialType) = hero.has(type) && spent.add(type)

    fun fight(): FightResult {
        val attack = hero.attack * hero.edge
        val castPower = 1 + hero.of(SpecialType.CAST_POWER)
        while (++round <= Combat.MAX_ROUNDS) {
            val helped = mutableSetOf<SpecialType>()
            var guard: SpecialType? = null
            if (round > 1) {
                if (resource != null && form == null) gain(resource.perTurn)
                if (hero.has(SpecialType.SAP)) heal(hero.of(SpecialType.SAP))
            }
            ready = power

            // ---------- Qué hace ----------
            val isReloading = isQuiver && power < cost - 1e-9
            if (isReloading) { strikes = 0; power = hero.full; arrows = 0 } else {
                swing += hero.speed
                strikes = (swing + 1e-9).toInt()
                swing -= strikes
            }
            var cast: Spell? = null
            var paid = false
            var isLastArrow = false
            var shield = 1.0
            var bolt = 0.0
            fun cast(spell: Spell) {
                when (spell.effect) {
                    SpellEffect.BOLT -> bolt += attack * spell.value * castPower
                    SpellEffect.HEAL -> heal(spell.value)
                    SpellEffect.SHIELD -> shield *= 1 - spell.value
                    SpellEffect.WEAKEN -> weakened *= 1 - spell.value
                }
                if (spell.heal > 0) heal(spell.heal)
            }
            fun choose(): Spell? = hero.skills.indices.map { hero.skills[(used + it) % hero.skills.size] }
                // Una cura se guarda hasta que haga falta.
                .firstOrNull { it.effect != SpellEffect.HEAL || hp < hero.maxHp * HEAL_BELOW }?.also { used = hero.skills.indexOf(it) + 1 }

            if (resource != null && !isReloading && form == null) {
                if (isQuiver) {
                    if (strikes > 0) {
                        power = max(0.0, power - cost * (1 - hero.of(SpecialType.KEEP)))
                        isLastArrow = power < cost - 1e-9
                        if (++arrows % Combat.SKILL_ARROW == 0) { cast = choose(); paid = cast != null; if (paid && !paidOnce && hero.has(SpecialType.QUAKE)) helped += SpecialType.QUAKE }
                    }
                } else if (power >= cost - 1e-9 && (!hero.has(SpecialType.QUAKE) || isWhole || resource.casts || justShook || power >= hero.full - 1e-9)) {
                    cast = choose()
                    if (cast != null) {
                        paid = true
                        if (hero.has(SpecialType.QUAKE)) {
                            // Quien puede guardar la barra espera a tenerla llena. Los demás, la primera vez.
                            val holds = !isWhole && !resource.casts
                            if (if (holds) !justShook else !paidOnce) helped += SpecialType.QUAKE
                            justShook = holds && !justShook
                        }
                        if (isMoon) {
                            form = hero.forms.firstOrNull { hero.has(SpecialType.SHAPESHIFT) && it.style?.beats(monster.style) == true } ?: hero.forms.first()
                            formLeft = Combat.FORM_TURNS + hero.of(SpecialType.FORM_TURNS).roundToInt()
                        } else {
                            power = max(0.0, power - cost) + cost * hero.of(SpecialType.KEEP)
                            pace *= 1 + resource.learns
                        }
                        isPastHalf = false
                    }
                }
            }
            cast?.let(::cast)
            if (cast == null && form == null && resource != null && hero.halfway.isNotEmpty() && !isPastHalf && power >= cost / 2) {
                isPastHalf = true
                cast = hero.halfway[halves++ % hero.halfway.size].also(::cast)
            }
            left = power
            if (hero.spells.isNotEmpty() && round % hero.spellEvery == FIRST_SPELL) {
                val spell = hero.spells[spellsCast++ % hero.spells.size]
                cast(spell)
                if (cast == null) cast = spell
            }
            if (paid && once(SpecialType.HOURGLASS)) { (if (isMoon || isQuiver) cast else choose())?.let(::cast); helped += SpecialType.HOURGLASS }
            val move = when {
                isReloading -> null
                form != null -> form
                paid && isQuiver && cast == hero.skills.first() && rareUsed < hero.rareLeft -> hero.rare.firstOrNull(::fits)?.also { rareUsed++ }
                paid -> null
                strikes == 0 -> null
                else -> hero.moves.firstOrNull(::fits)
            }
            val doing = setOfNotNull(move?.id, cast?.id)
            fun on(type: SpecialType) = hero.on(type, doing, paid)

            // ---------- El golpe ----------
            val armor = monster.defense * (1 - broken)
            val pierce = 1 - (1 - hero.pierce) * (1 - (move?.pierce ?: 0.0)) * (1 - min(1.0, on(SpecialType.PIERCE)))
            var blow = 0.0
            val hits = strikes * (move?.hits ?: 1)
            for (n in 0 until hits) {
                val sure = n == 0 && (cast?.crit == true || blows == 0 && hero.has(SpecialType.FIRST_CRIT))
                val (damage, isCrit) = strike(hero, armor * (1 - pierce), sure)
                blow += damage / hero.speed * (move?.power ?: 1.0)
                blows++
                if (resource != null) {
                    gain((resource.perHit / if (counts) 1.0 else hero.speed) + hero.of(SpecialType.HIT_POWER) * hero.full)
                    if (isCrit) gain(hero.of(SpecialType.CRIT_POWER) * hero.full + if (isQuiver) 1.0 else 0.0)
                }
                if (hero.has(SpecialType.POISON)) venom = min(VENOM, venom + 1)
                if (blows % EVERY_HAMMER == 0 && hero.has(SpecialType.HAMMER)) { bolt += attack * hero.of(SpecialType.HAMMER); helped += SpecialType.HAMMER }
            }
            if (round == 1) {
                if (hero.has(SpecialType.FIRST_BLOW)) blow *= hero.of(SpecialType.FIRST_BLOW)
                if (hero.has(SpecialType.OPENING)) blow += strike(hero, armor * (1 - pierce), false).first * hero.of(SpecialType.OPENING)
            }
            if (strikes > 0) on(SpecialType.FLURRY).let { if (it > 0) blow += strike(hero, armor * (1 - pierce), false).first * it }
            if (form != null) blow *= castPower
            if (isLastArrow && hero.has(SpecialType.VOLLEY) || !isQuiver && hero.has(SpecialType.VOLLEY) && round % EVERY_VOLLEY == 0) { blow *= 1 + 2 * hero.of(SpecialType.VOLLEY); helped += SpecialType.VOLLEY }
            if (hero.has(SpecialType.RAGE)) blow *= 1 + hero.of(SpecialType.RAGE) * (1 - (hp / hero.maxHp).coerceIn(0.0, 1.0))
            if (parried && blow > 0) { blow *= 1 + hero.of(SpecialType.AFTER_PARRY); parried = false }
            if (hero.has(SpecialType.LASTING)) blow *= 1 + hero.of(SpecialType.LASTING) * min(TOP, round - 1)
            if (paid && hero.has(SpecialType.CUTS)) { if (counts && !isQuiver) gain(2.0) else bolt += 2 * attack * hero.of(SpecialType.CUTS); helped += SpecialType.CUTS }

            // ---------- Lo que pelea con él ----------
            val shown = 100 / (100 + armor)
            val friends = (hero.retinue + hero.ally * (1 + hero.of(SpecialType.BANNER))) * (1 + hero.of(SpecialType.RANKS)) * attack * shown
            var extra = friends + answer
            answer = 0.0
            if (hero.has(SpecialType.LEND)) hp = min(hero.maxHp, hp + friends * hero.of(SpecialType.LEND) * hero.healing)
            if (round % EVERY_BOLT == 0 && hero.has(SpecialType.BOLT)) { bolt += attack * hero.of(SpecialType.BOLT); helped += SpecialType.BOLT }
            if (round % EVERY_FALCON == 0 && hero.has(SpecialType.FALCON)) { extra += attack * hero.of(SpecialType.FALCON) * shown; helped += SpecialType.FALCON }
            if (round % EVERY_FINGER == 0 && hero.has(SpecialType.FINGER)) { bolt += attack * hero.of(SpecialType.FINGER); helped += SpecialType.FINGER }
            bolt += attack * hero.of(SpecialType.WISP)
            val isComing = round <= (if (monster.isBoss) 0 else hero.reach) + hero.of(SpecialType.DISTANCE)
            if ((isComing || round == 1) && hero.has(SpecialType.KNIVES)) { extra += attack * hero.of(SpecialType.KNIVES) * shown; helped += SpecialType.KNIVES }
            if (round == 2 && once(SpecialType.STEAL)) { stolen = 1 + hero.of(SpecialType.STEAL); weakened /= stolen; helped += SpecialType.STEAL }
            for (b in burns) { bolt += b.each; b.left-- }
            burns.removeAll { it.left <= 0 }
            bolt += attack * hero.of(SpecialType.POISON) * venom

            var dealt = (blow + bolt + extra) * stolen * (1 + hero.of(SpecialType.CURSE) * min(TOP, round - 1))
            if (enemy < monster.maxHp / 2) dealt *= 1 + hero.of(SpecialType.FINISHER)
            enemy -= dealt
            if (hero.has(SpecialType.LIFESTEAL)) hp = min(hero.maxHp, hp + dealt * hero.of(SpecialType.LIFESTEAL) * hero.healing)

            // ---------- Lo que deja hecho ----------
            (move?.heal ?: 0.0).let { if (it > 0) heal(it) }
            on(SpecialType.MEND).let { if (it > 0) heal(it) }
            if (brokenLeft > 0 && --brokenLeft == 0) broken = 0.0
            if (dazeLeft > 0 && --dazeLeft == 0) dazed = 0.0
            val daze = (move?.daze ?: 0.0) + on(SpecialType.DAZE)
            if (daze > 0) { dazed = max(dazed, min(MOST_DAZED, daze)); dazeLeft = max(dazeLeft, (move?.turns?.takeIf { move.daze > 0 } ?: 1) + if (move?.daze ?: 0.0 > 0) hero.of(SpecialType.DAZE_TURNS).roundToInt() else 0) }
            val burn = (move?.burn ?: 0.0) + on(SpecialType.BURN)
            if (burn > 0) burns += Burn(attack * burn, (move?.turns?.takeIf { move.burn > 0 } ?: BURN) + hero.of(SpecialType.BURN_TURNS).roundToInt())
            val breaks = (move?.breaks ?: 0.0) + on(SpecialType.BREAK)
            if (breaks > 0) { broken = max(broken, min(1.0, breaks)); brokenLeft = BROKEN }
            if (on(SpecialType.HALO) > 0 && (!paidOnce || hero.knows(SpecialType.HALO))) halo = true
            val isShaken = SpecialType.QUAKE in helped
            if (paid) paidOnce = true

            val shape = form?.id
            fun note() { turns?.add(Turn(round(hp), round(enemy), round(power), cast?.id ?: Combat.RELOAD.takeIf { isReloading }, strikes == 0 && !isReloading, round(ready), round(left), move?.id, shape, guard, helped)) }
            if (enemy <= 0) {
                note()
                return result(true)
            }

            // ---------- El enemigo ----------
            if (!isComing && !isShaken) {
                var dodge = hero.dodge + (move?.dodge ?: 0.0)
                if (steppedBack) dodge += hero.of(SpecialType.STEP_BACK)
                if (isReloading || paid && !isQuiver || form != null) dodge += hero.of(SpecialType.SPEND_DODGE)
                steppedBack = false
                val parry = (resource?.let { it.parry * (1 + power / hero.full) } ?: 0.0) + hero.of(SpecialType.PARRY)
                if (rng.nextDouble() < parry) {
                    guard = SpecialType.PARRY
                    parried = true
                    answer = attack * ((if (resource != null && resource.parry > 0) 1.0 else 0.5) + hero.of(SpecialType.ANSWER)) * shown
                    avoided()
                } else if (rng.nextDouble() < min(MOST_DODGE, dodge)) {
                    parried = true
                    if ((move?.dodge ?: 0.0) > 0 && form == null) answer = attack / 2 * shown
                    avoided()
                } else guard = suffer(strike(monster, hero.defense, false).first * shield)
            }
            hp -= hero.maxHp * hero.bleed
            if (hp > 0 && hp < hero.maxHp / 2 && once(SpecialType.OATH)) { gain(hero.of(SpecialType.OATH) * hero.full); helped += SpecialType.OATH }
            if (hp > 0 && hp < hero.maxHp / 4 && once(SpecialType.SECOND_WIND)) { heal(hero.of(SpecialType.SECOND_WIND)); helped += SpecialType.SECOND_WIND }
            if (form != null) {
                val all = Combat.FORM_TURNS + hero.of(SpecialType.FORM_TURNS).roundToInt()
                val keep = min(MOST_KEPT, hero.of(SpecialType.KEEP) + hero.of(SpecialType.CARRY) / 2)
                formLeft--
                // La luna mengua a la vista, turno a turno.
                power = hero.full * (keep + (1 - keep) * formLeft / all)
                if (formLeft == 0) form = null
            }
            note()
            if (hp <= 0) return result(false)
        }
        return result(false)
    }

    private fun result(won: Boolean) = FightResult(won, if (won || round > Combat.MAX_ROUNDS) hp else 0.0, min(round, Combat.MAX_ROUNDS), rareUsed, if (hero.full > 0) min(1.0, power / hero.full) else 0.0)

    private fun round(v: Double) = max(0.0, v).roundToInt()

    private fun avoided() = gain((resource?.perDodge ?: 0.0) + hero.of(SpecialType.DODGE_POWER) * hero.full)

    private fun fits(m: Move) = when (m.at) {
        Moment.HURT -> hp < hero.maxHp * m.below
        Moment.FINISH -> enemy < monster.maxHp * m.below
        Moment.FRESH -> enemy > monster.maxHp * m.below
        Moment.STRONG -> monster.isStrong && dazeLeft <= 1
        Moment.ARMORED -> monster.isArmored
        Moment.UNBURNT -> burns.isEmpty()
        Moment.ANY -> true
    }

    /** Lo que le llega de un golpe que no ha podido evitar. Devuelve qué lo ha parado. */
    private fun suffer(raw: Double): SpecialType? {
        var guard: SpecialType? = null
        var taken = raw * weakened * (1 - dazed) * hero.brittle * (1 - hero.of(SpecialType.WARD))
        if (monster.isBoss) taken *= hero.fromBoss * (1 - hero.of(SpecialType.BOSS_WARD))
        if (round <= 2) taken *= 1 - hero.of(SpecialType.VIGIL)
        taken *= 1 - hero.of(SpecialType.SCARS) * scars
        if (monster.isBoss && !isHit && hero.has(SpecialType.BOSS_FIRST)) { taken *= 1 - hero.of(SpecialType.BOSS_FIRST); guard = SpecialType.BOSS_FIRST }
        if (once(SpecialType.PAPER)) { taken *= 1 - hero.of(SpecialType.PAPER); guard = SpecialType.PAPER }
        if (hero.has(SpecialType.FOREARM) && rng.nextDouble() < hero.of(SpecialType.FOREARM)) { taken /= 2; guard = SpecialType.FOREARM }
        isHit = true
        // Cada cosa que anula un golpe se guarda para cuando hace falta, y nunca se gastan dos en el mismo.
        val stop = when {
            halo -> SpecialType.HALO.also { halo = false }
            taken > hero.maxHp * CAPE_FROM && once(SpecialType.CAPE) -> SpecialType.CAPE
            hp - taken < hero.maxHp / 2 && once(SpecialType.BELL) -> SpecialType.BELL
            hp - taken < hero.maxHp / 4 && once(SpecialType.CAPTAIN) -> SpecialType.CAPTAIN
            else -> null
        }
        if (stop != null) return stop
        if (taken > hero.maxHp * HARD) scars = min(MOST_SCARS, scars + 1)
        steppedBack = true
        hp -= taken
        if (resource != null) gain(resource.perWound)
        return guard
    }

    /** El daño y si ha sido crítico. [defense] es la que cuenta contra ese golpe. */
    private fun strike(from: Fighter, defense: Double, sure: Boolean): Pair<Double, Boolean> {
        val roll = rng.nextInt(20) + 1
        var damage = from.attack * from.edge * 100 / (100 + defense)
        damage *= when (roll) {
            1 -> 0.5
            20 -> 1.5
            else -> 0.85 + roll * 0.015
        }
        val isCrit = rng.nextDouble() < from.crit || sure
        return (if (isCrit) damage * CRIT_MULTIPLIER else damage) to isCrit
    }

    private companion object {
        const val CRIT_MULTIPLIER = 1.75
        const val FIRST_SPELL = 2
        const val HEAL_BELOW = 0.7
        const val EVERY_BOLT = 3
        const val EVERY_HAMMER = 3
        const val EVERY_FALCON = 3
        const val EVERY_FINGER = 5
        const val EVERY_VOLLEY = 6

        /** Turnos que dura lo que quema o rompe la armadura si no se dice otra cosa. */
        const val BURN = 2
        const val BROKEN = 2

        /** Hasta cuántas veces se suman el veneno, las cicatrices y lo que crece cada turno. */
        const val VENOM = 5
        const val MOST_SCARS = 5
        const val TOP = 10
        const val MOST_DODGE = 0.75
        const val MOST_DAZED = 0.6
        const val MOST_KEPT = 0.6

        /** Parte de su vida que tiene que quitar un golpe para endurecerle, y para gastar en él la capa. */
        const val HARD = 0.08
        const val CAPE_FROM = 0.08
    }
}
