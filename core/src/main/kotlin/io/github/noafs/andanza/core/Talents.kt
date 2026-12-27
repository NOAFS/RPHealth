package io.github.noafs.andanza.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** Lo aprendido en una zona del mapa. Nunca se pierde al irse a otra. */
@kotlinx.serialization.Serializable
data class RegionProgress(val points: Double = 0.0, val learned: List<String> = emptyList())

/** Los talentos que van al combate, ya sumados. */
class Loadout(val talents: List<Talent>, val effects: Map<Stat, Double>, val specials: Map<SpecialType, Double>)

/**
 * El mapa de talentos: ocho zonas abiertas a cualquier héroe. Cada nivel de una zona enseña un talento.
 * Aprender no tiene límite; llevar talentos al combate, sí.
 */
class Talents(private val content: Content) {
    private val rules = content.rules
    private val byId: Map<String, Pair<Region, Talent>> = content.regions.flatMap { r -> r.talents.map { it.id to (r to it) } }.toMap()

    fun region(id: String): Region = content.regions.firstOrNull { it.id == id } ?: content.regions.first()
    fun talent(id: String): Talent? = byId[id]?.second
    fun regionOf(talentId: String): Region? = byId[talentId]?.first

    /** 0 si nunca se ha entrenado allí. */
    fun level(s: GameState, regionId: String): Int = s.regions[regionId]?.let { level(it.points) } ?: 0
    fun level(points: Double): Int = 1 + ((points / rules.regionCurveBase).pow(1 / rules.regionCurvePower) + 1e-9).toInt()
    fun pointsForLevel(level: Int): Double = rules.regionCurveBase * (level - 1).toDouble().pow(rules.regionCurvePower)

    fun learned(s: GameState): List<Talent> = s.regions.values.flatMap { it.learned }.mapNotNull(::talent)
    fun isComplete(s: GameState, r: Region) = (s.regions[r.id]?.learned?.size ?: 0) >= r.talents.size

    /** Completada la zona, seguir subiendo mejora sus talentos, cada vez un poco menos. */
    fun mastery(s: GameState, regionId: String): Double = 1 + rules.mastery * sqrt(max(0, level(s, regionId) - rules.masteryFrom).toDouble())

    fun slots(heroLevel: Int): Int = min(rules.maxTalentSlots, rules.talentSlots + heroLevel / rules.heroLevelsPerSlot)

    // ---------- Aprender ----------

    /** Puntos que dan estas medidas entrenando en [r]. */
    fun points(r: Region, metrics: Map<Metric, Double>): Double = (content.regionGains + r.gains).sumOf { min(metrics[it.metric] ?: 0.0, it.dailyCap) / it.per * it.points }

    /** El siguiente talento de la zona: hacia la meta si está aquí y, si no, el primero al que se llegue. */
    fun next(s: GameState, r: Region): Talent? {
        val known = s.regions[r.id]?.learned.orEmpty().toSet()
        val path = s.goal?.takeIf { regionOf(it) == r }?.let { pathTo(it, known) }.orEmpty()
        return path.firstOrNull() ?: r.talents.firstOrNull { it.id !in known && isReachable(it, known) }
    }

    fun isReachable(t: Talent, known: Set<String>) = t.requires.isEmpty() || t.requires.any { it in known }

    /** El camino más corto hasta [id], en orden, sin contar lo que ya se sabe. */
    fun pathTo(id: String, known: Set<String>, seen: Set<String> = emptySet()): List<Talent> {
        val t = talent(id)
        if (t == null || id in known || id in seen) return emptyList()
        if (isReachable(t, known)) return listOf(t)
        return t.requires.filter { it !in seen }.map { pathTo(it, known, seen + id) }.filter { it.isNotEmpty() }.minByOrNull { it.size }.orEmpty() + t
    }

    /** Añade puntos a la zona en la que se entrena. Devuelve también lo aprendido, para contarlo. */
    fun train(state: GameState, points: Double): Pair<GameState, List<Pair<Region, Talent>>> {
        var s = state
        val news = mutableListOf<Pair<Region, Talent>>()
        val r = region(s.region)
        val before = s.regions[r.id] ?: RegionProgress()
        s = s.copy(regions = s.regions + (r.id to before.copy(points = before.points + points)))
        while (true) {
            val now = s.regions.getValue(r.id)
            if (now.learned.size >= level(now.points)) break
            val t = next(s, r) ?: break
            s = s.copy(regions = s.regions + (r.id to now.copy(learned = now.learned + t.id)), goal = s.goal?.takeIf { it != t.id })
            news += r to t
        }
        // Zona completa: si nadie dice adónde ir, sigue por la siguiente que esté sin terminar.
        if (news.isNotEmpty() && isComplete(s, r)) {
            val from = content.regions.indexOf(r)
            val next = content.regions.indices.map { content.regions[(from + it) % content.regions.size] }.firstOrNull { !isComplete(s, it) }
            if (next != null) {
                val (moved, first) = goTo(s, next.id)
                s = moved
                news += first
            }
        }
        return s to news
    }

    /** Entrar en una zona nueva enseña su primer talento. Lo de las demás se queda como está. */
    fun goTo(s: GameState, regionId: String): Pair<GameState, List<Pair<Region, Talent>>> {
        val r = region(regionId)
        val moved = s.copy(region = r.id, goal = s.goal?.takeIf { regionOf(it) == r })
        if (r.id in s.regions) return moved to emptyList()
        val first = r.talents.first()
        return moved.copy(regions = s.regions + (r.id to RegionProgress(0.0, listOf(first.id)))) to listOf(r to first)
    }

    // ---------- Llevar ----------

    private class Cached(val s: GameState, val slots: Int, val loadout: Loadout)

    @Volatile private var cached: Cached? = null

    fun loadout(s: GameState, heroLevel: Int): Loadout {
        val slots = slots(heroLevel)
        cached?.let { c ->
            if (c.slots == slots && c.s.regions === s.regions && c.s.builds === s.builds && c.s.activeBuild == s.activeBuild && c.s.stance == s.stance) return c.loadout
        }
        return compute(s, slots).also { cached = Cached(s, slots, it) }
    }

    /** Primero lo elegido a mano. Los huecos que queden los llena el héroe con lo que mejor le va a su forma de luchar. */
    private fun compute(s: GameState, slots: Int): Loadout {
        val known = learned(s)
        val chosen = s.build()?.talents.orEmpty().mapNotNull { id -> known.firstOrNull { it.id == id } }.take(slots)
        val rest = (known - chosen.toSet()).sortedByDescending { score(s, it) }.filter { score(s, it) > 0 }
        val active = chosen + rest.take(slots - chosen.size)
        val effects = mutableMapOf<Stat, Double>()
        val specials = mutableMapOf<SpecialType, Double>()
        for (t in active) {
            val mastery = mastery(s, regionOf(t.id)!!.id)
            t.effects.forEach { (stat, v) -> effects.merge(stat, if (stat == Stat.DAILY_ENERGY || v * goodSign(stat) < 0) v else v * mastery, Double::plus) }
            t.special?.let { specials[it.type] = it.value }
        }
        return Loadout(active, effects, specials)
    }

    private fun score(s: GameState, t: Talent): Double {
        val mastery = mastery(s, regionOf(t.id)!!.id)
        val special = if (t.special == null) 0.0 else SPECIAL_WEIGHT
        return special + mastery * t.effects.entries.sumOf { (stat, v) -> v * weight(stat, s.stance) }
    }

    private fun weight(stat: Stat, stance: Stance): Double = when (stat) {
        Stat.ATTACK -> if (stance == Stance.AUDAZ) 1.3 else if (stance == Stance.PRUDENTE) 0.7 else 1.0
        Stat.HP -> if (stance == Stance.PRUDENTE) 1.2 else 0.9
        Stat.DEFENSE -> if (stance == Stance.PRUDENTE) 1.0 else if (stance == Stance.AUDAZ) 0.4 else 0.6
        Stat.HEAL -> 0.35
        Stat.CRIT -> if (stance == Stance.AUDAZ) 0.3 else 0.2
        Stat.DODGE -> 0.2
        Stat.LOOT, Stat.GOLD, Stat.FAMILIAR -> 0.12
        Stat.ENERGY_COST -> -0.5
        Stat.FORGE_COST, Stat.REST -> -0.2
        Stat.DAILY_ENERGY -> 0.008
        Stat.CURSE, Stat.PROVISIONS, Stat.PERCEPTION -> 0.0
    }

    /** En los costes, lo bueno es que bajen. */
    private fun goodSign(stat: Stat) = if (weight(stat, Stance.EQUILIBRADA) < 0) -1 else 1

    private companion object {
        const val SPECIAL_WEIGHT = 0.12
    }
}
