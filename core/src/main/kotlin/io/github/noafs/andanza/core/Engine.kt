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
    private val tickMillis = rules.minutesPerFight * 60_000L

    fun newGame(heroId: String, now: Long, seed: Long = now): GameState {
        val today = dateOf(now).toString()
        val hero = content.hero(heroId)
        val first = content.zones.first()
        return GameState(
            startDate = today, lastTick = now, lastDate = today, rng = seed, heroId = hero.id,
            energy = rules.baseDailyEnergy,
            days = mapOf(today to DayLedger()),
        ).log(now, EventKind.STORY, "${hero.name} se pone en camino. ${first.intro}")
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

    /** Multiplicador total de un valor: clase, familiar, poblado y postura. */
    fun multiplier(s: GameState, stat: Stat): Double {
        var m = content.hero(s.heroId).modifiers[stat] ?: 1.0
        activeFamiliar(s)?.takeIf { it.stat == stat }?.let { m *= bonus(it.perLevel * familiarLevel(s.familiars.getValue(it.id))) }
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
        val names = content.gearNames.getValue(item.slot)
        return names[min(item.level / 10, names.lastIndex)]
    }

    fun heroFighter(s: GameState): Fighter {
        fun lvl(a: Attribute) = attributeLevel(s, a).toDouble()
        fun gear(slot: Slot) = gearPower(s.gear[slot], s.temper[slot] ?: 0)
        val hero = content.hero(s.heroId)
        return Fighter(
            name = hero.name,
            maxHp = (110 + 12 * lvl(Attribute.VIGOR) + 5 * gear(Slot.ARMADURA)) * multiplier(s, Stat.HP),
            attack = (14 + 1.8 * lvl(Attribute.FUERZA) + 0.6 * lvl(Attribute.DESTREZA) + 1.0 * gear(Slot.ARMA) + 0.4 * gear(Slot.AMULETO)) *
                multiplier(s, Stat.ATTACK),
            defense = (8 + 2.0 * lvl(Attribute.TEMPLE) + 0.8 * lvl(Attribute.VIGOR) + 0.8 * gear(Slot.ARMADURA) + 0.8 * gear(Slot.BOTAS)) *
                multiplier(s, Stat.DEFENSE),
            crit = min(0.5, (0.05 + 0.005 * lvl(Attribute.DESTREZA)) * multiplier(s, Stat.CRIT)),
            dodge = min(0.35, (0.03 + 0.003 * lvl(Attribute.DESTREZA)) * multiplier(s, Stat.DODGE)),
            passive = hero.passive,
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
        val hero = heroFighter(s)
        val monster = monsterFighter(s.stage)
        val hp = hero.maxHp * if (s.status == HeroStatus.RESTING) 1.0 else s.hpFraction
        return (1..samples).count { Combat.fight(hero, hp, monster, rng).won } / samples.toDouble()
    }

    fun energyPerFight(s: GameState): Double = rules.energyPerFight * multiplier(s, Stat.ENERGY_COST)

    /** Energía fija de cada día: la base más lo que aporte el poblado. */
    fun baseEnergy(s: GameState): Double = rules.baseDailyEnergy +
        content.buildings.filter { it.stat == Stat.DAILY_ENERGY }.sumOf { it.perLevel * (s.village.levels[it.id] ?: 0) }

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
        val metrics = Metric.entries.associateWith { max(old.metrics[it] ?: 0.0, day.metrics[it] ?: 0.0) }.filterValues { it > 0 }
        val training = content.hero(s.heroId).training

        val earned = Attribute.entries.associateWith { a ->
            content.conversions.filter { it.attribute == a }.sumOf { c ->
                min(metrics[c.metric] ?: 0.0, c.dailyCap) / c.per * c.points
            } * (training[a] ?: 1.0)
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

        val hero = heroFighter(s)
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
        val item = Item(slot, rarity.index, 1 + stage / 2)
        val current = state.gear[slot]
        if (current != null && baseGearPower(current) >= baseGearPower(item)) {
            return state.copy(iron = state.iron + rarity.value.iron)
        }
        val recycled = current?.let { content.rarities[it.rarity].iron } ?: 0
        val next = state.copy(gear = state.gear + (slot to item), iron = state.iron + recycled)
        return if (rarity.index >= 2) next.log(time, EventKind.LOOT, "Nuevo equipo: ${gearName(item)} (${rarity.value.name.lowercase()}).") else next
    }

    private fun forge(state: GameState): GameState {
        var s = state
        val cap = temperCap(s)
        while (true) {
            val open = Slot.entries.filter { it in s.gear && (s.temper[it] ?: 0) < cap }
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
            val result = Combat.fight(hero, hp, monsterFighter(floor), rng)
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

    fun chooseHero(s: GameState, id: String) = s.copy(heroId = content.hero(id).id)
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
        const val REST_GROUP = "descanso"
        private const val KEEP_DAYS = 35L
        private const val MAX_EVENTS = 150
        private val ROUTINE = setOf(EventKind.DEFEAT, EventKind.CAMP, EventKind.DUNGEON, EventKind.MISSION, EventKind.HEALTH)
    }
}
