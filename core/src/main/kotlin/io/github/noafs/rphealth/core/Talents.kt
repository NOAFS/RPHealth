package io.github.noafs.rphealth.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** Lo aprendido en una zona del mapa. Nunca se pierde al irse a otra. */
@kotlinx.serialization.Serializable
data class RegionProgress(val points: Double = 0.0, val learned: List<String> = emptyList())

/**
 * Los talentos que van al combate, ya sumados. En [seen], los que se dibujan: delante, el último que se ha puesto.
 * Si alguno ocupa la otra mano, [twoHanded] es lo mismo sin él, para las armas a dos manos, y [offhand], lo que vale tenerlo.
 */
class Loadout(val talents: List<Talent>, val effects: Map<Stat, Double>, val specials: List<Special>, val seen: List<String>, val twoHanded: Loadout? = null, val offhand: Double = 0.0) {
    fun of(type: SpecialType): Double = specials.sumOf { if (it.type == type) it.value else 0.0 }
}

/**
 * El mapa de talentos: nueve zonas abiertas a cualquier héroe. Cada nivel de una zona enseña un talento.
 * Aprender no tiene límite; llevar talentos al combate, sí.
 */
class Talents(private val content: Content) {
    private val rules = content.rules
    private val byId: Map<String, Pair<Region, Talent>> = content.regions.flatMap { r -> r.talents.map { it.id to (r to it) } }.toMap()

    fun region(id: String): Region = content.regions.firstOrNull { it.id == id } ?: content.regions.first()
    fun talent(id: String): Talent? = byId[id]?.second
    fun regionOf(talentId: String): Region? = byId[talentId]?.first

    /** Lo que hay que ganar en una zona para el primer nivel. El héroe ya sabe el primer talento de la suya. */
    private val entry = rules.firstTalentWins * rules.practicePerWin

    /** 0 si aún no se ha ganado el primer talento de la zona. */
    fun level(s: GameState, regionId: String): Int = s.regions[regionId]?.let(::level) ?: 0
    fun level(p: RegionProgress): Int = if (p.learned.isEmpty() && p.points < entry) 0 else 1 + ((p.points / rules.regionCurveBase).pow(1 / rules.regionCurvePower) + 1e-9).toInt()
    fun pointsForLevel(level: Int): Double = rules.regionCurveBase * (level - 1).toDouble().pow(rules.regionCurvePower)

    /** Cuánto lleva del nivel siguiente, de 0 a 1. */
    fun toNextLevel(p: RegionProgress): Double {
        val level = level(p)
        if (level == 0) return p.points / entry
        val from = pointsForLevel(level)
        return (p.points - from) / (pointsForLevel(level + 1) - from)
    }

    fun learned(s: GameState): List<Talent> = s.regions.values.flatMap { it.learned }.mapNotNull(::talent)
    fun isComplete(s: GameState, r: Region) = (s.regions[r.id]?.learned?.size ?: 0) >= r.talents.size

    /** Completada la zona, seguir subiendo mejora sus talentos, cada vez un poco menos. */
    fun mastery(s: GameState, regionId: String): Double = 1 + rules.mastery * sqrt(max(0, level(s, regionId) - rules.masteryFrom).toDouble())

    fun slots(heroLevel: Int): Int = min(rules.maxTalentSlots, rules.talentSlots + heroLevel / rules.heroLevelsPerSlot)

    // ---------- Aprender ----------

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

    fun isHabitDone(r: Region, day: DayLedger?): Boolean = content.habit(r).let { (day?.metrics?.get(it) ?: 0.0) >= rules.habitDone.getValue(it) }

    /** Los puntos de una victoria del día [date]. Sin el hábito de la zona se gana una parte, y el resto queda apuntado por si se cumple. */
    fun win(s: GameState, points: Double, date: String): Pair<GameState, List<Pair<Region, Talent>>> {
        val r = region(s.region)
        val day = s.days[date] ?: DayLedger()
        if (isHabitDone(r, day)) return train(s.extra(date, r, Owed(1, points * (1 - rules.practiceIdle))), points)
        val now = points * rules.practiceIdle
        val owed = (day.owed[r.id] ?: Owed()).let { Owed(it.wins + 1, it.points + points - now) }
        return train(s.copy(days = s.days + (date to day.copy(owed = day.owed + (r.id to owed)))), now)
    }

    /** Apunta que a [r] se le ha dado [more] por cumplir su hábito el día [date]. */
    private fun GameState.extra(date: String, r: Region, more: Owed): GameState {
        val day = days[date] ?: DayLedger()
        val before = day.extra[r.id] ?: Owed()
        return copy(days = days + (date to day.copy(extra = day.extra + (r.id to Owed(before.wins + more.wins, before.points + more.points)))))
    }

    /** Ese día sí cumplió el hábito de [r]: da los puntos que faltaban. */
    fun pay(s: GameState, r: Region, date: String): Pair<GameState, List<Pair<Region, Talent>>> {
        val day = s.days.getValue(date)
        val owed = day.owed[r.id] ?: return s to emptyList()
        return train(s.copy(days = s.days + (date to day.copy(owed = day.owed - r.id))).extra(date, r, owed), owed.points, r.id)
    }

    /**
     * Ese día al final no cumplió el hábito de [r]: quita los puntos que le dio, que quedan pendientes por si vuelve a cumplirlo, y olvida
     * los últimos talentos que ya no le tocan. El primero no se olvida nunca.
     */
    fun takeBack(s: GameState, r: Region, date: String): Pair<GameState, List<Talent>> {
        val day = s.days.getValue(date)
        val given = day.extra[r.id] ?: return s to emptyList()
        val before = s.regions.getValue(r.id)
        val points = min(before.points, given.points)
        val left = before.copy(points = before.points - points)
        val learned = left.learned.take(max(1, level(left)))
        val lost = left.learned.drop(learned.size)
        val owed = day.owed[r.id] ?: Owed()
        return s.copy(
            regions = s.regions + (r.id to left.copy(learned = learned)),
            builds = if (lost.isEmpty()) s.builds else s.builds.map { b -> b.copy(talents = b.talents - lost.toSet()) },
            days = s.days + (date to day.copy(extra = day.extra - r.id, owed = day.owed + (r.id to Owed(owed.wins + given.wins, owed.points + points)))),
        ) to lost.mapNotNull(::talent)
    }

    /** Añade puntos a una zona, que suele ser en la que se entrena. Devuelve también lo aprendido, para contarlo. */
    fun train(state: GameState, points: Double, regionId: String = state.region): Pair<GameState, List<Pair<Region, Talent>>> {
        var s = state
        val news = mutableListOf<Pair<Region, Talent>>()
        val r = region(regionId)
        val before = s.regions[r.id] ?: RegionProgress()
        s = s.copy(regions = s.regions + (r.id to before.copy(points = before.points + points)))
        while (true) {
            val (more, t) = learnNext(s, r) ?: break
            s = more
            news += r to t
        }
        return (if (news.isNotEmpty() && isComplete(s, r) && r == region(s.region)) moveOn(s) else s) to news
    }

    /** Aprende el siguiente talento de [r], o null si aún no le toca ninguno. */
    private fun learnNext(s: GameState, r: Region): Pair<GameState, Talent>? {
        val now = s.regions.getValue(r.id)
        if (now.learned.size >= level(now)) return null
        val t = next(s, r) ?: return null
        return s.copy(regions = s.regions + (r.id to now.copy(learned = now.learned + t.id)), goal = s.goal?.takeIf { it != t.id }) to t
    }

    /** Zona completa: si nadie dice adónde ir, sigue por la siguiente que esté sin terminar, primero las de las stats de su clase. */
    private fun moveOn(s: GameState): GameState {
        val from = content.regions.indexOf(region(s.region))
        val own = region(content.hero(s.heroId).region).let { listOf(it.main, it.second) }
        val next = content.regions.indices.map { content.regions[(from + it) % content.regions.size] }.filter { !isComplete(s, it) }.minByOrNull { if (it.main in own) 0 else 1 }
        return if (next == null) s else goTo(s, next.id)
    }

    // ---------- Reiniciar ----------

    /** Lo que vale en [to] cada punto ganado en [from]: entero si comparten la stat principal, la mitad si es la segunda de [to], y si no, nada. */
    fun worth(from: Region, to: Region): Double = when (from.main) { to.main -> 1.0; to.second -> 0.5; else -> 0.0 }

    /**
     * Olvida los talentos de una zona para elegirlos otra vez. [moves] son los niveles que suben otras zonas con sus puntos, y [picks],
     * los talentos elegidos, de cualquiera de ellas y en orden: los que falten los completa el héroe. La zona se queda con los puntos
     * que no se muevan y siempre con los de su primer nivel. A otra solo se pueden llevar si ya se ganó allí el primer talento: si no,
     * bastarían las migas de una zona avanzada para tener los primeros de todas, que son los que más se notan. null si no puede ser.
     */
    fun reset(s: GameState, regionId: String, moves: Map<String, Int>, picks: List<String>): GameState? {
        val from = region(regionId)
        val before = s.regions[from.id]?.takeIf { it.learned.isNotEmpty() } ?: return null
        var left = before.points
        val regions = s.regions.toMutableMap()
        for ((id, levels) in moves) {
            if (levels <= 0) continue
            val to = region(id)
            val worth = worth(from, to)
            val now = s.regions[id]?.takeIf { it.learned.isNotEmpty() } ?: return null
            val level = level(now) + levels
            if (to == from || worth == 0.0 || level > to.talents.size) return null
            val need = pointsForLevel(level) - now.points
            left -= need / worth
            regions[id] = now.copy(points = now.points + need)
        }
        if (moves.any { it.value > 0 } && left < entry - 1e-9) return null
        regions[from.id] = RegionProgress(left, emptyList())
        // Quien ya sabía el primero sin puntos, porque empezó aquí, lo sigue teniendo.
        val levels = regions.mapValues { (_, p) -> level(p) } + (from.id to max(1, level(regions.getValue(from.id))))
        for (id in picks) {
            val r = regionOf(id) ?: return null
            val now = regions[r.id] ?: return null
            if (id in now.learned || now.learned.size >= levels.getValue(r.id) || !isReachable(talent(id)!!, now.learned.toSet())) return null
            regions[r.id] = now.copy(learned = now.learned + id)
        }
        var next = s.copy(regions = regions)
        if (regions.getValue(from.id).learned.isEmpty()) {
            val first = next(next, from) ?: return null
            next = next.copy(regions = regions + (from.id to regions.getValue(from.id).copy(learned = listOf(first.id))))
        }
        for (id in listOf(from.id) + moves.filterValues { it > 0 }.keys) while (true) next = learnNext(next, region(id))?.first ?: break
        val known = learned(next).map { it.id }.toSet()
        next = next.copy(goal = next.goal?.takeIf { it !in known }, builds = next.builds.map { b -> b.copy(talents = b.talents.filter { it in known }) })
        return if (isComplete(next, region(s.region)) && !isComplete(s, region(s.region))) moveOn(next) else next
    }

    /** La zona con la que empieza el héroe. Es la única cuyo primer talento ya sabe. */
    fun begin(s: GameState, regionId: String): GameState {
        val r = region(regionId)
        return s.copy(region = r.id, regions = s.regions + (r.id to RegionProgress(learned = listOf(r.talents.first().id))))
    }

    /** Va a entrenar a otra zona, que empieza de cero si es nueva. Lo de las demás se queda como está. */
    fun goTo(s: GameState, regionId: String): GameState {
        val r = region(regionId)
        return s.copy(region = r.id, regions = s.regions + (r.id to (s.regions[r.id] ?: RegionProgress())), goal = s.goal?.takeIf { regionOf(it) == r })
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
        val seen = (chosen.reversed() + active.drop(chosen.size)).filter { it.isSeen }.map { it.id }
        val (offhand, free) = active.partition { it.isOffhand }
        val alone = if (offhand.isEmpty()) null else sum(s, free, seen)
        return sum(s, active, seen, alone, offhand.sumOf { value(s, it) })
    }

    private fun sum(s: GameState, active: List<Talent>, seen: List<String>, twoHanded: Loadout? = null, offhand: Double = 0.0): Loadout {
        val effects = mutableMapOf<Stat, Double>()
        val specials = mutableListOf<Special>()
        for (t in active) {
            val mastery = mastery(s, regionOf(t.id)!!.id)
            t.effects.forEach { (stat, v) -> effects.merge(stat, if (v < 0) v else v * mastery, Double::plus) }
            // Lo que se cuenta de uno en uno no crece.
            specials += t.specials.map { if (it.value < 1) it.copy(value = it.value * mastery) else it }
        }
        return Loadout(active, effects, specials, seen, twoHanded, offhand)
    }

    private fun score(s: GameState, t: Talent): Double {
        // A igualdad, los de su clase: cada una pelea a su manera.
        val own = if (regionOf(t.id)!!.id == content.hero(s.heroId).region) OWN else 1.0
        return own * value(s, t)
    }

    private fun value(s: GameState, t: Talent): Double =
        mastery(s, regionOf(t.id)!!.id) * (t.worth + t.effects.entries.sumOf { (stat, v) -> v * weight(stat, s.stance) })

    private fun weight(stat: Stat, stance: Stance): Double = when (stat) {
        Stat.ATTACK -> if (stance == Stance.AUDAZ) 1.3 else if (stance == Stance.PRUDENTE) 0.7 else 1.0
        Stat.HP -> if (stance == Stance.PRUDENTE) 1.2 else 0.9
        Stat.DEFENSE -> if (stance == Stance.PRUDENTE) 1.0 else if (stance == Stance.AUDAZ) 0.4 else 0.6
        Stat.HEAL -> 0.35
        Stat.CRIT -> if (stance == Stance.AUDAZ) 0.3 else 0.2
        Stat.DODGE -> 0.2
        // Los talentos no los tocan.
        else -> 0.0
    }

    private companion object {
        const val OWN = 1.25
    }
}
