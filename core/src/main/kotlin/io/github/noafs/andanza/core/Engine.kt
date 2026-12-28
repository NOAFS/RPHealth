package io.github.noafs.andanza.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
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
    val talents = Talents(content)
    val spells = Spells(content)
    private val tickMillis = rules.minutesPerFight * 60_000L

    fun newGame(heroId: String, now: Long, seed: Long = now): GameState {
        val today = dateOf(now).toString()
        val hero = content.hero(heroId)
        val first = content.zones.first()
        return GameState(
            startDate = today, lastTick = now, lastDate = today, rng = seed, heroId = hero.id,
            energy = rules.baseDailyEnergy,
            days = mapOf(today to DayLedger()),
        ).let { talents.goTo(it, hero.region).first }.log(now, EventKind.STORY, "${hero.name} se pone en camino. ${first.intro}")
    }

    /** Adapta una partida guardada por una versión anterior sin perder nada de lo ganado. */
    fun migrate(old: GameState): GameState {
        if (old.version >= GameState.VERSION) return old
        var s = old.copy(version = GameState.VERSION)
        val region = content.hero(s.heroId).region
        s = talents.goTo(s, region).first
        // El esfuerzo hecho hasta ahora cuenta como entrenado en la zona del héroe.
        s = talents.train(s, s.attributePoints.values.sum()).first
        val weapon = s.gear[Slot.ARMA] ?: return s
        return s.copy(gear = s.gear - Slot.ARMA, weapons = mapOf(region to weapon.copy(region = region)))
    }

    fun dateOf(time: Long): LocalDate = Instant.ofEpochMilli(time).atZone(zoneId).toLocalDate()

    // ---------- Consultas ----------

    fun attributeLevel(points: Double): Int =
        (points / rules.attributeCurveBase).pow(1 / rules.attributeCurvePower).let { (it + 1e-9).toInt() }

    fun pointsForLevel(level: Int): Double = rules.attributeCurveBase * level.toDouble().pow(rules.attributeCurvePower)

    fun attributeLevel(s: GameState, a: Attribute) = attributeLevel(s.attributePoints[a] ?: 0.0)

    fun heroLevel(s: GameState): Int = 1 + Attribute.entries.sumOf { attributeLevel(s, it) } / 2

    /** Cuánto falta para el siguiente nivel del héroe, de 0 a 1. Hacen falta dos subidas de atributo. */
    fun heroProgress(s: GameState): Double {
        val levels = Attribute.entries.sumOf { attributeLevel(s, it) }
        val closest = Attribute.entries.maxOf { a ->
            val points = s.attributePoints[a] ?: 0.0
            val level = attributeLevel(points)
            (points - pointsForLevel(level)) / (pointsForLevel(level + 1) - pointsForLevel(level))
        }
        return ((levels % 2 + closest) / 2).coerceIn(0.0, 1.0)
    }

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

    fun familiarLevel(points: Double): Int = 1 + (points / 100).pow(0.6).toInt()

    fun buildingCost(level: Int): Double = rules.buildingCost * (level + 1)

    fun nextBuilding(s: GameState): Building? {
        fun level(b: Building) = s.village.levels[b.id] ?: 0
        val open = content.buildings.filter { level(it) < rules.buildingMaxLevel }
        return open.firstOrNull { it.id == s.village.nextChoice } ?: open.minByOrNull { level(it) }
    }

    fun loadout(s: GameState): Loadout = talents.loadout(s, heroLevel(s))

    /** Multiplicador total de un valor: talentos, familiar, poblado y postura. */
    fun multiplier(s: GameState, stat: Stat): Double {
        val effects = loadout(s).effects
        var m = if (stat == Stat.DAILY_ENERGY) 1.0 else bonus(effects[stat] ?: 0.0)
        activeFamiliar(s)?.takeIf { it.stat == stat }?.let {
            m *= bonus(it.perLevel * familiarLevel(s.familiars.getValue(it.id)) * bonus(effects[Stat.FAMILIAR] ?: 0.0))
        }
        content.buildings.filter { it.stat == stat && stat != Stat.DAILY_ENERGY }.forEach { b ->
            m *= bonus(b.perLevel * (s.village.levels[b.id] ?: 0))
        }
        m *= when (s.stance) {
            Stance.PRUDENTE -> if (stat == Stat.DEFENSE) 1.2 else if (stat == Stat.ATTACK) 0.88 else 1.0
            Stance.AUDAZ -> if (stat == Stat.ATTACK) 1.15 else if (stat == Stat.DEFENSE) 0.8 else 1.0
            Stance.EQUILIBRADA -> 1.0
        }
        return m
    }

    private fun bonus(amount: Double) = max(0.2, 1 + amount)

    fun gearPower(item: Item?, temper: Int): Double =
        if (item == null) 0.0 else baseGearPower(item) * (1 + rules.temperBonus * temper)

    private fun baseGearPower(item: Item) = (2.0 + item.level) * content.rarities[item.rarity].multiplier

    fun gearName(item: Item): String {
        val names = item.region?.let { talents.region(it).weapons } ?: content.gearNames[item.slot] ?: talents.region("").weapons
        return names[min(item.level / 10, names.lastIndex)]
    }

    /** Hasta qué nivel de arma sabe usar. Crece con la zona; una híbrida pide saber de las dos. */
    fun weaponCap(s: GameState, item: Item): Int {
        fun cap(region: String?) = rules.weaponLevelBase + rules.weaponLevelPerRegion * talents.level(s, region ?: s.region)
        return if (item.second == null) cap(item.region) else min(cap(item.region), cap(item.second))
    }

    fun weaponPower(s: GameState, item: Item?): Double {
        if (item == null) return 0.0
        val usable = item.copy(level = min(item.level, weaponCap(s, item)))
        return gearPower(usable, s.temper[Slot.ARMA] ?: 0) * if (item.second != null) rules.hybridBonus else 1.0
    }

    fun weaponStyles(item: Item?, s: GameState): Set<Style> =
        if (item == null) setOf(talents.region(s.region).style) else listOfNotNull(item.region, item.second).map { talents.region(it).style }.toSet()

    /** Ventaja de estilo contra [enemy]. Un arma híbrida se queda con lo mejor de sus dos estilos. */
    fun edge(s: GameState, item: Item?, enemy: Style): Double {
        if (SpecialType.SHAPESHIFT in loadout(s).specials) return 1 + rules.styleAdvantage
        return weaponStyles(item, s).maxOf { mine ->
            when {
                mine.beats(enemy) -> 1 + rules.styleAdvantage
                enemy.beats(mine) -> 1 - rules.styleAdvantage
                else -> 1.0
            }
        }
    }

    /** El arma que más daño hace contra [enemy], o la mejor en general si es null. */
    fun weaponFor(s: GameState, enemy: Style?): Item? = s.weapons.values.maxByOrNull { attack(s, it) * if (enemy == null) 1.0 else edge(s, it, enemy) }

    private fun attack(s: GameState, weapon: Item?): Double =
        14 + 1.8 * attributeLevel(s, Attribute.FUERZA) + 0.6 * attributeLevel(s, Attribute.DESTREZA) + weaponPower(s, weapon) +
            0.4 * gearPower(s.gear[Slot.AMULETO], s.temper[Slot.AMULETO] ?: 0)

    fun heroFighter(s: GameState, enemy: Style? = null): Fighter {
        val weapon = weaponFor(s, enemy)
        fun lvl(a: Attribute) = attributeLevel(s, a).toDouble()
        fun gear(slot: Slot) = gearPower(s.gear[slot], s.temper[slot] ?: 0)
        val hero = content.hero(s.heroId)
        return Fighter(
            name = hero.name,
            maxHp = (110 + 12 * lvl(Attribute.VIGOR) + 5 * gear(Slot.ARMADURA)) * multiplier(s, Stat.HP),
            attack = attack(s, weapon) * multiplier(s, Stat.ATTACK),
            defense = (8 + 2.0 * lvl(Attribute.TEMPLE) + 0.8 * lvl(Attribute.VIGOR) + 0.8 * gear(Slot.ARMADURA) + 0.8 * gear(Slot.BOTAS)) *
                multiplier(s, Stat.DEFENSE),
            crit = min(0.5, (0.05 + 0.005 * lvl(Attribute.DESTREZA)) * multiplier(s, Stat.CRIT)),
            dodge = min(0.35, (0.03 + 0.003 * lvl(Attribute.DESTREZA)) * multiplier(s, Stat.DODGE)),
            specials = loadout(s).specials,
            edge = if (enemy == null) 1.0 else edge(s, weapon, enemy),
            spells = spells.active(s),
            spellEvery = rules.spellEvery,
        )
    }

    fun monsterFighter(stage: Int): Fighter {
        val m = monsterAt(stage)
        val boss = place(stage).isBoss
        val scale = (1 + stage / 10.0).pow(rules.monsterGrowth)
        return Fighter(
            name = m.name,
            maxHp = rules.monsterHp * scale * m.hp * if (boss) rules.bossHp else 1.0,
            attack = rules.monsterAttack * scale * m.attack * if (boss) rules.bossAttack else 1.0,
            defense = rules.monsterDefense * (1 + stage / 10.0) * m.defense,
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

    fun energyPerFight(s: GameState): Double = rules.energyPerFight * multiplier(s, Stat.ENERGY_COST)

    /** Energía fija de cada día: la base más lo que aporte el poblado. */
    fun baseEnergy(s: GameState): Double = rules.baseDailyEnergy +
        content.buildings.filter { it.stat == Stat.DAILY_ENERGY }.sumOf { it.perLevel * (s.village.levels[it.id] ?: 0) } +
        (loadout(s).effects[Stat.DAILY_ENERGY] ?: 0.0)

    fun upkeepEnergy(metrics: Map<Metric, Double>): Map<String, Double> =
        content.upkeep.groupBy { it.group }.mapValues { (_, list) ->
            list.maxOf { min(1.0, (metrics[it.metric] ?: 0.0) / it.full) * it.energy }
        }

    fun upkeepMax(group: String): Double = content.upkeep.filter { it.group == group }.maxOf { it.energy }

    fun energyCap(s: GameState): Double =
        (baseEnergy(s) + content.upkeep.map { it.group }.distinct().sumOf(::upkeepMax)) * rules.energyDaysStored

    fun missionsFor(date: String): List<Mission> {
        val rng = Rng(LocalDate.parse(date).toEpochDay() * 7919)
        val pool = content.missions.toMutableList()
        val first = pool.filter { it.metric == Metric.STEPS }.let { it[rng.nextInt(it.size)] }
        pool.removeAll { it.metric == first.metric }
        return buildList {
            add(first)
            repeat(2) {
                if (pool.isEmpty()) return@repeat
                val next = pool[rng.nextInt(pool.size)]
                pool.removeAll { it.metric == next.metric }
                add(next)
            }
        }
    }

    fun temperCap(s: GameState): Int = 3 + heroLevel(s)

    fun forgeCost(s: GameState, temper: Int): Pair<Long, Long> {
        val m = multiplier(s, Stat.FORGE_COST)
        return ((20 * (temper + 1.0).pow(1.5) * m).roundToLong()) to ((3 * (temper + 1.0).pow(1.35) * m).roundToLong())
    }

    // ---------- Datos que llegan de fuera ----------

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

    private fun creditDay(state: GameState, day: DayHealth, date: LocalDate, today: LocalDate, now: Long): GameState {
        var s = state
        val old = s.days[day.date] ?: DayLedger()
        val measured = Metric.entries.associateWith { max(old.metrics[it] ?: 0.0, day.metrics[it] ?: 0.0) }
        val metrics = withDerived(s, date, measured).filterValues { it > 0 }

        val earned = Attribute.entries.associateWith { a ->
            content.conversions.filter { it.attribute == a }.sumOf { c ->
                min(metrics[c.metric] ?: 0.0, c.dailyCap) / c.per * c.points
            }
        }
        val gains = earned.mapValues { (a, v) -> max(0.0, v - (old.attributePoints[a] ?: 0.0)) }
        val before = s
        val totalGain = gains.values.sum()
        val familiar = activeFamiliar(s)
        s = s.copy(
            attributePoints = Attribute.entries.associateWith { (s.attributePoints[it] ?: 0.0) + gains.getValue(it) },
            familiars = if (familiar == null) s.familiars else s.familiars + (familiar.id to s.familiars.getValue(familiar.id) + totalGain),
        )

        var ledger = old.copy(
            metrics = metrics,
            attributePoints = Attribute.entries.associateWith { (old.attributePoints[it] ?: 0.0) + gains.getValue(it) },
        )

        val region = talents.region(s.region)
        val trained = talents.points(region, metrics) - talents.points(region, old.metrics)
        val (after, news) = talents.train(s, max(0.0, trained))
        s = after
        for ((r, t) in news) s = s.log(now, EventKind.TALENT, "${r.name}, nivel ${s.regions.getValue(r.id).learned.indexOf(t.id) + 1}: aprende ${t.name}.")

        // El mantenimiento solo se recarga con días recientes; los antiguos cuentan para atributos y nada más.
        val recent = !date.isBefore(today.minusDays(rules.energyDaysBack.toLong()))
        if (recent && !date.isBefore(LocalDate.parse(s.startDate))) {
            val upkeep = upkeepEnergy(metrics).values.sum()
            val add = max(0.0, upkeep - old.upkeepEnergy)
            ledger = ledger.copy(upkeepEnergy = old.upkeepEnergy + add)
            s = s.copy(energy = min(max(s.energy, energyCap(s)), s.energy + add))

            for (m in missionsFor(day.date)) {
                if (m.id in ledger.missionsDone || (metrics[m.metric] ?: 0.0) < m.target) continue
                ledger = ledger.copy(missionsDone = ledger.missionsDone + m.id)
                val scale = 1 + s.bestStage / 10
                s = s.copy(
                    gold = s.gold + m.gold * scale, iron = s.iron + m.iron * scale,
                    totals = s.totals.copy(missions = s.totals.missions + 1),
                ).log(now, EventKind.MISSION, "Encargo cumplido: ${m.text}. +${m.gold * scale} de oro y +${m.iron * scale} de hierro.")
            }

            if (!s.tasksEnabled && ledger.tasks == null) {
                val full = upkeepMax(ACTIVITY_GROUP)
                val ratio = if (full > 0) (upkeepEnergy(metrics)[ACTIVITY_GROUP] ?: 0.0) / full else 0.0
                val growth = max(ledger.villageGrowth, rules.villageFromActivity * ratio)
                s = s.grow(growth - ledger.villageGrowth, now)
                ledger = ledger.copy(villageGrowth = growth, activityGrowth = growth)
            }
        }
        s = s.copy(days = s.days + (day.date to ledger))

        for (a in Attribute.entries) {
            val from = attributeLevel(before, a)
            val to = attributeLevel(s, a)
            if (to > from) s = s.log(now, EventKind.HEALTH, "${a.label} sube al nivel $to.")
        }
        return s
    }

    /** Variedad y constancia. La racha solo suma: perderla no quita nada. */
    private fun withDerived(s: GameState, date: LocalDate, m: Map<Metric, Double>): Map<Metric, Double> {
        fun active(x: Map<Metric, Double>) = (upkeepEnergy(x)[ACTIVITY_GROUP] ?: 0.0) >= upkeepMax(ACTIVITY_GROUP) / 2
        val kinds = VARIETY_MINIMUM.count { (metric, least) -> (m[metric] ?: 0.0) >= least }
        val streak = if (!active(m)) 0 else 1 + (1L..6L).takeWhile { back -> s.days[date.minusDays(back).toString()]?.let { active(it.metrics) } == true }.size
        return m + mapOf(
            Metric.VARIETY to max(m[Metric.VARIETY] ?: 0.0, if (kinds >= 2) kinds.toDouble() else 0.0),
            Metric.STREAK to max(m[Metric.STREAK] ?: 0.0, streak.toDouble()),
        )
    }

    /** Lo que crecería el poblado con las tareas de ese día. */
    fun taskGrowth(s: GameState, day: DayTasks): Double {
        if (day.rest) return 0.0
        var growth = 0.0
        for (level in day.levels) {
            val rule = s.levelRules[level.id] ?: continue
            val done = min(level.done, level.due)
            if (rule.required && done < level.due) return 0.0
            if (level.due > 0) growth += rule.growth * done.toDouble() / level.due
        }
        return growth
    }

    /**
     * Abona tareas. Cada día sustituye a lo que se sabía de él, así que aquí sí puede bajar: si se desmarca algo,
     * ese crecimiento se descuenta del que esté por gastar, sin derribar nada.
     */
    fun creditTasks(state: GameState, days: List<DayTasks>, now: Long): GameState = creditTasks(state, days, now, again = false)

    private fun creditTasks(state: GameState, days: List<DayTasks>, now: Long, again: Boolean): GameState {
        if (!state.tasksEnabled) return state
        val today = dateOf(now)
        val from = LocalDate.parse(maxOf(state.startDate, state.tasksSince ?: state.startDate))
        var s = state
        for (day in days.sortedBy { it.date }) {
            val date = LocalDate.parse(day.date)
            if (date.isBefore(from) || date.isAfter(today)) continue
            val old = s.days[day.date] ?: DayLedger()
            // Un día que no ha cambiado se queda con el valor que se le dio entonces.
            if (old.tasks == day && !again) continue
            // Un nivel que el juego no conoce entra con un valor modesto hasta que la persona lo ajuste.
            val unknown = day.levels.filter { it.id !in s.levelRules }.associate { it.id to LevelRule(1, false) }
            s = s.copy(levelRules = s.levelRules + unknown)
            val growth = max(old.activityGrowth, taskGrowth(s, day))
            s = s.grow(growth - old.villageGrowth, now)
            s = s.copy(days = s.days + (day.date to old.copy(tasks = day, villageGrowth = growth)))
        }
        return s
    }

    /**
     * Abona lo leído desde la última vez, repartido entre los días que han pasado. La primera lectura solo toma nota de por
     * dónde va cada libro. [real] es la fecha con la que se comparan las de los libros.
     */
    fun creditReading(state: GameState, books: List<BookRead>, now: Long, real: LocalDate = dateOf(now)): GameState {
        val today = dateOf(now)
        fun total(b: BookRead) = if (b.finishedOn != null) max(b.read, b.pages.toDouble()) else b.read
        val since = state.library.since ?: return state.copy(
            library = state.library.copy(since = real.toString(), lastDay = today.toString(), seen = state.library.seen + books.associate { it.id to total(it) }),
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
        val known = spells.known(state).map { it.id }.toSet()
        val slots = spells.slots(state)
        var s = state.copy(library = state.library.copy(seen = seen, lastDay = today.toString()))
        if (fresh > 0) for (day in days.reversed()) {
            val before = s.days[day.toString()]?.metrics?.get(Metric.READING_PAGES) ?: 0.0
            val after = before + fresh / days.size
            s = creditDay(s, DayHealth(day.toString(), mapOf(Metric.READING_PAGES to after)), day, today, now)
            val counted = min(after, rules.pagesPerDayCap) - min(before, rules.pagesPerDayCap)
            s = s.copy(library = s.library.copy(pages = s.library.pages + counted))
        }
        for (b in books) {
            val on = b.finishedOn ?: continue
            if (on < since || s.library.books.any { it.bookId == b.bookId }) continue
            s = s.copy(library = s.library.copy(books = s.library.books + spells.fromBook(b, on)))
        }
        for (spell in spells.known(s)) if (spell.id !in known) s = s.log(now, EventKind.SPELL, "${heroName(s)} aprende un hechizo: ${spell.name}.")
        if (spells.slots(s) > slots) s = s.log(now, EventKind.SPELL, "${heroName(s)} ya puede llevar ${spells.slots(s)} hechizos a la vez.")
        return s
    }

    /** Lo aprendido se queda. Al volver a conectar se toma nota otra vez de por dónde va cada libro. */
    fun disconnectReading(s: GameState) = s.copy(library = s.library.copy(since = null, lastDay = null, seen = emptyMap()))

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

    private fun GameState.grow(amount: Double, now: Long): GameState {
        var s = copy(village = village.copy(growth = village.growth + amount))
        while (true) {
            val b = nextBuilding(s) ?: return s
            val level = s.village.levels[b.id] ?: 0
            val cost = buildingCost(level)
            if (s.village.growth + 1e-9 < cost) return s
            s = s.copy(
                village = s.village.copy(
                    growth = s.village.growth - cost,
                    levels = s.village.levels + (b.id to level + 1),
                    nextChoice = null,
                ),
            ).log(now, EventKind.VILLAGE, if (level == 0) "El poblado estrena ${b.name.lowercase()}." else "${b.name} sube al nivel ${level + 1}.")
        }
    }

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

    /** Juega todos los combates que caben entre la última vez y [now]. */
    fun advance(state: GameState, now: Long): GameState {
        var s = state
        // Si el reloj del teléfono se atrasó, se espera; si el salto es grande, se empieza a contar desde ahora.
        if (now < s.lastTick) return if (s.lastTick - now > 86_400_000L) s.copy(lastTick = now) else s
        val oldest = now - rules.maxOfflineDays * 86_400_000L
        if (s.lastTick < oldest) s = s.copy(lastTick = oldest)

        s = openDays(s, dateOf(now), now)
        val rng = Rng(s.rng)
        while (s.lastTick + tickMillis <= now) {
            val time = s.lastTick + tickMillis
            s = tick(s.copy(lastTick = time), time, rng)
        }
        return s.copy(rng = rng.state)
    }

    private fun openDays(state: GameState, today: LocalDate, now: Long): GameState {
        var s = state
        var date = maxOf(LocalDate.parse(s.lastDate), today.minusDays(rules.maxOfflineDays.toLong()))
        if (!date.isBefore(today)) return s
        while (date.isBefore(today)) {
            date = date.plusDays(1)
            val key = date.toString()
            s = s.copy(
                lastDate = key,
                days = if (key in s.days) s.days else s.days + (key to DayLedger()),
                energy = min(max(s.energy, energyCap(s)), s.energy + baseEnergy(s)),
            )
        }
        val keep = today.minusDays(KEEP_DAYS).toString()
        return s.copy(days = s.days.filterKeys { it >= keep })
    }

    private fun tick(state: GameState, time: Long, rng: Rng): GameState {
        var s = state
        val key = dateOf(time).toString()
        val ledger = s.days[key]
        if (ledger != null && !ledger.dungeonDone && s.bestStage >= rules.stagesPerZone) {
            s = dungeon(s.copy(days = s.days + (key to ledger.copy(dungeonDone = true))), time, rng)
        }

        if (s.restTicks > 0) {
            val left = s.restTicks - 1
            return if (left > 0) s.copy(restTicks = left) else s.copy(restTicks = 0, hpFraction = 1.0, status = HeroStatus.FIGHTING)
        }

        val cost = energyPerFight(s)
        if (s.energy < cost) {
            val healed = min(1.0, s.hpFraction + rules.healBetweenFights * multiplier(s, Stat.HEAL))
            if (s.status != HeroStatus.CAMPING) {
                s = s.log(time, EventKind.CAMP, "Sin energía, ${heroName(s)} acampa. Volverá al camino con tu descanso y tu actividad.")
            }
            return s.copy(status = HeroStatus.CAMPING, hpFraction = healed)
        }

        val hero = heroFighter(s, monsterAt(s.stage).style)
        val monster = monsterFighter(s.stage)
        val result = Combat.fight(hero, hero.maxHp * s.hpFraction, monster, rng)
        s = s.copy(energy = s.energy - cost, status = HeroStatus.FIGHTING)
        s = if (result.won) victory(s, time, result.hpLeft / hero.maxHp, rng) else defeat(s, time, monster.name)
        return forge(s)
    }

    private fun victory(state: GameState, time: Long, hpFraction: Double, rng: Rng): GameState {
        var s = state
        val stage = s.stage
        val here = place(stage)
        val gold = ((3 + stage * 0.6) * (if (here.isBoss) 5 else 1) * multiplier(s, Stat.GOLD)).roundToLong()
        val iron = if (here.isBoss) 4L + stage / 10 else if (rng.nextDouble() < 0.5) 1L + stage / 20 else 0L
        s = s.copy(
            gold = s.gold + gold, iron = s.iron + iron,
            hpFraction = min(1.0, hpFraction + rules.healBetweenFights * multiplier(s, Stat.HEAL)),
            stage = stage + 1,
            totals = s.totals.copy(victories = s.totals.victories + 1, goldEarned = s.totals.goldEarned + gold),
        )
        if (here.isBoss || rng.nextDouble() < rules.dropChance * multiplier(s, Stat.LOOT)) {
            s = drop(s, stage, if (here.isBoss) 1 else 0, time, rng)
        }

        val next = stage + 1
        val firstTime = next > s.bestStage
        if (firstTime) s = s.copy(bestStage = next)
        if (next % rules.checkpointEvery == 0 && next > s.checkpoint) s = s.copy(checkpoint = next)

        if (here.isBoss && firstTime) {
            s = s.log(time, EventKind.VICTORY, "${here.zone.boss.name} cae. ${here.zone.outro}")
            val familiar = content.familiars.firstOrNull { it.id == here.zone.familiar }
            if (familiar != null && familiar.id !in s.familiars) {
                s = s.copy(familiars = s.familiars + (familiar.id to 0.0))
                    .log(time, EventKind.FAMILIAR, "${familiar.name} se une al viaje. ${familiar.text}")
            }
            val entered = place(next)
            s = s.log(time, EventKind.STORY, if (entered.lap == 0) "${entered.zone.name}. ${entered.zone.intro}" else "El camino vuelve a ${zoneName(next)}, más peligroso que antes.")
        }
        return s
    }

    private fun defeat(state: GameState, time: Long, monster: String): GameState {
        val rest = max(1, (rules.restMinutes * multiplier(state, Stat.REST) / rules.minutesPerFight).roundToInt())
        return state.copy(
            stage = state.checkpoint, restTicks = rest, status = HeroStatus.RESTING, hpFraction = 0.0,
            totals = state.totals.copy(defeats = state.totals.defeats + 1),
        ).log(time, EventKind.DEFEAT, "$monster puede con ${heroName(state)}, que vuelve sin fuerzas al último punto de control.")
    }

    private fun drop(state: GameState, stage: Int, minRarity: Int, time: Long, rng: Rng): GameState {
        val options = content.rarities.withIndex().filter { it.index >= minRarity }
        var pick = rng.nextDouble() * options.sumOf { it.value.weight }
        val rarity = options.firstOrNull { pick -= it.value.weight; pick < 0 } ?: options.last()
        val slot = Slot.entries[rng.nextInt(Slot.entries.size)]
        if (slot == Slot.ARMA) return dropWeapon(state, rarity, 1 + stage / 2, time, rng)
        val item = Item(slot, rarity.index, 1 + stage / 2)
        val current = state.gear[slot]
        if (current != null && baseGearPower(current) >= baseGearPower(item)) {
            return state.copy(iron = state.iron + rarity.value.iron)
        }
        val recycled = current?.let { content.rarities[it.rarity].iron } ?: 0
        val next = state.copy(gear = state.gear + (slot to item), iron = state.iron + recycled)
        return if (rarity.index >= 2) next.log(time, EventKind.LOOT, "Nuevo equipo: ${gearName(item)} (${rarity.value.name.lowercase()}).") else next
    }

    /** Las armas salen de las zonas que el héroe conoce, sobre todo de la que está entrenando. */
    private fun dropWeapon(state: GameState, rarity: IndexedValue<Rarity>, level: Int, time: Long, rng: Rng): GameState {
        val known = state.regions.keys.toList() + listOf(state.region, state.region)
        val region = known[rng.nextInt(known.size)]
        val skilled = state.regions.keys.filter { it != region && talents.level(state, it) >= rules.hybridFrom }
        val hybrid = skilled.isNotEmpty() && talents.level(state, region) >= rules.hybridFrom && rng.nextInt(3) == 0
        val item = Item(Slot.ARMA, rarity.index, level, region, if (hybrid) skilled[rng.nextInt(skilled.size)] else null)
        val current = state.weapons[region]
        if (current != null && weaponPower(state, current) >= weaponPower(state, item)) return state.copy(iron = state.iron + rarity.value.iron)
        val recycled = current?.let { content.rarities[it.rarity].iron } ?: 0
        val next = state.copy(weapons = state.weapons + (region to item), iron = state.iron + recycled)
        return if (rarity.index >= 2 || hybrid) next.log(time, EventKind.LOOT, "Nueva arma: ${gearName(item)} (${weaponKind(item)}, ${rarity.value.name.lowercase()}).") else next
    }

    fun weaponKind(item: Item): String = listOfNotNull(item.region, item.second).joinToString(" y ") { talents.region(it).name }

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
        val text = if (cleared == 0) "La Sima no deja pasar hoy del piso ${start + 1}."
        else "Bajada a la Sima hasta el piso $floor${if (record) ", nuevo récord" else ""}. +$iron de hierro."
        return s.log(time, EventKind.DUNGEON, text)
    }

    // ---------- Gestiones opcionales ----------

    /** Cambia solo el aspecto: lo aprendido y la zona en la que entrena siguen igual. */
    fun chooseHero(s: GameState, id: String) = s.copy(heroId = content.hero(id).id)

    fun trainIn(s: GameState, regionId: String, now: Long): GameState {
        val (moved, news) = talents.goTo(s, regionId)
        return news.fold(moved) { acc, (r, t) -> acc.log(now, EventKind.TALENT, "Llega a la zona de ${r.name} y aprende ${t.name}.") }
    }

    /** Marca un talento como meta y va a entrenar a su zona. */
    fun aimFor(s: GameState, talentId: String, now: Long): GameState {
        val region = talents.regionOf(talentId) ?: return s
        val moved = trainIn(s, region.id, now)
        return if (talentId in moved.regions.getValue(region.id).learned) moved else moved.copy(goal = talentId)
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

    fun chooseBuilding(s: GameState, id: String?, now: Long) = s.copy(village = s.village.copy(nextChoice = id)).grow(0.0, now)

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

    private fun heroName(s: GameState) = content.hero(s.heroId).name

    private fun GameState.log(time: Long, kind: EventKind, text: String): GameState {
        val last = chronicle.lastOrNull()
        val next = if (last != null && last.kind == kind && last.text == text) {
            chronicle.dropLast(1) + last.copy(time = time, count = last.count + 1)
        } else {
            chronicle + Event(time, kind, text)
        }
        if (next.size <= MAX_EVENTS) return copy(chronicle = next)
        // Lo rutinario se olvida antes que la historia.
        val oldest = next.indexOfFirst { it.kind in ROUTINE }.coerceAtLeast(0)
        return copy(chronicle = next.filterIndexed { i, _ -> i != oldest })
    }

    companion object {
        const val ACTIVITY_GROUP = "actividad"
        /** A partir de cuánto cuenta cada clase de actividad para la variedad del día. */
        private val VARIETY_MINIMUM = mapOf(
            Metric.STEPS to 5000.0, Metric.FLOORS to 5.0, Metric.CARDIO_MIN to 15.0, Metric.STRENGTH_MIN to 15.0, Metric.CALM_MIN to 10.0,
        )
        const val REST_GROUP = "descanso"
        private const val KEEP_DAYS = 35L
        private const val MAX_EVENTS = 150
        private val ROUTINE = setOf(EventKind.DEFEAT, EventKind.CAMP, EventKind.DUNGEON, EventKind.MISSION, EventKind.HEALTH)
    }
}
