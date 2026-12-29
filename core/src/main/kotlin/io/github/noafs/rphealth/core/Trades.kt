package io.github.noafs.rphealth.core

import kotlin.math.min
import kotlin.math.pow

/** La gente del poblado y sus profesiones. Aquí están las cuentas; el trabajo lo hace [Engine]. */
class Trades(private val content: Content) {
    private val rules = content.rules

    /** El peso de ropa que lleva: el que pide la persona o el de su personaje. */
    fun wears(s: GameState): Weight = s.wears ?: content.hero(s.heroId).wears

    /** Algunos edificios se descubren al avanzar por el camino. */
    fun canBuild(s: GameState, b: Building): Boolean = b.stage <= s.bestStage || built(s, b) > 0

    private fun built(s: GameState, b: Building) = s.village.levels[b.id] ?: 0

    /** Quién trabaja en cada edificio construido: primero lo elegido, luego cada cual en lo suyo y al final quien quede, donde más sepa. */
    fun workers(s: GameState): Map<Building, Neighbor> {
        val open = content.buildings.filter { it.trade != null && built(s, it) > 0 }
        val free = content.neighbors.filter { it.id in s.neighbors }.toMutableList()
        val found = mutableMapOf<String, Neighbor>()
        fun take(b: Building, n: Neighbor?) { if (n != null && free.remove(n)) found[b.id] = n }
        for (b in open) take(b, free.firstOrNull { it.id == s.posts[b.id] })
        for (b in open) if (b.id !in found) take(b, free.firstOrNull { it.home == b.id })
        for (b in open) if (b.id !in found) take(b, free.maxByOrNull { s.neighbors.getValue(it.id)[b.id] ?: 0.0 })
        return open.filter { it.id in found }.associateWith { found.getValue(it.id) }
    }

    /** Los edificios construidos en los que podría trabajar alguien y no hay nadie. */
    fun vacant(s: GameState): List<Building> = workers(s).keys.let { busy -> content.buildings.filter { it.trade != null && built(s, it) > 0 && it !in busy } }

    fun level(s: GameState, n: Neighbor, b: Building): Int = level(s.neighbors[n.id]?.get(b.id) ?: 0.0)
    private fun level(practice: Double): Int = 1 + ((practice / rules.tradeCurveBase).pow(1 / rules.tradeCurvePower) + 1e-9).toInt()

    /** De 0 a 1, lo que lleva del nivel siguiente. */
    fun progress(s: GameState, n: Neighbor, b: Building): Double {
        fun from(level: Int) = rules.tradeCurveBase * (level - 1.0).pow(rules.tradeCurvePower)
        val practice = s.neighbors[n.id]?.get(b.id) ?: 0.0
        val level = level(practice)
        return (practice - from(level)) / (from(level + 1) - from(level))
    }

    /** Cuánto cunde su trabajo. */
    fun pace(s: GameState, n: Neighbor, b: Building): Double = (1 + rules.workPerLevel * (level(s, n, b) - 1)) * (1 + rules.workPerBuilding * (built(s, b) - 1))

    fun canPay(s: GameState, r: Recipe) = r.cost.all { (m, c) -> (s.store[m] ?: 0.0) + 1e-9 >= c }

    /** Con medio almacén lleno de lo que pide, puede gastarlo en algo para vender. */
    fun hasPlenty(s: GameState, r: Recipe) = r.cost.keys.all { isPlenty(s, it) }
    private fun isPlenty(s: GameState, material: String) = (s.store[material] ?: 0.0) >= rules.storeMax / 2

    /** El encargo elegido, o null si hace lo de siempre. */
    fun order(s: GameState, b: Building): Order? = s.orders[b.id]?.let { id -> b.orders.firstOrNull { it.id == id } }

    /** Si [b] puede gastar lo que pide [r] sin quitárselo a quien lo tiene guardado. */
    fun isFree(s: GameState, b: Building, r: Recipe, busy: Set<Building>): Boolean =
        content.buildings.mapNotNull { order(s, it)?.saves }.all { it.material !in r.cost || it.building == b.id || busy.none { w -> w.id == it.building } || isPlenty(s, it.material) }

    fun madeLevel(level: Int): Int = rules.madeLevelBase + rules.madeLevelPerLevel * (level - 1)
    fun madeRarity(level: Int): Int = min(content.rarities.lastIndex - 1, level / rules.levelsPerRarity)
    fun enchantCap(level: Int): Int = min(rules.enchantMax, (level + 1) / 2)
}
