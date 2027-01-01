package io.github.noafs.rphealth.core

import java.time.Instant
import java.text.Normalizer
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class Place(val zone: Zone, val lap: Int, val step: Int, val isBoss: Boolean)

/**
 * Motor del juego. Todas las funciones reciben una partida y devuelven otra; no guarda nada ni lee el reloj.
 *
 * Lo normal es llamar solo a [catchUp], que abona los datos y juega todo el tiempo pasado.
 */
class Engine(val content: Content = Content.default, private val zoneId: ZoneId = ZoneId.systemDefault()) {
    private val rules = content.rules
    private val tr = content.language
    val stats = Stats(content)
    val talents = Talents(content)
    val spells = Spells(content)
    val missions = Missions(content)
    val relics = Relics(content, stats)
    val trades = Trades(content, stats)
    val coach = Coach(this)
    val evolution = Evolution(stats)
    private val tickMillis = rules.minutesPerFight * 60_000L

    fun newGame(heroId: String, now: Long, seed: Long = now, name: String? = null, figure: Figure = Figure.HERO): GameState {
        val today = dateOf(now).toString()
        val hero = content.hero(heroId)
        val first = content.zones.first()
        return GameState(
            startDate = today, lastTick = now, lastDate = today, rng = seed, heroId = hero.id, heroName = name?.let(::cleanName) ?: talents.region(hero.region).title(figure), figure = figure,
            energy = rules.startEnergy,
            provisions = 1.0,
            edition = rules.talentEdition,
            days = mapOf(today to DayLedger(level = 1)),
        ).let { arm(talents.begin(it, hero.region)) }.let { it.log(now, EventKind.STORY, tr("${it.heroName} se pone en camino. ${first.intro}", "${it.heroName} sets out. ${first.intro}")) }
    }

    /** Quien no tiene ningún arma de su clase recibe la más básica, para tener siempre con qué comparar las demás. */
    private fun arm(s: GameState): GameState {
        val own = content.hero(s.heroId).region
        return if (s.weapons.values.any { it.region == own || it.second == own }) s else s.copy(weapons = s.weapons + (own to Item(Slot.ARMA, 0, 1, own)))
    }

    fun dateOf(time: Long): LocalDate = Instant.ofEpochMilli(time).atZone(zoneId).toLocalDate()

    // ---------- Consultas ----------

    fun heroLevel(s: GameState): Int = stats.level(s)

    fun place(stage: Int): Place {
        val zones = content.zones
        val index = stage / rules.stagesPerZone
        val step = stage % rules.stagesPerZone
        return Place(zones[index % zones.size], index / zones.size, step, step == rules.stagesPerZone - 1)
    }

    fun zoneName(stage: Int): String = place(stage).let { if (it.lap == 0) it.zone.name else "${it.zone.name} ${it.lap + 1}" }

    fun monsterAt(stage: Int): Monster = place(stage).let {
        if (it.isBoss) it.zone.boss else it.zone.monsters[it.step % it.zone.monsters.size]
    }

    fun activeFamiliar(s: GameState): Familiar? {
        val chosen = s.familiarChoice?.takeIf { it in s.familiars } ?: s.familiars.maxByOrNull { it.value }?.key
        return content.familiars.firstOrNull { it.id == chosen }
    }

    fun activeAlly(s: GameState): Ally? {
        val chosen = s.allyChoice?.takeIf { it in s.allies } ?: s.allies.maxByOrNull { it.value }?.key
        return content.allies.firstOrNull { it.id == chosen }
    }

    fun allyLevel(wins: Double): Int = 1 + ((wins / rules.allyCurveBase).pow(1 / rules.allyCurvePower) + 1e-9).toInt()

    /** Probabilidad de ver una trampa a tiempo o de dar con un secreto. */
    fun perception(s: GameState): Double = min(0.95, (0.25 + 0.008 * stats.of(s, Attribute.AGILIDAD)) * multiplier(s, Stat.PERCEPTION))

    /** Provisiones que da el huerto cada día, y las que caben en la bolsa. */
    fun provisionsPerDay(s: GameState): Double = content.buildings.filter { it.stat == Stat.PROVISIONS }.sumOf { it.perLevel * (s.village.levels[it.id] ?: 0) }
    fun provisionsMax(s: GameState): Int = rules.provisionBag + rules.provisionBagPerLevel * content.buildings.filter { it.stat == Stat.PROVISIONS }.sumOf { s.village.levels[it.id] ?: 0 }

    fun familiarLevel(points: Double): Int = 1 + (points / 100).pow(0.6).toInt()

    fun buildingCost(level: Int): Double = rules.buildingCost * (level + 1)

    fun nextBuilding(s: GameState): Building? {
        fun level(b: Building) = s.village.levels[b.id] ?: 0
        val open = content.buildings.filter { level(it) < rules.buildingMaxLevel && trades.canBuild(s, it) }
        return open.firstOrNull { it.id == s.village.nextChoice }
            // Con algo maldito encima, el altar es lo primero.
            ?: open.firstOrNull { it.stat == Stat.CURSE && level(it) == 0 && relics.curses(s).isNotEmpty() }
            ?: open.minByOrNull { level(it) }
    }

    /** 0 si nunca se ha practicado. */
    fun craftLevel(s: GameState, id: String): Int = ((s.crafts[id] ?: 0.0) / rules.craftCurveBase).pow(1 / rules.craftCurvePower).let { (it + 1e-9).toInt() }
    fun craftPoints(level: Int): Double = rules.craftCurveBase * level.toDouble().pow(rules.craftCurvePower)

    /** Lo decidido para una etiqueta o, si nadie ha dicho nada, el oficio que sugiere su nombre. */
    fun tagRule(s: GameState, tag: TaskTag): TagRule = s.tagRules[tag.id] ?: TagRule(
        plain(tag.name).split(NOT_LETTERS).firstNotNullOfOrNull { word -> content.crafts.firstOrNull { c -> c.hints.any { word.startsWith(it) } } }?.id,
    )

    /** En minúsculas y sin tildes, para que «Música» y «musica» sean lo mismo. */
    private fun plain(text: String) = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(MARKS, "")

    fun loadout(s: GameState): Loadout = talents.loadout(s, heroLevel(s))

    /** Los talentos que sirven con [weapon]: a dos manos, los de la otra mano no hacen lo suyo. */
    private fun loadout(s: GameState, weapon: Item?): Loadout = loadout(s).let { if (isTwoHanded(weapon)) it.twoHanded ?: it else it }

    fun isTwoHanded(weapon: Item?): Boolean = weapon != null && kind(weapon).twoHands

    /** Multiplicador total de un valor: talentos, familiar, poblado y postura. */
    fun multiplier(s: GameState, stat: Stat, loadout: Loadout = loadout(s)): Double {
        val effects = loadout.effects
        var m = bonus(effects[stat] ?: 0.0)
        activeFamiliar(s)?.takeIf { it.stat == stat }?.let {
            m *= bonus(it.perLevel * familiarLevel(s.familiars.getValue(it.id)))
        }
        content.buildings.filter { it.stat == stat }.forEach { b ->
            m *= bonus(b.perLevel * (s.village.levels[b.id] ?: 0))
        }
        activeAlly(s)?.takeIf { it.stat == stat }?.let { m *= bonus(it.perLevel * allyLevel(s.allies.getValue(it.id))) }
        for (c in content.crafts) if (c.stat == stat) m *= bonus(c.perLevel * craftLevel(s, c.id))
        m *= when (s.stance) {
            Stance.PRUDENTE -> if (stat == Stat.DEFENSE) 1.2 else if (stat == Stat.ATTACK) 0.88 else 1.0
            Stance.AUDAZ -> if (stat == Stat.ATTACK) 1.15 else if (stat == Stat.DEFENSE) 0.8 else 1.0
            Stance.EQUILIBRADA -> 1.0
        }
        if (stat == Stat.HEAL || stat == Stat.GOLD || stat == Stat.ENERGY_COST) for (curse in relics.curses(s)) m *= when {
            curse == Curse.WITHER && stat == Stat.HEAL -> 0.5
            curse == Curse.GREED && stat == Stat.GOLD -> 0.5
            curse == Curse.HEAVY && stat == Stat.ENERGY_COST -> 1.5
            else -> 1.0
        }
        return m
    }

    private fun bonus(amount: Double) = max(0.2, 1 + amount)

    /** Lo que vale un objeto con lo forjado y lo encantado en su hueco. */
    private fun gearPower(s: GameState, item: Item?): Double =
        if (item == null) 0.0 else baseGearPower(item) * (1 + rules.temperBonus * (s.temper[item.slot] ?: 0)) * (1 + rules.enchantBonus * (s.enchants[item.slot] ?: 0))

    private fun baseGearPower(item: Item) = (2.0 + item.level) * content.rarities[item.rarity].multiplier * relics.factor(item)

    fun gearName(item: Item): String {
        val names = item.region?.let { talents.region(it).weapons } ?: content.gearNames[item.slot] ?: content.armorNames[item.weight ?: Weight.MEDIUM]?.get(item.slot) ?: talents.region("").weapons
        return names[min(item.level / Region.LEVELS_PER_WEAPON, names.lastIndex)]
    }

    fun kind(item: Item): WeaponKind = talents.region(item.region ?: "").kinds.let { it[min(item.level / Region.LEVELS_PER_WEAPON, it.lastIndex)] }

    /** Las zonas de un arma: una, o dos si es híbrida. */
    fun origins(item: Item): List<Region> = listOfNotNull(item.region, item.second).map(talents::region)

    /** Lo bien que maneja [item]. De una híbrida cuenta lo que mejor se le dé. */
    fun affinity(s: GameState, item: Item): Affinity = origins(item).maxOf { stats.affinity(s, it) }

    fun affinityFactor(a: Affinity): Double = when (a) {
        Affinity.LOW -> rules.affinityLoss
        Affinity.NORMAL -> 1.0
        Affinity.HIGH -> rules.affinityGain
    }

    /** Lo que le falta para el rango siguiente con [item], por donde le quede más cerca. */
    fun missing(s: GameState, item: Item): Map<Attribute, Int> {
        val next = Affinity.entries.getOrNull(affinity(s, item).ordinal + 1) ?: return emptyMap()
        return origins(item).map { stats.missing(s, it, next) }.minBy { it.values.min() }
    }

    fun weaponPower(s: GameState, item: Item?): Double = gearPower(s, item) * if (item?.second != null) rules.hybridBonus else 1.0

    fun weaponStyles(item: Item?, s: GameState): Set<Style> =
        if (item == null) setOf(talents.region(s.region).style) else listOfNotNull(item.region, item.second).map { talents.region(it).style }.toSet()

    /** Ventaja de estilo contra [enemy]. Un arma híbrida se queda con lo mejor de sus dos estilos. */
    fun edge(s: GameState, item: Item?, enemy: Style): Double {
        if (loadout(s).of(SpecialType.SHAPESHIFT) > 0) return 1 + rules.styleAdvantage
        return weaponStyles(item, s).maxOf { mine ->
            when {
                mine.beats(enemy) -> 1 + rules.styleAdvantage
                enemy.beats(mine) -> 1 - rules.styleAdvantage
                else -> 1.0
            }
        }
    }

    /** El arma que lleva: la que ha elegido la persona o, si no, la que más conviene contra [enemy], o en general si es null. */
    fun weaponFor(s: GameState, enemy: Style?): Item? = s.wields?.let(s.weapons::get) ?: s.weapons.values.maxByOrNull { worth(s, it) * if (enemy == null) 1.0 else edge(s, it, enemy) }

    /** Lo que vale llevar [weapon]. Las de una mano, además del golpe, aprovechan lo que lleve en la otra. */
    private fun worth(s: GameState, weapon: Item): Double = attack(s, weapon) * arrows(s, weapon) * if (isTwoHanded(weapon)) 1.0 else 1 + loadout(s).offhand

    /** Lo que pega con [weapon], contando lo bien que lo maneja. */
    fun attack(s: GameState, weapon: Item?): Double =
        (14 + powerOf(s, weapon) + weaponPower(s, weapon) + 0.4 * gearPower(s, s.gear[Slot.AMULETO])) *
            (weapon?.let { affinityFactor(affinity(s, it)) } ?: 1.0) * twoHandGain(s, weapon)

    /** Con la otra mano ocupada, un arma a dos manos pega más, lleve uno o varios de esos talentos. */
    fun twoHandGain(s: GameState, weapon: Item?): Double = if (isTwoHanded(weapon) && loadout(s).twoHanded != null) rules.twoHandGain else 1.0

    /** Con un arma maldita pegada no puede elegir otra. */
    fun canWield(s: GameState): Boolean = s.weapons.values.none { it.aura == Aura.CURSED }

    /** Lleva siempre el arma de la zona [regionId]. Con null, elige el héroe. */
    fun wield(s: GameState, regionId: String?): GameState = if (canWield(s) && (regionId == null || regionId in s.weapons)) s.copy(wields = regionId) else s

    /** Lo maldito no se lo puede quitar. */
    fun canKeep(s: GameState, slot: Slot): Boolean = s.gear[slot]?.aura != Aura.CURSED

    /** Lo que tiene para [slot], lo puesto y lo guardado. */
    fun wardrobe(s: GameState, slot: Slot): List<Item> = listOfNotNull(s.gear[slot]) + s.spare.filter { it.slot == slot }

    /** Lleva siempre en [slot] lo que tiene de ese [weight]. Con null, elige el héroe. */
    fun keep(s: GameState, slot: Slot, weight: Weight?): GameState =
        if (canKeep(s, slot) && (weight == null || wardrobe(s, slot).any { it.weight == weight })) dress(s.copy(keeps = s.keeps - slot + listOfNotNull(weight?.let { slot to it }))) else s

    /** Lo que ponen las stats. Un arma híbrida se queda con lo mejor de sus dos clases. */
    private fun powerOf(s: GameState, weapon: Item?): Double =
        (listOfNotNull(weapon?.region, weapon?.second).ifEmpty { listOf(s.region) }).maxOf { stats.power(s, talents.region(it)) }

    fun weaponWeight(s: GameState, item: Item?): Weight = talents.region(item?.region ?: s.region).weight

    private fun usesArrows(item: Item?) = item != null && listOfNotNull(item.region, item.second).any { talents.region(it).arrows }

    /** Lo que mejoran sus flechas en el poblado. Solo lo notan los arcos. */
    private fun arrows(s: GameState, item: Item?): Double = if (usesArrows(item)) 1 + rules.arrowBonus * s.fletching else 1.0

    /** Los golpes contados que le quedan hoy. Con alguien que haga flechas no se acaban. */
    fun rareLeft(s: GameState): Int = when {
        content.hero(s.heroId).rare.isEmpty() -> 0
        makesArrows(s) -> Int.MAX_VALUE
        else -> max(0, rules.rareArrows - (s.days[dateOf(s.lastTick).toString()]?.rare ?: 0))
    }

    fun makesArrows(s: GameState): Boolean = trades.workers(s).keys.any { b -> b.trade?.recipes.orEmpty().any { it.makes == Product.ARROWS } }

    /** Lo que hace pegar más cada libro terminado, con el talento que los usa. */
    private fun library(s: GameState): Double = loadout(s).of(SpecialType.LIBRARY) * min(rules.libraryMost, max(rules.libraryBase, s.library.books.size))

    /** Lo que suma o resta la ropa que lleva, según lo que pese cada pieza. */
    fun burden(s: GameState, what: (ArmorRule) -> Double): Double =
        s.gear.values.sumOf { item -> item.weight?.let { what(content.armor.getValue(it)) * if (item.slot == Slot.ARMADURA) 0.7 else 0.3 } ?: 0.0 }

    fun heroFighter(s: GameState, enemy: Style? = null): Fighter {
        val weapon = weaponFor(s, enemy)
        val loadout = loadout(s, weapon)
        fun stat(a: Attribute) = stats.of(s, a).toDouble()
        val level = heroLevel(s)
        fun gear(slot: Slot) = gearPower(s, s.gear[slot]) * (s.gear[slot]?.weight?.let { content.armor.getValue(it).protection } ?: 1.0)
        val arm = content.arms.getValue(weaponWeight(s, weapon))
        val hero = content.hero(s.heroId)
        val resource = content.resource(hero)
        val curses = relics.curses(s)
        val known = spells.active(s)
        return Fighter(
            name = s.heroName,
            maxHp = (110 + 8.0 * level + 5 * gear(Slot.ARMADURA)) * multiplier(s, Stat.HP, loadout) * life(s) * hero.fighting.life,
            attack = attack(s, weapon) * arrows(s, weapon) * multiplier(s, Stat.ATTACK, loadout) * hero.fighting.attack * (1 + loadout.of(SpecialType.SOULS) * s.souls),
            defense = (8 + 1.0 * level + 0.5 * stat(Attribute.FUERZA) + 0.8 * gear(Slot.ARMADURA) + 0.8 * gear(Slot.BOTAS)) *
                multiplier(s, Stat.DEFENSE, loadout),
            crit = min(0.5, (0.05 + 0.003 * stat(Attribute.AGILIDAD)) * multiplier(s, Stat.CRIT, loadout) + arm.crit),
            dodge = ((0.03 + 0.0015 * stat(Attribute.AGILIDAD)) * multiplier(s, Stat.DODGE, loadout) + burden(s) { it.dodge }).coerceIn(0.0, 0.4),
            specials = loadout.specials + Special(SpecialType.CAST_POWER, library(s)),
            retinue = loadout.of(SpecialType.MINION).let { if (it > 0) it + retinue(s) else 0.0 },
            edge = if (enemy == null) 1.0 else edge(s, weapon, enemy),
            ally = activeAlly(s)?.let { it.blow + rules.allyBlowPerLevel * (allyLevel(s.allies.getValue(it.id)) - 1) } ?: 0.0,
            spells = if (resource.casts) emptyList() else known,
            spellEvery = spellEvery(s),
            resource = resource,
            skills = listOf(hero.skill) + (if (resource.halfway) emptyList() else spells.techniques(s)) + if (resource.casts) known else emptyList(),
            halfway = if (resource.halfway) spells.techniques(s) else emptyList(),
            moves = hero.moves, forms = hero.forms, rare = hero.rare, rareLeft = rareLeft(s),
            carried = s.carried,
            bleed = if (Curse.BLEED in curses) 0.02 else 0.0,
            healing = wits(s) * if (Curse.WITHER in curses) 0.5 else 1.0,
            brittle = if (Curse.BRITTLE in curses) 1.2 else 1.0,
            clumsy = (if (Curse.CLUMSY in curses) 1.6 else 1.0) * if (resource.casts) 1 + burden(s) { it.spellCost } else 1.0,
            speed = arm.speed,
            pierce = arm.pierce,
            reach = hero.fighting.reach,
            fromBoss = hero.fighting.fromBoss,
        )
    }

    /** Lo que curan de más las curas por la inteligencia. */
    private fun wits(s: GameState) = 1 + 0.005 * stats.of(s, Attribute.INTELIGENCIA)

    /** Parte de su vida que tiene ese día. Hasta que se sepa lo dormido esta noche, vale lo de la anterior. */
    fun life(s: GameState): Double {
        val day = dateOf(s.lastTick)
        return stats.life(s, listOf(day, day.minusDays(1)).firstNotNullOfOrNull { d -> s.days[d.toString()]?.metrics?.get(Metric.SLEEP_MIN)?.takeIf { it > 0 } })
    }

    /** Los jefes que le siguen. */
    fun captains(s: GameState): List<Zone> = content.zones.filter { "${it.id}/$BOSS" in s.raised }

    /** Quien camina ahora detrás de él: el último capitán o, si aún no tiene, el último que se levantó. */
    fun follower(s: GameState): Monster? {
        if (loadout(s).of(SpecialType.MINION) == 0.0) return null
        val id = s.raised.lastOrNull { it.endsWith("/$BOSS") } ?: s.raised.lastOrNull() ?: return null
        val zone = content.zones.firstOrNull { it.id == id.substringBefore('/') } ?: return null
        return id.substringAfter('/').let { if (it == BOSS) zone.boss else it.toIntOrNull()?.let(zone.monsters::getOrNull) }
    }

    /** El golpe que suman los que ha levantado. */
    private fun retinue(s: GameState): Double = captains(s).size.let { rules.captainBlow * it + rules.raisedBlow * (s.raised.size - it) }

    /** Cada cuántas rondas lanza un hechizo quien no es mago. */
    fun spellEvery(s: GameState): Int = rules.spellEvery + burden(s) { it.spellWait }.roundToInt()

    fun monsterFighter(stage: Int): Fighter {
        val m = monsterAt(stage)
        val boss = place(stage).isBoss
        val scale = (1 + stage / 10.0).pow(rules.monsterGrowth)
        return Fighter(
            name = m.name,
            maxHp = rules.monsterHp * scale * m.hp * if (boss) rules.bossHp else 1.0,
            attack = rules.monsterAttack * scale * m.attack * if (boss) rules.bossAttack else 1.0,
            defense = rules.monsterDefense * (1 + stage / 10.0) * m.defense,
            isBoss = boss,
            isStrong = boss || m.attack >= STRONG,
            isArmored = m.defense >= ARMORED,
            style = m.style,
        )
    }

    /** Probabilidad aproximada de ganar el próximo combate, calculada con combates de prueba. */
    fun winChance(s: GameState, samples: Int = 60): Double {
        val rng = Rng(s.rng xor 0x5DEECE66DL)
        val hero = heroFighter(s, monsterAt(s.stage).style)
        val monster = monsterFighter(s.stage)
        val hp = hero.maxHp * if (s.status == HeroStatus.RESTING) 1.0 else s.hpFraction
        return (1..samples).count { Combat.fight(hero, hp, monster, rng).won } / samples.toDouble()
    }

    fun energyPerFight(s: GameState): Double = rules.energyPerFight * multiplier(s, Stat.ENERGY_COST) * (1 + burden(s) { it.energy })

    val energyCap: Double get() = (rules.baseDailyEnergy + stats.stepEnergyMax) * rules.energyDaysStored

    fun missionsFor(s: GameState, date: LocalDate): List<Mission> = missions.of(s, date)

    fun temperCap(s: GameState): Int = 3 + heroLevel(s)

    fun forgeCost(s: GameState, temper: Int): Pair<Long, Long> {
        val m = multiplier(s, Stat.FORGE_COST)
        return ((20 * (temper + 1.0).pow(1.5) * m).roundToLong()) to ((3 * (temper + 1.0).pow(1.35) * m).roundToLong())
    }

    // ---------- Datos que llegan de fuera ----------

    /** Apunta un rato de meditación hecho en el juego. Cuenta al leer los datos de salud, junto con lo que midan otras apps. */
    fun sit(s: GameState, start: Long, end: Long): GameState =
        s.copy(sittings = s.sittings.filter { it.end > end - rules.initialHistoryDays * 86_400_000L } + Sitting(start, end))

    /**
     * Abona datos de salud. Los totales de un día se pueden enviar tantas veces como haga falta: solo cuenta lo nuevo,
     * y si un dato baja (por ejemplo, porque se borró un registro) no se quita nada de lo ganado.
     */
    fun creditHealth(state: GameState, days: List<DayHealth>, now: Long): GameState {
        val today = dateOf(now)
        val from = LocalDate.parse(state.startDate).minusDays(rules.initialHistoryDays.toLong())
        var s = state
        for (day in days.sortedBy { it.date }) {
            val date = LocalDate.parse(day.date)
            if (date.isBefore(from) || date.isAfter(today)) continue
            s = creditDay(s, day, date, today, now)
        }
        return s
    }

    private fun creditDay(
        state: GameState, day: DayHealth, date: LocalDate, today: LocalDate, now: Long,
        tags: Map<Metric, Double>? = null,
    ): GameState {
        var s = state
        val old = s.days[day.date] ?: DayLedger()
        val fromTags = tags ?: old.fromTags
        // Con una etiqueta mayor que lo medido, de las partidas de antes no se sabe cuánto se midió: la próxima lectura lo dirá.
        val calm = maxOf(old.calm ?: (old.metrics[Metric.CALM_MIN] ?: 0.0).let { if (it > (old.fromTags[Metric.CALM_MIN] ?: 0.0)) it else 0.0 }, day.metrics[Metric.CALM_MIN] ?: 0.0)
        val metrics = Metric.entries.associateWith {
            val tagged = fromTags[it] ?: 0.0
            // La misma meditación puede llegar como sesión y como tarea: cuenta lo que más tenga, sin sumarlas.
            if (it == Metric.CALM_MIN) max(calm, tagged) else max((old.metrics[it] ?: 0.0) - (old.fromTags[it] ?: 0.0), day.metrics[it] ?: 0.0) + tagged
        }.filterValues { it > 1e-9 }
        // Lo medido nunca baja; las etiquetas sí, y entonces se devuelve justo lo que dieron.
        val (had, earned) = stats.earned(old.metrics) to stats.earned(metrics)
        val credited = earned.mapValues { (a, v) ->
            val before = old.attributePoints[a] ?: 0.0
            if (v < had.getValue(a)) max(0.0, before + v - had.getValue(a)) else max(before, v)
        }
        val before = s
        s = s.copy(attributePoints = Attribute.entries.associateWith { max(0.0, (s.attributePoints[it] ?: 0.0) + credited.getValue(it) - (old.attributePoints[it] ?: 0.0)) })

        var ledger = old.copy(metrics = metrics, fromTags = fromTags, attributePoints = credited, calm = calm)
        for (c in content.crafts) if (c.per > 0) {
            val steps = c.metric!!.let { m -> min(metrics[m] ?: 0.0, content.conversions.filter { it.metric == m }.maxOf { it.dailyCap }) / c.per + 1e-9 }.toInt().toDouble()
            val was = ledger.crafts[c.id] ?: 0.0
            val now = if (tags == null) max(was, steps) else steps
            if (now != was) {
                ledger = ledger.copy(crafts = (ledger.crafts + (c.id to now)).filterValues { it > 0 })
                s = s.copy(crafts = (s.crafts + (c.id to max(0.0, (s.crafts[c.id] ?: 0.0) + now - was))).filterValues { it > 0 })
            }
        }

        fun gained(m: Metric, cap: Double) = min(metrics[m] ?: 0.0, cap) - min(old.metrics[m] ?: 0.0, cap)
        val pages = gained(Metric.READING_PAGES, rules.pagesPerDayCap)
        s = s.copy(library = s.library.copy(pages = s.library.pages + pages))
        // Con una biblioteca conectada o apuntando los libros a mano, los hechizos y técnicas salen de los libros de verdad.
        if (pages != 0.0 && s.library.since == null && !s.library.byHand) s = readLoose(s, pages, day.date)

        // La energía solo se recarga con días recientes; los antiguos cuentan para las stats y nada más.
        val recent = !date.isBefore(today.minusDays(rules.energyDaysBack.toLong()))
        if (recent && !date.isBefore(LocalDate.parse(s.startDate))) {
            val add = max(0.0, stats.stepEnergy(metrics) - old.energy)
            ledger = ledger.copy(energy = old.energy + add)
            s = s.copy(energy = min(max(s.energy, energyCap), s.energy + add))

            if (!s.tasksEnabled && ledger.tasks == null) {
                val growth = max(ledger.villageGrowth, rules.villageFromActivity * stats.activity(metrics))
                s = work(s.grow(growth - ledger.villageGrowth, now, date), growth - ledger.worked, now)
                ledger = ledger.copy(villageGrowth = growth, activityGrowth = growth, worked = max(ledger.worked, growth))
            }
        }
        s = s.copy(days = s.days + (day.date to ledger))
        if (tags == null) s = settle(s, date, today, now)
        if (!date.isBefore(LocalDate.parse(s.startDate))) {
            val habits = Metric.entries.associateWith { (s.totals.habits[it] ?: 0.0) + (metrics[it] ?: 0.0) - (old.metrics[it] ?: 0.0) }
            s = s.copy(totals = s.totals.copy(habits = habits.filterValues { it > 0 }))
        }

        for (a in Attribute.entries) {
            val from = stats.trained(before.attributePoints[a] ?: 0.0)
            val to = stats.trained(s.attributePoints[a] ?: 0.0)
            if (to > from) s = s.log(now, EventKind.HEALTH, whatYouDid(a, metrics, date, today) + tr(": sube tu ${a.label(tr).lowercase()}, +${to - from}.", ": your ${a.label(tr).lowercase()} goes up, +${to - from}."))
        }
        s = tellCrafts(before, s, now) { tr("Con lo que meditas, ${it.lowercase()}", "Your sessions raise ${it.lowercase()}") }
        return tellSpells(before, complete(s, date, today, now), now)
    }

    private fun tellCrafts(before: GameState, after: GameState, now: Long, why: (String) -> String): GameState = content.crafts.fold(after) { s, c ->
        val level = craftLevel(s, c.id)
        if (level <= craftLevel(before, c.id)) s else s.log(now, EventKind.CRAFT, why(c.name) + tr(" sube al nivel $level.", " to level $level."))
    }

    /** Si ese día ya cumple el hábito de una zona, da a sus victorias los puntos que les faltaban. */
    private fun complete(state: GameState, date: LocalDate, today: LocalDate, now: Long): GameState {
        var s = state
        val day = s.days.getValue(date.toString())
        for (id in day.owed.keys) {
            val r = talents.region(id)
            if (!talents.isHabitDone(r, day)) continue
            val (trained, news) = talents.pay(s, r, date.toString())
            s = tellTalents(trained.log(now, EventKind.TALENT, "${whatYouDid(r.main, day.metrics, date, today)}. ${inspired(s, r, date, today)}"), news, now)
        }
        return s
    }

    /** Por qué lo que ha hecho la persona ayuda al héroe. Cambia de un día a otro, sin gastar azar. */
    private fun inspired(s: GameState, r: Region, date: LocalDate, today: LocalDate): String {
        val name = s.heroName
        val title = r.title(s.figure)
        val art = tr("arte ${if (s.figure == Figure.HEROINE) "de la" else "del"} $title", "art of the $title")
        val fights = if (date == today) tr("los combates de hoy", "today's fights") else tr("los combates de ese día", "that day's fights")
        val isOdd = date.toEpochDay() % 2 != 0L
        return when (r.main) {
            Attribute.FUERZA ->
                if (isOdd) tr("Tu esfuerzo inspira a $name, que saca más provecho de $fights como $title.", "Your effort inspires $name, who gets more out of $fights as a $title.")
                else tr("$name siente tu fuerza y entiende mejor lo que $fights enseñan del $art.", "$name feels your strength and sees better what $fights teach about the $art.")
            Attribute.AGILIDAD ->
                if (isOdd) tr("$name siente tu impulso y repasa $fights: ahora entiende mejor el $art.", "$name feels your drive and looks back on $fights: the $art makes more sense now.")
                else tr("Tu carrera inspira a $name, que descubre en $fights algo nuevo del $art.", "Your run inspires $name, who finds in $fights something new about the $art.")
            Attribute.INTELIGENCIA ->
                if (isOdd) tr("$name encuentra la calma y ve con claridad lo que $fights enseñan del $art.", "$name finds calm and sees clearly what $fights teach about the $art.")
                else tr("Tu calma inspira a $name, que comprende mejor $fights como $title.", "Your calm inspires $name, who learns more from $fights about the $art.")
        }
    }

    private fun tellTalents(state: GameState, news: List<Pair<Region, Talent>>, time: Long): GameState = news.fold(state) { s, (r, t) ->
        val level = s.regions.getValue(r.id).learned.indexOf(t.id) + 1
        s.log(time, EventKind.LEARN, tr("${r.name}, nivel $level: ${s.heroName} aprende ${t.name}.", "${r.name}, level $level: ${s.heroName} learns ${t.name}."))
    }

    /** «Has meditado 10 minutos», con todo lo de ese día que sube [a]. */
    private fun whatYouDid(a: Attribute, metrics: Map<Metric, Double>, date: LocalDate, today: LocalDate): String {
        val done = content.conversions.filter { it.attribute == a }.map { it.metric }.distinct().mapNotNull { m ->
            val much = (metrics[m] ?: 0.0).let { if (it <= 0) null else max(1, it.roundToInt()) } ?: return@mapNotNull null
            when (m) {
                Metric.EXERCISE_MIN -> tr("entrenado ${minutes(much)}", "trained for ${minutes(much)}")
                Metric.RUN_MIN -> tr("corrido ${minutes(much)}", "run for ${minutes(much)}")
                Metric.CALM_MIN -> tr("meditado ${minutes(much)}", "meditated for ${minutes(much)}")
                else -> null
            }
        }.joinToString(tr(" y ", " and "))
        return if (date == today) tr("Has $done", "You have $done") else tr("El día ${date.dayOfMonth} habías $done", "On ${date.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${date.dayOfMonth} you had $done")
    }

    private fun minutes(n: Int) = tr(if (n == 1) "1 minuto" else "$n minutos", if (n == 1) "1 minute" else "$n minutes")

    /** Fija los retos de un día reciente y paga, una sola vez, los que ya están. */
    private fun settle(state: GameState, date: LocalDate, today: LocalDate, now: Long): GameState {
        if (date.isBefore(today.minusDays(rules.energyDaysBack.toLong())) || date.isBefore(LocalDate.parse(state.startDate))) return state
        val chosen = missionsFor(state, date)
        val day = state.days.getValue(date.toString())
        val fresh = chosen.filter { it.id !in day.missionsDone && missions.progress(state, it, date).isDone }
        // Lo que se devolvió al deshacer un reto es justo lo que da al cumplirlo otra vez.
        val prizes = fresh.associate { m -> m.id to (day.prizes[m.id] ?: prize(state, m)) }
        var s = state.copy(days = state.days + (date.toString() to day.copy(missions = chosen.map { it.id }, missionsDone = day.missionsDone + prizes.keys, prizes = day.prizes + prizes)))
        for (m in fresh) {
            val (gold, iron) = prizes.getValue(m.id)
            s = s.copy(gold = s.gold + gold, iron = s.iron + iron, totals = s.totals.copy(missions = s.totals.missions + 1))
                .log(now, EventKind.MISSION, tr("Has cumplido un reto: ${m.text}. +$gold de oro y +$iron de hierro.", "You completed a challenge: ${m.text}. +$gold gold and +$iron iron."))
        }
        return s
    }

    private fun prize(s: GameState, m: Mission): Prize = (1 + s.bestStage / 10).let { Prize(m.gold.toLong() * it, m.iron.toLong() * it) }

    /** Cada tantas páginas apuntadas con etiquetas valen por un libro sin título. Si se quitan páginas, se van los últimos. */
    private fun readLoose(state: GameState, pages: Double, on: String): GameState {
        var s = state.copy(library = state.library.copy(loose = state.library.loose + pages))
        while (s.library.loose >= rules.looseBookPages) {
            val book = spells.fromBook(s, BookRead("", "suelto-${s.library.books.size}", "", 0, 0.0), on)
            s = s.copy(library = s.library.copy(loose = s.library.loose - rules.looseBookPages, books = s.library.books + book))
        }
        while (s.library.loose < 0) {
            val last = s.library.books.lastOrNull { it.bookId.startsWith("suelto-") } ?: break
            s = without(s.copy(library = s.library.copy(loose = s.library.loose + rules.looseBookPages))) { it == last }
        }
        return s.copy(library = s.library.copy(loose = max(0.0, s.library.loose)))
    }

    /** Lo que crecería el poblado con las tareas de ese día. */
    fun taskGrowth(s: GameState, day: DayTasks): Double =
        if (stillNeeded(s, day).isNotEmpty()) 0.0
        else day.levels.filter { it.due > 0 }.sumOf { (s.levelRules[it.id]?.growth ?: 0) * min(it.done, it.due).toDouble() / it.due }

    /** Cuántas faltan de cada nivel imprescindible para que ese día cuente. Un descanso no exige nada. */
    fun stillNeeded(s: GameState, day: DayTasks): Map<TaskLevel, Int> =
        if (day.rest) emptyMap()
        else day.levels.associateWith { level -> s.levelRules[level.id]?.takeIf { it.required }?.let { it.needed(level.due) - min(level.done, level.due) } ?: 0 }.filterValues { it > 0 }

    /**
     * Abona tareas. Cada día sustituye a lo que se sabía de él, así que aquí sí puede bajar: si se desmarca algo, se devuelve
     * todo lo que dio. Lo que ya se gastó, como un edificio de otro día, queda a deber.
     */
    fun creditTasks(state: GameState, days: List<DayTasks>, now: Long): GameState = creditTasks(state, days, now, again = false)

    private fun creditTasks(state: GameState, days: List<DayTasks>, now: Long, again: Boolean): GameState {
        if (!state.tasksEnabled) return state
        val today = dateOf(now)
        val from = LocalDate.parse(maxOf(state.startDate, state.tasksSince ?: state.startDate))
        var s = state
        for (read in days.sortedBy { it.date }) {
            val date = LocalDate.parse(read.date)
            if (date.isBefore(from) || date.isAfter(today)) continue
            val old = s.days[read.date] ?: DayLedger()
            // Una etiqueta que falta ya no se comparte: no es un cero, así que se conserva lo que se sabía de ella.
            val shared = read.tags.map { it.id }.toSet()
            // Si se sigue compartiendo y ese día se ha desmarcado algo, sí lo es: era una tarea sin fecha.
            val isLess = old.tasks?.let { isLess(read, it) } == true
            val day = read.copy(tags = read.tags + old.tasks?.tags.orEmpty().filter { it.id !in shared }.map { if (isLess && it.id in read.blank) it.copy(due = 0, done = 0, minutes = null) else it.copy(kept = true) })
            // Un día que no ha cambiado se queda con el valor que se le dio entonces.
            if (old.tasks == day && !again) continue
            // Un nivel que el juego no conoce entra con un valor modesto hasta que la persona lo ajuste.
            val unknown = day.levels.filter { it.id !in s.levelRules }.associate { it.id to LevelRule(1, false) }
            // El oficio que sugiere el nombre queda fijado: cambiar de nombre una etiqueta no la cambia de oficio.
            val guessed = day.tags.filter { it.id !in s.tagRules }.associate { it.id to tagRule(s, it) }.filterValues { it.craft != null }
            s = s.copy(levelRules = s.levelRules + unknown, tagRules = s.tagRules + guessed)
            val before = s
            val isUndone = old.tasks?.let { isLess(day, it) } == true
            val growth = max(old.activityGrowth, taskGrowth(s, day))
            s = work(s.grow(growth - old.villageGrowth, now, date), growth - old.worked, now)
            if (isUndone) s = s.unbuild(day.date)
            s = s.copy(days = s.days + (day.date to old.copy(tasks = day, villageGrowth = growth, worked = max(old.worked, growth))))
            s = creditTags(s, day, date, today, now)
            if (isUndone) s = undo(before, s, date, now)
            s = settle(s, date, today, now)
        }
        return s
    }

    /** Si en [now] hay menos hecho que en [before] en algo que está en los dos. Lo que falta no es que se haya desmarcado. */
    private fun isLess(now: DayTasks, before: DayTasks): Boolean =
        now.levels.any { a -> before.levels.any { it.id == a.id && it.done > a.done } } ||
            now.tags.any { a -> before.tags.any { it.id == a.id && (it.done > a.done || (it.minutes ?: 0.0) > (a.minutes ?: 0.0) && a.minutes != null) } }

    /** Deshace lo que se levantó en [date] con el crecimiento que ya no está. */
    private fun GameState.unbuild(date: String): GameState {
        var s = this
        while (s.village.growth < -1e-9) {
            val id = s.village.raised(date).maxByOrNull { s.village.levels.getValue(it) } ?: return s
            s = s.copy(village = s.village.lower(id).let { it.copy(growth = it.growth + buildingCost(it.levels[id] ?: 0)) })
        }
        return s
    }

    /** Lo que queda por devolver de lo desmarcado: el premio de los retos y el hábito del día. Y lo cuenta todo junto. */
    private fun undo(before: GameState, after: GameState, date: LocalDate, now: Long): GameState {
        val key = date.toString()
        var s = after
        val told = mutableListOf<String>()
        fun lost(name: String, from: Int, to: Int) { if (to < from) told += "−${from - to} ${tr("de", "")} ${name.lowercase()}".replace("  ", " ") }
        for (a in Attribute.entries) lost(a.label(tr), stats.trained(before.attributePoints[a] ?: 0.0), stats.trained(s.attributePoints[a] ?: 0.0))
        for (c in content.crafts) lost(c.name, craftLevel(before, c.id), craftLevel(s, c.id))
        for (b in content.buildings) lost(b.name, before.village.levels[b.id] ?: 0, s.village.levels[b.id] ?: 0)
        (before.library.books.size - s.library.books.size).let { if (it > 0) told += tr(if (it == 1) "un libro" else "$it libros", if (it == 1) "one book" else "$it books") }
        for (id in s.days.getValue(key).missionsDone) {
            val m = content.missions.firstOrNull { it.id == id } ?: continue
            if (!missions.progress(before, m, date).isDone || missions.progress(s, m, date).isDone) continue
            val day = s.days.getValue(key)
            val paid = day.prizes[id] ?: prize(s, m)
            val back = Prize(min(paid.gold, s.gold), min(paid.iron, s.iron))
            s = s.copy(
                gold = s.gold - back.gold, iron = s.iron - back.iron, totals = s.totals.copy(missions = max(0, s.totals.missions - 1)),
                days = s.days + (key to day.copy(missionsDone = day.missionsDone - id, prizes = day.prizes + (id to back))),
            )
            told += tr("el reto «${m.text}» (−${back.gold} de oro y −${back.iron} de hierro)", "the challenge “${m.text}” (−${back.gold} gold and −${back.iron} iron)")
        }
        for (id in s.days.getValue(key).extra.keys) {
            val r = talents.region(id)
            if (!talents.isHabitDone(r, before.days[key]) || talents.isHabitDone(r, s.days[key])) continue
            val (next, forgotten) = talents.takeBack(s, r, key)
            s = next
            forgotten.forEach { told += tr("el talento ${it.name}", "the talent ${it.name}") }
        }
        return if (told.isEmpty()) s
        else s.log(now, EventKind.HEALTH, tr("Has desmarcado algo en Urdimbre y se devuelve lo que dio: ${told.joinToString(", ")}. Si lo marcas otra vez, vuelve.", "You unticked something in Urdimbre, so what it gave is returned: ${told.joinToString(", ")}. Tick it again and it comes back."))
    }

    /**
     * Abona lo leído desde la última vez, repartido entre los días que han pasado. La primera lectura solo toma nota de por
     * dónde va cada libro. [real] es la fecha con la que se comparan las de los libros.
     */
    fun creditReading(state: GameState, books: List<BookRead>, now: Long, real: LocalDate = dateOf(now)): GameState {
        val today = dateOf(now)
        fun total(b: BookRead) = if (b.finishedOn != null) max(b.read, b.pages.toDouble()) else b.read
        val open = books.filter { it.isReading }.map { OpenBook(it.title, it.read, it.pages) }
        val since = state.library.since ?: return state.copy(
            library = state.library.copy(since = real.toString(), lastDay = today.toString(), open = open, seen = state.library.seen + books.associate { it.id to total(it) }),
        )
        var fresh = 0.0
        val seen = state.library.seen.toMutableMap()
        for (b in books) {
            // Un libro empezado antes de conectar y que no se había visto solo cuenta desde ahora.
            val isOld = (b.startedOn ?: b.finishedOn ?: since) < since
            val before = seen[b.id] ?: if (isOld) total(b) else 0.0
            fresh += max(0.0, total(b) - before)
            seen[b.id] = max(before, total(b))
        }
        val from = LocalDate.parse(state.library.lastDay ?: today.toString()).coerceIn(today.minusDays(rules.maxOfflineDays.toLong()), today)
        val days = generateSequence(today) { it.minusDays(1) }.takeWhile { it.isAfter(from) }.toList().ifEmpty { listOf(today) }
        var s = state.copy(library = state.library.copy(open = open, seen = seen, lastDay = today.toString()))
        if (fresh > 0) for (day in days.reversed()) {
            val ledger = s.days[day.toString()] ?: DayLedger()
            val before = (ledger.metrics[Metric.READING_PAGES] ?: 0.0) - (ledger.fromTags[Metric.READING_PAGES] ?: 0.0)
            s = creditDay(s, DayHealth(day.toString(), mapOf(Metric.READING_PAGES to before + fresh / days.size)), day, today, now)
        }
        val before = s
        for (b in books) {
            val on = b.finishedOn ?: continue
            if (on < since || s.library.books.any { it.bookId == b.bookId || it.byHand && sameTitle(it.title, b.title) }) continue
            s = s.copy(library = s.library.copy(books = s.library.books + spells.fromBook(s, b, on)))
        }
        return tellSpells(before, s, now)
    }

    private fun tellSpells(before: GameState, after: GameState, now: Long): GameState {
        if (before.library == after.library) return after
        var s = after
        val known = spells.known(before).map { it.id }.toSet()
        for (spell in spells.known(s)) if (spell.id !in known) {
            val title = spells.source(s, spell)?.title.orEmpty()
            s = s.log(
                now, EventKind.SPELL,
                if (title.isEmpty()) tr("Con lo que has leído, ${s.heroName} aprende el hechizo ${spell.name}.", "With what you have read, ${s.heroName} learns the spell ${spell.name}.")
                else tr("Has leído «$title»: ${s.heroName} aprende el hechizo ${spell.name}.", "You have read “$title”: ${s.heroName} learns the spell ${spell.name}."),
            )
        }
        val old = spells.techniques(before)
        val learned = spells.techniques(s)
        for (t in learned.drop(old.size)) {
            val title = s.library.books.last { it.technique != null }.title
            s = s.log(
                now, EventKind.SPELL,
                if (title.isEmpty()) tr("Con lo que has leído, ${s.heroName} aprende la técnica ${t.name}.", "With what you have read, ${s.heroName} learns the technique ${t.name}.")
                else tr("Has leído «$title»: ${s.heroName} aprende la técnica ${t.name}.", "You have read “$title”: ${s.heroName} learns the technique ${t.name}."),
            )
        }
        if (learned.size == old.size && spells.techniqueBooks(s) > spells.techniqueBooks(before)) s = s.log(now, EventKind.SPELL, tr("Con lo que has leído, ${s.heroName} afina sus técnicas.", "With what you have read, ${s.heroName} sharpens their techniques."))
        if (spells.slots(s) > spells.slots(before)) s = s.log(now, EventKind.SPELL, tr("${s.heroName} ya puede llevar ${spells.slots(s)} hechizos a la vez.", "${s.heroName} can now carry ${spells.slots(s)} spells at once."))
        return s
    }

    /** Lo aprendido se queda. Al volver a conectar se toma nota otra vez de por dónde va cada libro. */
    fun disconnectReading(s: GameState) = s.copy(library = s.library.copy(since = null, lastDay = null, open = emptyList(), seen = emptyMap()))

    /** Si hay de dónde sacar libros, o ya hay alguno. */
    fun hasReading(s: GameState): Boolean = s.library.run { byHand || since != null || books.isNotEmpty() } || readsWithTags(s)

    /** Comparte desde su app de tareas una etiqueta que cuenta como lectura. */
    fun readsWithTags(s: GameState): Boolean = s.tasksEnabled && lastTasks(s)?.tags.orEmpty()
        .any { tag -> !tag.kept && content.crafts.any { it.id == tagRule(s, tag).craft && it.metric == Metric.READING_PAGES } }

    /** El primer día en que se puede apuntar otro libro a mano, o null si ya se puede. */
    fun nextByHand(s: GameState, now: Long): LocalDate? = s.library.books.filter { it.byHand }.maxOfOrNull { it.on }
        ?.let { LocalDate.parse(it).plusDays(rules.daysPerHandBook.toLong()) }?.takeIf { it.isAfter(dateOf(now)) }

    fun hasBook(s: GameState, title: String): Boolean = s.library.books.any { sameTitle(it.title, title) }

    /** Un libro terminado que apunta la persona. Enseña lo mismo que cualquier otro. */
    fun addBook(s: GameState, title: String, pages: Int, now: Long): GameState {
        val name = title.trim()
        if (!s.library.byHand || name.isEmpty() || hasBook(s, name) || nextByHand(s, now) != null) return s
        val book = spells.fromBook(s, BookRead("", "a-mano-$now", name, pages, 0.0), dateOf(now).toString()).copy(byHand = true)
        return tellSpells(s, s.copy(library = s.library.copy(books = s.library.books + book)), now)
    }

    /** Quita un libro apuntado a mano, y con él lo que enseñó. */
    fun removeBook(s: GameState, bookId: String): GameState {
        return without(s) { it.byHand && it.bookId == bookId }
    }

    private fun without(s: GameState, isGone: (BookSpell) -> Boolean): GameState {
        val left = s.copy(library = s.library.copy(books = s.library.books.filterNot(isGone)))
        val known = spells.known(left).map { it.id }.toSet()
        return left.copy(library = left.library.copy(chosen = left.library.chosen.filter { it in known }))
    }

    /** Sin fijarse en mayúsculas, tildes ni signos. */
    private fun sameTitle(a: String, b: String): Boolean {
        fun String.bare() = plain(this).filter(Char::isLetterOrDigit).ifEmpty { trim() }
        return a.bare() == b.bare()
    }

    /** Qué se saca de un libro ya terminado: su hechizo o una técnica del personaje de ahora. */
    fun studyBook(s: GameState, bookId: String, technique: Boolean): GameState =
        s.copy(library = s.library.copy(books = s.library.books.map { if (it.bookId == bookId) it.copy(technique = if (technique) content.hero(s.heroId).id else null) else it }))

    /** Fija un hechizo o lo suelta. No pasa del límite. */
    fun toggleSpell(s: GameState, id: String): GameState {
        val chosen = s.library.chosen
        val next = when {
            id in chosen -> chosen - id
            chosen.size < spells.slots(s) && spells.known(s).any { it.id == id } -> chosen + id
            else -> return s
        }
        return s.copy(library = s.library.copy(chosen = next))
    }

    /** Los oficios, las stats y los libros siguen a lo marcado, también hacia atrás. */
    private fun creditTags(state: GameState, day: DayTasks, date: LocalDate, today: LocalDate, now: Long): GameState {
        val old = state.days.getValue(day.date)
        val done = mutableMapOf<String, Double>()
        val metrics = mutableMapOf<Metric, Double>()
        for (tag in day.tags) {
            val rule = tagRule(state, tag)
            val craft = content.crafts.firstOrNull { it.id == rule.craft } ?: continue
            // Una misma tarea puede llevar dos etiquetas: si van al mismo oficio cuenta la mayor, sin sumarlas.
            if (tag.done > 0 && craft.per == 0.0) done.merge(craft.id, tag.done.toDouble(), ::max)
            craft.metric?.let { m ->
                // Los minutos medidos solo valen para lo que se mide en minutos.
                val amount = tag.minutes?.takeIf { m != Metric.READING_PAGES } ?: (tag.done * rule.amount.toDouble())
                if (amount > 0) metrics.merge(m, amount, ::max)
            }
        }
        // Lo que se cuenta por minutos lo lleva [creditDay], venga de donde venga.
        for (c in content.crafts) if (c.per > 0) old.crafts[c.id]?.let { done[c.id] = it }
        if (done == old.crafts && metrics == old.fromTags) return state
        val crafts = (state.crafts.keys + done.keys + old.crafts.keys).associateWith { max(0.0, (state.crafts[it] ?: 0.0) + (done[it] ?: 0.0) - (old.crafts[it] ?: 0.0)) }
        var s = state.copy(crafts = crafts.filterValues { it > 0 }, days = state.days + (day.date to old.copy(crafts = done)))
        s = tellCrafts(state, s, now) { tr("Con tus tareas, ${it.lowercase()}", "Your tasks raise ${it.lowercase()}") }
        return if (metrics == old.fromTags) s else creditDay(s, DayHealth(day.date, emptyMap()), date, today, now, metrics)
    }

    fun changeTagRule(s: GameState, id: String, rule: TagRule, now: Long): GameState {
        val next = s.copy(tagRules = s.tagRules + (id to rule))
        val last = lastTasks(next) ?: return next
        return creditTasks(next, listOf(last), now, again = true)
    }

    private fun GameState.grow(amount: Double, now: Long, date: LocalDate): GameState {
        var s = copy(village = village.copy(growth = village.growth + amount))
        while (true) {
            val b = nextBuilding(s) ?: return s
            val level = s.village.levels[b.id] ?: 0
            val cost = buildingCost(level)
            if (s.village.growth + 1e-9 < cost) return s
            s = s.copy(
                village = s.village.raise(b.id, date.toString()).copy(growth = s.village.growth - cost, nextChoice = null),
            ).log(now, EventKind.VILLAGE, if (level == 0) tr("El poblado estrena ${b.name.lowercase()}.", "The village opens its ${b.name.lowercase()}.") else tr("${b.name} sube al nivel ${level + 1}.", "${b.name} rises to level ${level + 1}."))
        }
    }

    /**
     * Todo el que tiene un puesto trabaja [amount]: recoge, hace lo que le haga falta al héroe con lo que haya en el almacén y
     * aprende. Lo que el héroe no necesita solo se hace si sobran materiales, y se vende.
     */
    private fun work(state: GameState, amount: Double, now: Long): GameState {
        if (amount <= 0) return state
        val rng = Rng(state.rng)
        var s = state
        val workers = trades.workers(state)
        for ((b, n) in workers) {
            val trade = b.trade ?: continue
            val order = trades.order(s, b)
            val level = trades.level(s, n, b)
            val done = amount * trades.pace(s, n, b)
            s = s.copy(store = s.store + (order?.gathers?.ifEmpty { null } ?: trade.gathers).mapValues { (m, each) -> min(rules.storeMax, (s.store[m] ?: 0.0) + each * done) })
            if (trade.recipes.isNotEmpty()) {
                var bench = (s.bench[b.id] ?: 0.0) + done
                while (true) {
                    val open = trade.recipes.filter { trades.canPay(s, it) && it.work <= bench && trades.isFree(s, b, it, workers.keys) }
                    val useful = if (order?.sells == true) emptyList() else open.mapNotNull { r -> plan(s, r, level, order?.slot)?.let { r to it } }
                    val wanted = useful.filter { it.first.makes == order?.makes }.ifEmpty { useful }
                    val spare = if (wanted.isEmpty()) open.filter { order?.sells == true || trades.hasPlenty(s, it) } else emptyList()
                    if (wanted.isEmpty() && spare.isEmpty()) break
                    val recipe: Recipe
                    if (wanted.isNotEmpty()) {
                        val (r, make) = wanted[rng.nextInt(wanted.size)]
                        recipe = r
                        s = make(s, n, now, rng)
                    } else {
                        recipe = spare[rng.nextInt(spare.size)]
                        val gold = ((5 + level) * recipe.work / 8 * multiplier(s, Stat.GOLD)).roundToLong()
                        s = s.copy(gold = s.gold + gold, totals = s.totals.copy(goldEarned = s.totals.goldEarned + gold))
                    }
                    bench -= recipe.work
                    s = s.copy(store = s.store + recipe.cost.mapValues { (m, c) -> (s.store[m] ?: 0.0) - c })
                }
                // Esperando materiales no se acumula más de una pieza.
                s = s.copy(bench = s.bench + (b.id to min(bench, trade.recipes.maxOf { it.work })))
            }
            val learned = amount * if (n.home == b.id) rules.vocation else 1.0
            val known = s.neighbors.getValue(n.id)
            s = s.copy(neighbors = s.neighbors + (n.id to known + (b.id to (known[b.id] ?: 0.0) + learned)))
            val next = trades.level(s, n, b)
            if (next > level) s = s.log(now, EventKind.WORK, tr("${shortName(s, n)} llega al nivel $next de ${trade.name.lowercase()}.", "${shortName(s, n)} reaches level $next as ${trade.name.lowercase()}."))
        }
        return s.copy(rng = rng.state)
    }

    /** Qué haría con [recipe] que le sirva al héroe, o null si ahora no le mejora nada. Si puede, para el hueco [first]. */
    private fun plan(s: GameState, recipe: Recipe, level: Int, first: Slot? = null): ((GameState, Neighbor, Long, Rng) -> GameState)? {
        fun piece(slot: Slot, region: String? = null) = Item(slot, trades.madeRarity(level), min(1 + s.bestStage / 2, trades.madeLevel(level)), region, weight = recipe.weight)
        /** Solo merece la pena si se nota. */
        fun best(options: List<Item>): ((GameState, Neighbor, Long, Rng) -> GameState)? {
            val better = options.filter { worn(s, it)?.aura != Aura.CURSED }.map { it to power(s, it) / (rival(s, it)?.let { r -> power(s, r) } ?: 1.0) }.filter { it.second >= 1.08 }
            val item = better.filter { it.first.slot == first }.ifEmpty { better }.maxByOrNull { it.second }?.first ?: return null
            return { g, n, now, rng ->
                val lucky = item.rarity < content.rarities.lastIndex && rng.nextDouble() < rules.luckyPiece
                val made = if (lucky) item.copy(rarity = item.rarity + 1) else item
                put(g, made).log(now, EventKind.WORK, tr("${shortName(g, n)} termina una pieza: ${describe(made)}.", "${shortName(g, n)} finishes a piece: ${describe(made)}."))
            }
        }
        return when (recipe.makes) {
            Product.ARMOR -> best(listOf(Slot.ARMADURA, Slot.BOTAS).filter { trades.wears(s, it) == recipe.weight }.map { piece(it) })
            Product.WEAPON -> best(trades.armory(s).mapNotNull { r -> piece(Slot.ARMA, r.id).let { p -> r.weaponLevel(p.level, recipe.metal)?.let { p.copy(level = it) } } })
            Product.AMULET -> best(listOf(piece(Slot.AMULETO)))
            Product.MEAL -> if (s.provisions + 1 > provisionsMax(s)) null else { g, _, _, _ -> g.copy(provisions = g.provisions + 1) }
            Product.POTION -> if (s.potions >= rules.potionsMax) null else { g, _, _, _ -> g.copy(potions = g.potions + 1) }
            Product.ARROWS -> if (s.fletching >= trades.fletchingCap(level) || s.weapons.values.none(::usesArrows)) null
                else { g, n, now, _ -> g.copy(fletching = g.fletching + 1).log(now, EventKind.WORK, tr("${shortName(g, n)} mejora las flechas: +${g.fletching + 1}.", "${shortName(g, n)} improves the arrows: +${g.fletching + 1}.")) }
            Product.ENCHANT -> {
                val worn = Slot.entries.filter { it in s.gear || it == Slot.ARMA && s.weapons.isNotEmpty() }
                val slot = worn.firstOrNull { it == first && (s.enchants[it] ?: 0) < trades.enchantCap(level) } ?: worn.minByOrNull { s.enchants[it] ?: 0 } ?: return null
                val now = s.enchants[slot] ?: 0
                if (now >= trades.enchantCap(level)) null
                else { g, n, time, _ -> g.copy(enchants = g.enchants + (slot to now + 1)).log(time, EventKind.WORK, tr("${shortName(g, n)} encanta ${slotName(slot)}: +${now + 1}.", "${shortName(g, n)} enchants the ${slot.label(tr).lowercase()}: +${now + 1}.")) }
            }
        }
    }

    private fun slotName(slot: Slot) = when (slot) { Slot.ARMA -> "las armas"; Slot.ARMADURA -> "la armadura"; Slot.BOTAS -> "las botas"; Slot.AMULETO -> "el amuleto" }

    /** Pone a alguien en un edificio, y deja el que tuviera. Con null, que se repartan solos. */
    fun post(s: GameState, building: String, neighbor: String?): GameState =
        s.copy(posts = s.posts.filterValues { it != neighbor } - building + listOfNotNull(neighbor?.let { building to it }))

    /** Qué hace primero un edificio. Con null, lo de siempre. */
    fun order(s: GameState, building: String, order: String?): GameState = s.copy(orders = s.orders - building + listOfNotNull(order?.let { building to it }))

    /** El peso que prefiere la persona. Se cambia en el momento si tiene algo guardado. */
    fun wear(s: GameState, weight: Weight?): GameState = dress(s.copy(wears = weight))

    // ---------- Paso del tiempo ----------

    /**
     * Pone la partida al día. Recorre los días pasados uno a uno, cada uno con sus propios datos,
     * para que dé igual abrir la app cada hora o una vez a la semana.
     */
    fun catchUp(state: GameState, health: List<DayHealth>, tasks: List<DayTasks>, now: Long): GameState {
        var s = state
        val today = dateOf(now)
        var date = maxOf(dateOf(s.lastTick), today.minusDays(rules.maxOfflineDays.toLong()))
        while (date.isBefore(today)) {
            val end = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1
            val key = date.toString()
            s = creditHealth(s, health.filter { it.date <= key }, end)
            s = creditTasks(s, tasks.filter { it.date <= key }, end)
            s = advance(s, end)
            date = date.plusDays(1)
        }
        return advance(creditTasks(creditHealth(s, health, now), tasks, now), now)
    }

    /** Para no empezar mirando un camino vacío: el próximo combate toca ya. */
    fun hurry(s: GameState, now: Long): GameState = if (s.status == HeroStatus.RESTING) s else s.copy(lastTick = min(s.lastTick, now - tickMillis))

    /** Juega todos los combates que caben entre la última vez y [now]. */
    fun advance(state: GameState, now: Long): GameState {
        var s = state
        // Si el reloj del teléfono se atrasó, se espera; si el salto es grande, se empieza a contar desde ahora.
        if (now < s.lastTick) return if (s.lastTick - now > 86_400_000L) s.copy(lastTick = now) else s
        val oldest = now - rules.maxOfflineDays * 86_400_000L
        if (s.lastTick < oldest) s = s.copy(lastTick = oldest)

        // Un reparto que aún no dice con cuántos puntos se hizo vale para los que hay ahora, y los próximos lo siguen.
        if (s.given.isNotEmpty() && s.givenAt == 0) s = s.copy(givenAt = stats.toShare(s))
        s = arm(renew(openDays(s, dateOf(now), now), now))
        val rng = Rng(s.rng)
        while (s.lastTick + tickMillis <= now) {
            val time = s.lastTick + tickMillis
            s = tick(s.copy(lastTick = time), time, rng)
        }
        return s.copy(rng = rng.state)
    }

    /** Pone al día una partida de antes del último cambio de talentos: lo aprendido se conserva y cada zona se puede repartir otra vez sin gastar reinicios. */
    private fun renew(s: GameState, now: Long): GameState {
        if (s.edition == rules.talentEdition) return s
        return renewTalents(moveIn(s), now)
    }

    /** Un edificio que ha cambiado de identificador: lo que tenía pasa al que falta en su sitio, con su gente y lo que sabe hacer. */
    private fun moveIn(s: GameState): GameState {
        val levels = s.village.levels
        val old = (levels.keys + s.neighbors.values.flatMap { it.keys }).firstOrNull { id -> content.buildings.none { it.id == id } } ?: return s
        val missing = content.buildings.filter { it.trade != null && it.stage > 0 && it.stage <= s.bestStage && it.id !in levels }
        // Si falta más de uno, el de quien ya trabajaba en él.
        val new = (missing.firstOrNull { b -> content.neighbors.any { it.home == b.id && s.neighbors[it.id]?.containsKey(old) == true } } ?: missing.firstOrNull())?.id ?: return s
        fun name(id: String) = if (id == old) new else id
        fun <V> Map<String, V>.moved() = mapKeys { name(it.key) }
        return s.copy(
            village = s.village.copy(levels = levels.moved(), levelsBefore = s.village.levelsBefore.moved(), nextChoice = s.village.nextChoice?.let(::name)),
            neighbors = s.neighbors.mapValues { it.value.moved() }, posts = s.posts.moved(), orders = s.orders.moved().mapValues { name(it.value) }, bench = s.bench.moved(),
        )
    }

    private fun renewTalents(s: GameState, now: Long): GameState {
        val known = s.regions.filterValues { it.learned.size > 1 }.keys
        val next = s.copy(edition = rules.talentEdition, renewed = known)
        return if (known.isEmpty()) next
        else next.log(now, EventKind.TALENT, tr("${s.heroName} ve con otros ojos todo lo aprendido: los talentos han cambiado. Puedes repartir de nuevo los de cada zona, una vez y sin gastar reinicios.", "${s.heroName} sees everything learned with new eyes: the talents have changed. You can share out each region's again, once and without spending resets."))
    }

    private fun openDays(state: GameState, today: LocalDate, now: Long): GameState {
        var s = state
        var date = maxOf(LocalDate.parse(s.lastDate), today.minusDays(rules.maxOfflineDays.toLong()))
        if (!date.isBefore(today)) return s
        while (date.isBefore(today)) {
            // El poblado trabaja al día siguiente si la persona hizo lo suyo. Con medio día basta.
            val lived = min(1.0, (s.days[date.toString()]?.villageGrowth ?: 0.0) / (rules.villageFromActivity / 2))
            date = date.plusDays(1)
            val key = date.toString()
            s = s.copy(
                lastDate = key,
                days = s.days + (key to (s.days[key] ?: DayLedger()).copy(level = heroLevel(s))),
                energy = min(max(s.energy, energyCap), s.energy + rules.baseDailyEnergy),
                provisions = min(max(s.provisions, provisionsMax(s).toDouble()), s.provisions + lived * provisionsPerDay(s)),
            ).let { work(it, lived * rules.dailyWork, now) }
        }
        val keep = today.minusDays(KEEP_DAYS).toString()
        return evolution.keep(s, keep).let { it.copy(days = it.days.filterKeys { day -> day >= keep }) }
    }

    private fun tick(state: GameState, time: Long, rng: Rng): GameState {
        var s = state
        val key = dateOf(time).toString()
        val ledger = s.days[key]
        if (ledger != null && !ledger.dungeonDone && s.bestStage >= rules.stagesPerZone) {
            s = dungeon(s.copy(days = s.days + (key to ledger.copy(dungeonDone = true))), time, rng)
        }

        s = study(s, time, rng)
        if (s.restTicks > 0) {
            val left = s.restTicks - 1
            return if (left > 0) s.copy(restTicks = left) else s.copy(restTicks = 0, hpFraction = 1.0, status = HeroStatus.FIGHTING)
        }

        val cost = energyPerFight(s)
        // Antes de acampar, come algo del huerto.
        if (s.energy < cost && s.provisions >= 1) s = s.copy(provisions = s.provisions - 1, energy = s.energy + rules.provisionEnergy)
        if (s.energy < cost) {
            val healed = min(1.0, s.hpFraction + rules.healBetweenFights * multiplier(s, Stat.HEAL) * wits(s))
            if (s.status != HeroStatus.CAMPING) {
                s = s.log(time, EventKind.CAMP, tr("Sin energía, ${s.heroName} acampa. Volverá al camino cuando camines.", "Out of energy, ${s.heroName} makes camp. Your steps will bring them back to the road."))
            }
            return s.copy(status = HeroStatus.CAMPING, hpFraction = healed)
        }

        // Una poción antes de pelear malherido.
        val hurt = s.hpFraction
        if (s.potions > 0 && s.hpFraction < rules.potionBelow) s = s.copy(potions = s.potions - 1, hpFraction = min(1.0, s.hpFraction + rules.potionHeal * if (Curse.WITHER in relics.curses(s)) 0.5 else 1.0))
        val style = monsterAt(s.stage).style
        val hero = heroFighter(s, style)
        val monster = monsterFighter(s.stage)
        val turns = mutableListOf<Turn>()
        val hp = hero.maxHp * s.hpFraction
        val result = Combat.fight(hero, hp, monster, rng, turns)
        val ledgerNow = s.days[key] ?: DayLedger()
        val before = s.copy(
            carried = result.power,
            days = if (result.rare > 0) s.days + (key to ledgerNow.copy(rare = ledgerNow.rare + result.rare)) else s.days,
            energy = s.energy - cost, status = HeroStatus.FIGHTING,
            replay = Replay(time, s.stage, result.won, hero.maxHp.roundToInt(), hp.roundToInt(), monster.maxHp.roundToInt(), min(hero.start, hero.full).roundToInt(), turns, ((s.hpFraction - hurt) * hero.maxHp).roundToInt()),
        )
        s = if (result.won) victory(before, time, result.hpLeft / hero.maxHp, rng) else defeat(before)
        val fight = Fight(time, before.stage, result.won, (hp - result.hpLeft).roundToInt(), s.gold - before.gold, s.iron - before.iron, (s.xp - before.xp).roundToInt())
        return forge(s.copy(fights = (s.fights + fight).takeLast(MAX_FIGHTS)))
    }

    private fun victory(state: GameState, time: Long, hpFraction: Double, rng: Rng): GameState {
        var s = state
        val stage = s.stage
        val here = place(stage)
        val gold = ((3 + stage * 0.6) * (if (here.isBoss) 5 else 1) * multiplier(s, Stat.GOLD)).roundToLong()
        val iron = if (here.isBoss) 4L + stage / 10 else if (rng.nextDouble() < 0.5) 1L + stage / 20 else 0L
        s = s.copy(
            gold = s.gold + gold, iron = s.iron + iron,
            souls = if (loadout(s).of(SpecialType.SOULS) > 0) min(MAX_SOULS, s.souls + 1) else 0,
            hpFraction = min(1.0, hpFraction + rules.healBetweenFights * multiplier(s, Stat.HEAL) * wits(s)),
            stage = stage + 1,
            xp = s.xp + stats.xpFrom(stage, here.isBoss),
            totals = s.totals.copy(victories = s.totals.victories + 1, goldEarned = s.totals.goldEarned + gold),
        )
        if (here.isBoss || rng.nextDouble() < rules.dropChance * multiplier(s, Stat.LOOT)) {
            s = drop(s, stage, if (here.isBoss) 1 else 0, time, rng)
        }

        activeFamiliar(s)?.let { s = s.copy(familiars = s.familiars + (it.id to s.familiars.getValue(it.id) + rules.practicePerWin)) }
        activeAlly(s)?.let { s = s.copy(allies = s.allies + (it.id to s.allies.getValue(it.id) + 1)) }
        val level = heroLevel(s)
        if (level > heroLevel(state)) s = s.copy(
            // Un reparto de cuando los puntos nuevos iban todos a la stat de su clase: desde aquí, siguen la proporción.
            givenAt = if (s.given.isNotEmpty() && s.givenAt == 0) stats.toShare(state) else s.givenAt,
            resets = min(rules.maxResets, s.resets + level - heroLevel(state)),
            days = dateOf(time).toString().let { s.days + (it to (s.days[it] ?: DayLedger()).copy(level = level)) },
        ).log(time, EventKind.LEVEL, tr("${s.heroName} sube al nivel $level.", "${s.heroName} reaches level $level."))
        val (trained, news) = talents.win(s, rules.practicePerWin * if (here.isBoss) rules.xpBoss else 1.0, dateOf(time).toString())
        s = tellTalents(trained, news, time)
        s = raise(s, here, time, rng)
        s = explore(s, stage, time, rng)

        val next = stage + 1
        val firstTime = next > s.bestStage
        if (firstTime) s = s.copy(bestStage = next, bestSince = dateOf(time).toString())
        // Se mira lo ya recorrido para que las partidas empezadas antes también los encuentren.
        for (a in content.allies) if (a.stage <= s.bestStage && a.id !in s.allies) {
            s = s.copy(allies = s.allies + (a.id to 0.0)).log(time, EventKind.ALLY, tr("${allyName(s, a)} se une al grupo. ${a.text}", "${allyName(s, a)} joins the group. ${a.text}"))
        }
        s = welcome(s, time, rng)
        if (next % rules.checkpointEvery == 0 && next > s.checkpoint) s = s.copy(checkpoint = next)

        if (here.isBoss && firstTime) {
            s = s.log(time, EventKind.VICTORY, tr("${here.zone.boss.name} cae. ${here.zone.outro}", "${here.zone.boss.name} falls. ${here.zone.outro}"))
            val familiar = content.familiars.firstOrNull { it.id == here.zone.familiar }
            if (familiar != null && familiar.id !in s.familiars) {
                s = s.copy(familiars = s.familiars + (familiar.id to 0.0))
                    .log(time, EventKind.FAMILIAR, tr("${familiarName(s, familiar)} se une al viaje. ${familiar.text}", "${familiarName(s, familiar)} joins the journey. ${familiar.text}"))
            }
            val entered = place(next)
            s = s.log(time, EventKind.STORY, if (entered.lap == 0) "${entered.zone.name}. ${entered.zone.intro}" else tr("El camino vuelve a ${zoneName(next)}, más peligroso que antes.", "The road returns to ${zoneName(next)}, more dangerous than before."))
        }
        return s
    }

    /** Si hay un edificio sin nadie, puede que llegue alguien. Es raro, pero cada victoria sin nadie lo acerca. */
    private fun welcome(s: GameState, time: Long, rng: Rng): GameState {
        val homes = trades.vacant(s)
        val coming = content.neighbors.filter { n -> n.id !in s.neighbors && content.buildings.none { it.id == n.home && trades.isSecret(s, it) } }
        if (homes.isEmpty() || coming.isEmpty()) return s.copy(vacancy = 0)
        if (rng.nextDouble() >= rules.arrivalChance + rules.arrivalGrowth * s.vacancy) return s.copy(vacancy = s.vacancy + 1)
        val home = homes[rng.nextInt(homes.size)]
        val n = coming.firstOrNull { it.home == home.id } ?: coming[rng.nextInt(coming.size)]
        val place = home.name.lowercase()
        return s.copy(neighbors = s.neighbors + (n.id to emptyMap()), vacancy = 0)
            .log(time, EventKind.NEIGHBOR, tr("${neighborName(s, n)} llega al poblado y se queda a trabajar donde no había nadie: $place. ${n.text}", "${neighborName(s, n)} comes to the village and stays to work where nobody did: $place. ${n.text}"))
    }

    /** Quien sabe hacerlo levanta a los que vence. A un jefe, siempre, y queda como capitán con otro nombre. */
    private fun raise(state: GameState, here: Place, time: Long, rng: Rng): GameState {
        if (loadout(state).of(SpecialType.MINION) == 0.0) return state
        val id = "${here.zone.id}/${if (here.isBoss) BOSS else (here.step % here.zone.monsters.size).toString()}"
        if (id in state.raised || !here.isBoss && rng.nextDouble() >= rules.raiseChance) return state
        val s = state.copy(raised = state.raised + id)
        if (!here.isBoss) return s
        val boss = here.zone.boss.name
        return s.log(time, EventKind.ALLY, tr("«Levántate.» $boss obedece. Desde hoy se llama ${here.zone.captain} y va detrás de ${s.heroName}.", "“Rise.” $boss obeys. From today the name is ${here.zone.captain}, and it walks behind ${s.heroName}."))
    }

    /** Entre combate y combate puede haber una trampa o algo escondido. */
    private fun explore(state: GameState, stage: Int, time: Long, rng: Rng): GameState {
        val roll = rng.nextDouble()
        if (roll >= rules.trapChance + rules.secretChance) return state
        val sees = rng.nextDouble() < perception(state)
        if (roll < rules.trapChance) {
            val trap = content.traps[rng.nextInt(content.traps.size)]
            if (!sees) {
                val left = max(min(state.hpFraction, 0.1), state.hpFraction - rules.trapDamage)
                return state.copy(hpFraction = left).log(time, EventKind.TRAP, tr("${state.heroName} no ve $trap y sale con unos cuantos golpes.", "${state.heroName} misses $trap and comes away with a few bruises."))
            }
            val iron = 1L + stage / 15
            return state.copy(iron = state.iron + iron, totals = state.totals.copy(traps = state.totals.traps + 1))
                .log(time, EventKind.TRAP, tr("${state.heroName} ve a tiempo $trap y aprovecha el hierro.", "${state.heroName} spots $trap in time and salvages the iron."))
        }
        // Un secreto que no se encuentra no deja rastro.
        if (!sees) return state
        val secret = content.secrets[rng.nextInt(content.secrets.size)]
        val gold = ((10 + stage * 1.5) * multiplier(state, Stat.GOLD)).roundToLong()
        val found = state.copy(gold = state.gold + gold, totals = state.totals.copy(secrets = state.totals.secrets + 1, goldEarned = state.totals.goldEarned + gold))
            .log(time, EventKind.SECRET, tr("${state.heroName} encuentra un secreto: $secret. +$gold de oro y algo más.", "${state.heroName} finds a secret: $secret. +$gold gold and something else."))
        return drop(found, stage, 1, time, rng)
    }

    /** «Ana vence a Zorro: −34 de vida, +12 de oro.» */
    fun fightText(s: GameState, f: Fight): String {
        val hero = s.heroName
        val monster = monsterAt(f.stage).name
        val spoils = listOfNotNull(
            if (f.lost == 0) tr("sin un rasguño", "without a scratch") else tr("${signed(-f.lost.toLong())} de vida", "${signed(-f.lost.toLong())} health"),
            f.xp.takeIf { it != 0 }?.let { tr("${signed(it.toLong())} de experiencia", "${signed(it.toLong())} experience") },
            f.gold.takeIf { it != 0L }?.let { tr("${signed(it)} de oro", "${signed(it)} gold") }, f.iron.takeIf { it != 0L }?.let { tr("${signed(it)} de hierro", "${signed(it)} iron") },
        ).joinToString()
        return if (f.won) tr("$hero vence a $monster: $spoils.", "$hero beats $monster: $spoils.")
        else tr("$monster vence a $hero: $spoils. Vuelve al punto de control.", "$monster beats $hero: $spoils. Back to the checkpoint.")
    }

    private fun signed(n: Long) = if (n < 0) "−${-n}" else "+$n"

    private fun fullRest(s: GameState) = max(1, (rules.restMinutes * multiplier(s, Stat.REST) / rules.minutesPerFight).roundToInt())

    /** La parte de su vida que lleva recuperada. Mientras descansa va subiendo, aunque no pelea hasta tenerla entera. */
    fun recovered(s: GameState): Double = if (s.status == HeroStatus.RESTING) (1 - s.restTicks.toDouble() / fullRest(s)).coerceIn(0.0, 1.0) else s.hpFraction

    private fun defeat(state: GameState): GameState {
        return state.copy(
            stage = state.checkpoint, restTicks = fullRest(state), status = HeroStatus.RESTING, hpFraction = 0.0, souls = 0,
            totals = state.totals.copy(defeats = state.totals.defeats + 1),
        )
    }

    private fun drop(state: GameState, stage: Int, minRarity: Int, time: Long, rng: Rng): GameState {
        val options = content.rarities.withIndex().filter { it.index >= minRarity }
        var pick = rng.nextDouble() * options.sumOf { it.value.weight }
        val rarity = options.firstOrNull { pick -= it.value.weight; pick < 0 } ?: options.last()
        val slot = Slot.entries[rng.nextInt(Slot.entries.size)]
        val found = if (slot == Slot.ARMA) weaponFound(state, rarity.index, 1 + stage / 2, rng) else Item(slot, rarity.index, 1 + stage / 2, weight = if (slot == Slot.AMULETO) null else weightFound(state, slot, rng))
        if (rng.nextDouble() < rules.unknownChance) {
            // Lo que no cabe se deshace: por eso compensa saber identificar deprisa.
            if (state.unknown.size >= rules.unknownMax) return state.copy(iron = state.iron + scrap(found))
            return state.copy(unknown = state.unknown + found.copy(aura = relics.roll(rng)))
        }
        return offer(state, found, time)
    }

    /** Puede salir cualquier arma, sea de la clase que sea. La mitad son de las zonas que conoce, sobre todo de la que está entrenando. */
    private fun weaponFound(state: GameState, rarity: Int, level: Int, rng: Rng): Item {
        val known = if (rng.nextInt(2) == 0) content.regions.map { it.id } else state.regions.keys.toList() + listOf(state.region, state.region)
        val region = known[rng.nextInt(known.size)]
        val skilled = state.regions.keys.filter { it != region && talents.level(state, it) >= rules.hybridFrom }
        val hybrid = skilled.isNotEmpty() && talents.level(state, region) >= rules.hybridFrom && rng.nextInt(3) == 0
        return Item(Slot.ARMA, rarity, level, region, if (hybrid) skilled[rng.nextInt(skilled.size)] else null)
    }

    private fun weightFound(state: GameState, slot: Slot, rng: Rng): Weight =
        if (rng.nextDouble() < rules.ownWeightChance) trades.wears(state, slot) else Weight.entries[rng.nextInt(Weight.entries.size)]

    private fun worn(s: GameState, like: Item): Item? = if (like.slot == Slot.ARMA) s.weapons[like.region] else s.gear[like.slot]
    private fun wear(s: GameState, item: Item) =
        if (item.slot == Slot.ARMA) s.copy(weapons = s.weapons + ((item.region ?: s.region) to item)) else s.copy(gear = s.gear + (item.slot to item))
    private fun power(s: GameState, i: Item) = if (i.slot == Slot.ARMA) weaponPower(s, i) else baseGearPower(i)
    private fun scrap(item: Item?) = item?.let { content.rarities[it.rarity].iron } ?: 0

    /** Con lo que compite: lo que lleva o, en la ropa, lo que tenga de su mismo peso. */
    private fun rival(s: GameState, item: Item): Item? =
        if (item.weight == null) worn(s, item) else (listOfNotNull(s.gear[item.slot]) + s.spare).firstOrNull { it.slot == item.slot && it.weight == item.weight }

    /** Se queda con [item] en lugar de con su rival, que se deshace. */
    private fun put(s: GameState, item: Item): GameState {
        val old = rival(s, item)
        val next = if (item.weight == null) wear(s, item) else s.copy(gear = if (s.gear[item.slot] == old) s.gear - item.slot else s.gear, spare = s.spare.filter { it != old } + item)
        return dress(next.copy(iron = s.iron + scrap(old)))
    }

    /** Se viste con lo elegido o, si no, con lo mejor que tiene, dando ventaja al peso que prefiere, y guarda lo mejor de los demás. Lo maldito no se lo puede quitar. */
    private fun dress(state: GameState): GameState {
        var s = state
        val own = trades.wears(s)
        for (slot in listOf(Slot.ARMADURA, Slot.BOTAS)) {
            val worn = s.gear[slot]
            if (worn?.aura == Aura.CURSED) continue
            val all = wardrobe(s, slot)
            val kept = all.groupBy { it.weight }.map { (_, same) -> same.maxBy { power(s, it) } }
            val best = kept.firstOrNull { it.weight == s.keeps[slot] } ?: kept.maxByOrNull { power(s, it) * if (it.weight != own) 1.0 else if (s.wears == null) 1.35 else 10.0 } ?: continue
            s = s.copy(gear = s.gear + (slot to best), spare = s.spare.filter { it.slot != slot } + (kept - best), iron = s.iron + (all - kept.toSet()).sumOf { scrap(it) })
        }
        return s
    }

    /** El héroe se queda con lo mejor y deshace lo demás. Nunca se pone a sabiendas algo maldito, ni puede quitárselo. */
    private fun offer(state: GameState, item: Item, time: Long): GameState {
        val old = rival(state, item)
        if (item.aura == Aura.CURSED || worn(state, item)?.aura == Aura.CURSED || old != null && power(state, old) >= power(state, item)) return state.copy(iron = state.iron + scrap(item))
        val next = put(state, item)
        // Lo que va directo al arcón no es noticia.
        if (worn(next, item) != item) return next
        if (item.rarity < 2 && item.second == null && item.aura == Aura.NORMAL) return next
        return next.log(time, EventKind.LOOT, tr("${if (item.slot == Slot.ARMA) "Nueva arma" else "Nuevo equipo"}: ${describe(item)}.", "${if (item.slot == Slot.ARMA) "New weapon" else "New gear"}: ${describe(item)}."))
    }

    /** «Botas de barro (de cuero, calidad rara, con bendición)». */
    fun describe(item: Item): String = listOfNotNull(
        if (item.slot == Slot.ARMA) hybridNote(item) else item.weight?.cloth(tr)?.lowercase(), content.rarities[item.rarity].name.lowercase(), item.aura.label(tr).takeIf { item.aura != Aura.NORMAL },
    ).joinToString(", ", "${gearName(item)} (", ")")

    /** Lo que se ve de un objeto sin identificar: qué es, pero no cómo de bueno. */
    fun strangeName(item: Item): String = when (item.slot) {
        Slot.ARMA -> kind(item).label(tr).let { tr("Arma extraña: $it", "Strange weapon: $it") }
        Slot.ARMADURA -> item.weight?.cloth(tr)?.lowercase().orEmpty().let { tr("Armadura extraña de $it", "Strange $it armor") }
        Slot.BOTAS -> item.weight?.cloth(tr)?.lowercase().orEmpty().let { tr("Botas extrañas de $it", "Strange $it boots") }
        Slot.AMULETO -> tr("Amuleto extraño", "Strange amulet")
    }

    /** Una tanda de estudio y otra de altar. */
    private fun study(state: GameState, time: Long, rng: Rng): GameState {
        var s = state
        // Sin altar, una maldición no se va.
        val altar = content.buildings.firstOrNull { it.stat == Stat.CURSE && (s.village.levels[it.id] ?: 0) > 0 }
        val cursed = (s.gear.values + s.weapons.values).filter { it.aura == Aura.CURSED }
        if (cursed.isNotEmpty() && altar != null) {
            // De una en una, la peor va el doble de rápido y las demás esperan: con dos se tarda lo mismo de media, con más, algo más.
            val isAlone = cursed.size > 1 && trades.order(s, altar)?.oneByOne == true
            val step = rules.minutesPerFight / (1440 * rules.curseDays) * multiplier(s, Stat.CURSE) * if (isAlone) 2 else 1
            for (item in if (isAlone) listOf(relics.worst(cursed)) else cursed) {
                val lifted = item.lifted + step
                if (lifted < 1) { s = wear(s, item.copy(lifted = lifted)); continue }
                val clean = item.copy(aura = Aura.NORMAL, lifted = 0.0, covers = null)
                // Lo elegido para siempre no se cambia por lo que deja la maldición.
                val kept = s.keeps[item.slot]?.takeIf { clean.weight != item.covers?.weight }
                val old = item.covers?.takeIf { if (kept != null) it.weight == kept else power(s, it) > power(s, clean) }
                val end = if (old == null) "" else tr(" Vuelve a llevar ${gearName(old)}.", " Back to wearing ${gearName(old)}.")
                s = wear(s, old ?: clean).copy(iron = s.iron + scrap(if (old == null) item.covers else clean))
                    .log(time, EventKind.RELIC, tr("El altar deshace la maldición de ${gearName(item)}.$end", "The altar breaks the curse on ${gearName(item)}.$end"))
            }
        }
        if (s.unknown.isEmpty()) return s
        s = s.copy(appraisal = s.appraisal.copy(work = s.appraisal.work + relics.pace(s)))
        while (true) {
            val item = s.unknown.firstOrNull() ?: return s.copy(appraisal = s.appraisal.copy(work = 0.0))
            val work = relics.workFor(item)
            if (s.appraisal.work < work) return s
            val before = relics.skill(s)
            s = s.copy(unknown = s.unknown.drop(1), appraisal = Appraisal(s.appraisal.work - work, s.appraisal.practice + 1 + item.rarity))
            val curse = relics.curse(item)
            if (curse != null && worn(s, item)?.aura != Aura.CURSED && rng.nextDouble() < relics.sticks(s)) {
                s = wear(s, item.copy(covers = worn(s, item)))
                    .log(time, EventKind.CURSE, tr("${describe(item)} se le pega a ${s.heroName} al estudiarlo. ${curse.label(tr)}: ${curse.text(tr)}", "${describe(item)} latches on to ${s.heroName} while being studied. ${curse.label(tr)}: ${curse.text(tr)}"))
            } else {
                val end = if (curse != null) tr(" Lo deshace antes de que haga daño.", " Scrapped before it does any harm.") else ""
                s = offer(s.log(time, EventKind.RELIC, tr("Identificado: ${describe(item)}.$end", "Identified: ${describe(item)}.$end")), item, time)
            }
            if (relics.skill(s) > before) s = s.log(time, EventKind.RELIC, tr("Tasación sube al nivel ${relics.skill(s)}.", "Appraisal rises to level ${relics.skill(s)}."))
        }
    }

    /** Ponerse algo sin saber qué es. Sustituye a lo que llevara, salvo que esté maldito. */
    fun wearUnknown(s: GameState, index: Int, now: Long): GameState {
        val item = s.unknown.getOrNull(index) ?: return s
        val current = worn(s, item)
        if (current?.aura == Aura.CURSED) return s
        val work = if (index == 0) 0.0 else s.appraisal.work
        val curse = relics.curse(item)
        // Lo elegido para siempre se guarda en vez de deshacerse.
        val isKept = item.weight != null && current?.weight == s.keeps[item.slot] && current?.weight != item.weight
        val next = wear(s, if (curse == null) item else item.copy(covers = current))
            .copy(unknown = s.unknown.filterIndexed { i, _ -> i != index }, appraisal = s.appraisal.copy(work = work), iron = s.iron + if (curse == null && !isKept) scrap(current) else 0, spare = s.spare + listOfNotNull(current.takeIf { curse == null && isKept }))
        val end = if (curse == null) "" else " ${curse.label(tr)}: ${curse.text(tr)}" + tr(" No se lo puede quitar hasta que el altar lo deshaga.", " It can't come off until the altar breaks it.")
        return next.log(now, if (curse == null) EventKind.RELIC else EventKind.CURSE, tr("${s.heroName} se lo pone sin mirar: ${describe(item)}.$end", "${s.heroName} puts it on without looking: ${describe(item)}.$end"))
    }

    fun hybridNote(item: Item): String? = if (item.second == null) null else tr("híbrida", "hybrid")

    private fun forge(state: GameState): GameState {
        var s = state
        val cap = temperCap(s)
        while (true) {
            val open = Slot.entries.filter { (it in s.gear || it == Slot.ARMA && s.weapons.isNotEmpty()) && (s.temper[it] ?: 0) < cap }
            val attack = setOf(Slot.ARMA, Slot.AMULETO)
            val preferred = when (s.forgeFocus) {
                ForgeFocus.EQUILIBRADA -> open
                ForgeFocus.ATAQUE -> open.filter { it in attack }.ifEmpty { open }
                ForgeFocus.DEFENSA -> open.filter { it !in attack }.ifEmpty { open }
            }
            val slot = preferred.minByOrNull { s.temper[it] ?: 0 } ?: return s
            val temper = s.temper[slot] ?: 0
            val (gold, iron) = forgeCost(s, temper)
            if (s.gold < gold || s.iron < iron) return s
            s = s.copy(gold = s.gold - gold, iron = s.iron - iron, temper = s.temper + (slot to temper + 1))
        }
    }

    /** La Sima: una bajada automática al día que no gasta energía ni debilita al héroe. */
    private fun dungeon(state: GameState, time: Long, rng: Rng): GameState {
        var s = state
        val hero = heroFighter(s)
        val start = max(0, s.dungeonBest - 5)
        var floor = start
        var hp = hero.maxHp
        while (floor < start + rules.dungeonMaxFloors) {
            val result = Combat.fight(heroFighter(s, monsterAt(floor).style), hp, monsterFighter(floor), rng)
            if (!result.won) break
            floor++
            hp = min(hero.maxHp, result.hpLeft + hero.maxHp * rules.dungeonHeal)
            if (floor % 5 == 0) s = drop(s, floor, 1, time, rng)
        }
        val cleared = floor - start
        val iron = cleared * (2L + floor / 10)
        val record = floor > s.dungeonBest
        s = s.copy(iron = s.iron + iron, dungeonBest = max(s.dungeonBest, floor))
        val text = if (cleared == 0) tr("La Sima no deja que ${s.heroName} pase hoy del piso ${start + 1}.", "The Chasm won't let ${s.heroName} past floor ${start + 1} today.")
        else tr("${s.heroName} baja a la Sima hasta el piso $floor${if (record) ", nuevo récord" else ""}. +$iron de hierro.", "${s.heroName} goes down the Chasm to floor $floor${if (record) ", a new record" else ""}. +$iron iron.")
        return s.log(time, EventKind.DUNGEON, text)
    }

    // ---------- Gestiones opcionales ----------

    /** Cambia de personaje: su aspecto, el recurso con el que pelea y adónde van los puntos sin repartir. Lo aprendido y la zona en la que entrena siguen igual. */
    fun chooseHero(s: GameState, id: String) = arm(dress(s.copy(heroId = content.hero(id).id)))

    /** Cambia el aspecto. Nada más. */
    fun chooseFigure(s: GameState, figure: Figure) = s.copy(figure = figure)

    fun trainIn(s: GameState, regionId: String, now: Long): GameState {
        val moved = talents.goTo(s, regionId)
        if (moved.region in s.regions) return moved
        val r = talents.region(moved.region)
        return moved.log(now, EventKind.TALENT, tr("${s.heroName} llega a la zona de ${r.name}. Ganando allí aprenderá ${r.talents.first().name}.", "${s.heroName} reaches the ${r.name} region. Winning there will teach ${r.talents.first().name}."))
    }

    /** Marca un talento como meta y va a entrenar a su zona. */
    fun aimFor(s: GameState, talentId: String, now: Long): GameState {
        val region = talents.regionOf(talentId) ?: return s
        val moved = trainIn(s, region.id, now)
        return if (talentId in moved.regions.getValue(region.id).learned) moved else moved.copy(goal = talentId)
    }

    /** Si ahora puede reiniciar una zona: solo parado, y si le queda alguno. Cuando los talentos de la zona han cambiado, una vez y siempre. */
    fun canReset(s: GameState, regionId: String): Boolean = regionId in s.renewed || s.status != HeroStatus.FIGHTING && s.resets > 0

    /** Reinicia una zona como dice [Talents.reset]. Si no puede ser, todo se queda como está. */
    fun resetTalents(s: GameState, regionId: String, moves: Map<String, Int>, picks: List<String>, now: Long): GameState {
        val next = (if (canReset(s, regionId)) talents.reset(s, regionId, moves, picks) else null) ?: return s
        fun names(id: String) = next.regions.getValue(id).learned.filter { it !in s.regions[id]?.learned.orEmpty() || id == regionId }.joinToString(", ") { talents.talent(it)!!.name }
        val r = talents.region(regionId)
        val there = moves.filterValues { it > 0 }.keys.joinToString("") { " ${talents.region(it).name}: ${names(it)}." }
        return (if (regionId in s.renewed) next.copy(renewed = s.renewed - regionId) else next.copy(resets = s.resets - 1))
            .log(now, EventKind.TALENT, tr("Has reiniciado los talentos de la zona de ${r.name}. ${s.heroName} se queda con: ${names(r.id)}.$there", "You have reset the talents of the ${r.name} region. ${s.heroName} keeps: ${names(r.id)}.$there"))
    }

    /** null deja que el héroe elija. Los huecos de combinaciones que falten se crean vacíos. */
    fun useBuild(s: GameState, index: Int?): GameState {
        if (index == null) return s.copy(activeBuild = null)
        val builds = s.builds + (s.builds.size..index).map { Build("Mezcla ${it + 1}") }
        return s.copy(builds = builds, activeBuild = index)
    }

    /** Pone o quita un talento de la combinación activa. No pasa del límite de talentos. */
    fun toggleTalent(s: GameState, talentId: String): GameState {
        val index = s.activeBuild ?: return s
        val build = s.build() ?: return s
        val talents = when {
            talentId in build.talents -> build.talents - talentId
            build.talents.size >= this.talents.slots(heroLevel(s)) || this.talents.learned(s).none { it.id == talentId } -> return s
            else -> build.talents + talentId
        }
        return s.copy(builds = s.builds.toMutableList().also { it[index] = build.copy(talents = talents) })
    }

    fun chooseBuilding(s: GameState, id: String?, now: Long) = s.copy(village = s.village.copy(nextChoice = id)).grow(0.0, now, dateOf(now))

    /** Desde hoy el poblado crece con tareas. Si solo se había pausado, sigue contando desde el día en que se conectó. */
    fun connectTasks(s: GameState, rules: Map<String, LevelRule>, now: Long): GameState =
        if (s.tasksEnabled && s.tasksSince != null) s
        else s.copy(tasksEnabled = true, tasksSince = s.tasksSince ?: dateOf(now).toString(), levelRules = rules + s.levelRules)

    /** No llegan tareas: el poblado vuelve a crecer con la actividad hasta que lleguen. */
    fun pauseTasks(s: GameState) = s.copy(tasksEnabled = false)
    fun disconnectTasks(s: GameState) = s.copy(tasksEnabled = false, tasksSince = null)

    fun changeLevelRule(s: GameState, id: String, rule: LevelRule, now: Long): GameState {
        val next = s.copy(levelRules = s.levelRules + (id to rule))
        // Los días ya cerrados se quedan con el valor que tenían.
        val last = lastTasks(next) ?: return next
        return creditTasks(next, listOf(last), now, again = true)
    }

    /** El último día con tareas. No siempre es hoy: la app de tareas puede cambiar de día más tarde que el reloj. */
    fun lastTasks(s: GameState): DayTasks? = s.days.values.mapNotNull { it.tasks }.maxByOrNull { it.date }

    fun allyName(s: GameState, a: Ally): String = s.names[a.id] ?: a.name
    fun neighborName(s: GameState, n: Neighbor): String = s.names[n.id] ?: n.name
    /** «Telmo», sin su profesión. */
    private fun shortName(s: GameState, n: Neighbor): String = neighborName(s, n).substringBefore(',').substringBefore(" the ")
    fun familiarName(s: GameState, f: Familiar): String = s.names[f.id] ?: f.name

    fun nameHero(s: GameState, name: String): GameState = cleanName(name)?.let { s.copy(heroName = it) } ?: s

    /** Cambia el nombre de un aliado o de un familiar. Vacío, vuelve al suyo. */
    fun rename(s: GameState, id: String, name: String): GameState = s.copy(names = cleanName(name)?.let { s.names + (id to it) } ?: (s.names - id))

    /** En una línea y sin pasar de [MAX_NAME]. null si no queda nada. */
    private fun cleanName(name: String): String? = name.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(MAX_NAME).trim().ifEmpty { null }

    private fun GameState.log(time: Long, kind: EventKind, text: String): GameState {
        if (kind !in BIG) return write(time, kind, text)
        val key = dateOf(time).toString()
        val day = days[key] ?: DayLedger()
        return copy(days = days + (key to day.copy(marks = day.marks + kind))).write(time, kind, text)
    }

    private fun GameState.write(time: Long, kind: EventKind, text: String): GameState {
        val last = chronicle.lastOrNull()
        val next = if (last != null && last.kind == kind && last.text == text) {
            chronicle.dropLast(1) + last.copy(time = time, count = last.count + 1)
        } else {
            chronicle + Event(time, kind, text)
        }
        // Cada pantalla olvida lo suyo más antiguo, y así lo de una no echa a lo de otra.
        val page = Event(time, kind, text).page
        if (next.count { it.page == page && !it.isKept } <= MAX_EVENTS) return copy(chronicle = next)
        val oldest = next.indexOfFirst { it.page == page && !it.isKept }
        return copy(chronicle = next.filterIndexed { i, _ -> i != oldest })
    }

    companion object {
        const val BOSS = "jefe"
        const val MAX_NAME = 20
        private const val KEEP_DAYS = 70L
        private val MARKS = Regex("\\p{M}+")
        private val NOT_LETTERS = Regex("[^\\p{L}]+")
        /** Lo que se señala en el día en que pasó. */
        private val BIG = setOf(EventKind.LEVEL, EventKind.VICTORY, EventKind.SPELL)
        /** De cada pantalla, sin contar lo que no se borra. */
        private const val MAX_EVENTS = 150
        private const val MAX_FIGHTS = 120
        private const val MAX_SOULS = 5

        /** Desde cuánto se dice que un enemigo pega fuerte o va muy protegido. */
        private const val STRONG = 1.15
        private const val ARMORED = 1.2
    }
}
