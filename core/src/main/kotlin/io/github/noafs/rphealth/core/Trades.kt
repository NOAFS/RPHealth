package io.github.noafs.rphealth.core

import kotlin.math.min
import kotlin.math.pow

/** Cómo está un edificio, de lo más cerca a lo más lejos de servir. */
enum class Site { OPEN, EMPTY, UNBUILT, HIDDEN }

/** Con [isSource], [building] es quien trae [material]; si no, quien lo gasta. */
data class Lack(val material: Material, val building: Building, val site: Site, val isSource: Boolean)

/** La gente del poblado y sus profesiones. Aquí están las cuentas; el trabajo lo hace [Engine]. */
class Trades(private val content: Content, private val stats: Stats) {
    private val rules = content.rules

    /** El peso de ropa que lleva: el que pide la persona o el de su personaje. */
    fun wears(s: GameState): Weight = s.wears ?: content.hero(s.heroId).wears

    /** El que quiere en [slot]: el de la pieza elegida para siempre o, si no, el de todo lo demás. */
    fun wears(s: GameState, slot: Slot): Weight = s.keeps[slot] ?: wears(s)

    /** Algunos edificios se descubren al avanzar por el camino. */
    fun canBuild(s: GameState, b: Building): Boolean = b.stage <= s.bestStage || built(s, b) > 0

    /** Si ya se ha descubierto el edificio [id]. Sin edificio, no hay nada que descubrir. */
    private fun isFound(s: GameState, id: String?) = id == null || canBuild(s, content.buildings.first { it.id == id })

    /** De un edificio secreto no se dice ni que falta. */
    fun isSecret(s: GameState, b: Building): Boolean = b.secret && !canBuild(s, b)

    /** Lo que se puede encargar sin nombrar nada secreto. */
    fun orders(s: GameState, b: Building): List<Order> = b.orders.filter { isFound(s, it.needs) }

    fun materials(s: GameState): List<Material> = content.materials.filter { isFound(s, it.needs) }

    /** Un [text] con lo que añade [later] de los edificios ya descubiertos. */
    fun told(s: GameState, text: String, later: Map<String, String>): String = (listOf(text) + later.filterKeys { isFound(s, it) }.values).joinToString(" ")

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
    fun order(s: GameState, b: Building): Order? = s.orders[b.id]?.let { id -> orders(s, b).firstOrNull { it.id == id } }

    // ---------- Para qué sirve ahora ----------

    fun site(s: GameState, b: Building): Site = when {
        built(s, b) == 0 -> if (canBuild(s, b)) Site.UNBUILT else Site.HIDDEN
        b.trade != null && b !in workers(s) -> Site.EMPTY
        else -> Site.OPEN
    }

    private fun recipes(b: Building, o: Order) = b.trade?.recipes.orEmpty().filter { o.makes == null || it.makes == o.makes }

    /** Lo que falta para que el encargo [o] de [b] sirva de algo: quien use lo que recoge, o quien traiga lo que gasta. */
    fun lacks(s: GameState, b: Building, o: Order): List<Lack> {
        fun nearest(material: String, isSource: Boolean, options: List<Building>): Lack? {
            val (building, site) = options.map { it to site(s, it) }.minByOrNull { it.second } ?: return null
            val known = materials(s).firstOrNull { it.id == material } ?: return null
            return if (site == Site.OPEN) null else Lack(known, building, site, isSource)
        }
        o.saves?.let { save -> return listOfNotNull(nearest(save.material, false, content.buildings.filter { it.id == save.building })) }
        val usual = b.trade?.gathers.orEmpty()
        val uses = o.gathers.filter { (m, each) -> each > (usual[m] ?: 0.0) }.ifEmpty { usual }.keys
            .mapNotNull { m -> nearest(m, false, content.buildings.filter { u -> u.trade?.recipes.orEmpty().any { m in it.cost } }) }
        val needs = recipes(b, o).flatMap { it.cost.entries }.groupBy({ it.key }, { it.value })
            .filter { (m, much) -> (s.store[m] ?: 0.0) < much.min() }.keys
            .mapNotNull { m -> nearest(m, true, content.buildings.filter { m in it.trade?.gathers.orEmpty() }) }
        return uses + needs
    }

    /** Las zonas de las armas que se le hacen: las que conoce y las que maneja con ventaja. */
    fun armory(s: GameState): List<Region> = content.regions.filter { it.id in s.regions || stats.affinity(s, it) == Affinity.HIGH }

    /** Lo que haría [o] y ahora no le sirve al héroe: ropa de otro peso, armas que no usa o flechas sin arco. */
    fun unfit(s: GameState, b: Building, o: Order): Product? {
        fun fits(r: Recipe) = when (r.makes) {
            Product.ARMOR -> listOf(Slot.ARMADURA, Slot.BOTAS).any { wears(s, it) == r.weight }
            Product.WEAPON -> armory(s).any { it.weaponLevel(1 + s.bestStage / 2, r.metal) != null }
            Product.ARROWS -> s.weapons.values.any { w -> listOfNotNull(w.region, w.second).any { id -> content.regions.any { it.id == id && it.arrows } } }
            else -> true
        }
        return recipes(b, o).takeIf { list -> !o.sells && list.none(::fits) }?.firstOrNull()?.makes
    }

    /** Si [b] puede gastar lo que pide [r] sin quitárselo a quien lo tiene guardado. */
    fun isFree(s: GameState, b: Building, r: Recipe, busy: Set<Building>): Boolean =
        content.buildings.mapNotNull { order(s, it)?.saves }.all { it.material !in r.cost || it.building == b.id || busy.none { w -> w.id == it.building } || isPlenty(s, it.material) }

    fun madeLevel(level: Int): Int = rules.madeLevelBase + rules.madeLevelPerLevel * (level - 1)
    fun madeRarity(level: Int): Int = min(content.rarities.lastIndex - 1, level / rules.levelsPerRarity)
    fun fletchingCap(level: Int): Int = min(rules.arrowsBest, (level + 1) / 2)
    fun enchantCap(level: Int): Int = min(rules.enchantMax, (level + 1) / 2)
}
