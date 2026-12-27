package io.github.noafs.andanza.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Atributos permanentes: solo suben, nunca bajan. */
@Serializable
enum class Attribute(val label: String) {
    VIGOR("Vigor"), FUERZA("Fuerza"), DESTREZA("Destreza"), TEMPLE("Temple")
}

/** Medidas diarias que llegan de los datos de salud. Los minutos y pasos son totales del día. */
@Serializable
enum class Metric { STEPS, FLOORS, CARDIO_MIN, STRENGTH_MIN, CALM_MIN, SLEEP_MIN }

/** Valores sobre los que pueden actuar héroes, familiares, edificios y posturas. */
@Serializable
enum class Stat { HP, ATTACK, DEFENSE, CRIT, DODGE, HEAL, LOOT, GOLD, ENERGY_COST, FORGE_COST, REST, DAILY_ENERGY }

@Serializable
enum class PassiveType {
    /** Con menos de media vida recibe menos daño (value = fracción que se resta). */
    THICK_SKIN,

    /** El primer golpe de cada combate se multiplica por value. */
    FIRST_BLOW,

    /** Una vez por combate, al bajar de un cuarto de vida, recupera value de la vida máxima. */
    SECOND_WIND,

    /** Sin efecto de combate: la pasiva está descrita solo por sus modificadores. */
    MODIFIERS_ONLY,
}

@Serializable
enum class Slot(val label: String) { ARMA("Arma"), ARMADURA("Armadura"), BOTAS("Botas"), AMULETO("Amuleto") }

/** Subida permanente: cada [per] unidades de [metric] dan [points] puntos, hasta [dailyCap] unidades al día. */
@Serializable
data class Conversion(val metric: Metric, val attribute: Attribute, val per: Double, val points: Double, val dailyCap: Double)

/** Mantenimiento: llegar a [full] da [energy]. Dentro de un mismo [group] cuenta solo la mejor medida. */
@Serializable
data class Upkeep(val group: String, val metric: Metric, val full: Double, val energy: Double)

@Serializable
data class Passive(val name: String, val text: String, val type: PassiveType, val value: Double = 0.0)

/** Los modificadores son multiplicadores: 1.2 es un 20 % más. */
@Serializable
data class HeroType(
    val id: String,
    val name: String,
    val text: String,
    val passive: Passive,
    val modifiers: Map<Stat, Double> = emptyMap(),
    val training: Map<Attribute, Double> = emptyMap(),
)

@Serializable
data class Monster(val name: String, val sprite: String, val hp: Double = 1.0, val attack: Double = 1.0, val defense: Double = 1.0)

@Serializable
data class Zone(
    val id: String,
    val name: String,
    val intro: String,
    val outro: String,
    val sky: String,
    val ground: String,
    val monsters: List<Monster>,
    val boss: Monster,
    val familiar: String? = null,
)

/** [perLevel] se suma al multiplicador base (1.0) por cada nivel del familiar. */
@Serializable
data class Familiar(val id: String, val name: String, val text: String, val stat: Stat, val perLevel: Double)

/** [perLevel] se suma por nivel; en DAILY_ENERGY es energía al día, en el resto fracción del multiplicador. */
@Serializable
data class Building(val id: String, val name: String, val text: String, val stat: Stat, val perLevel: Double)

@Serializable
data class Mission(val id: String, val text: String, val metric: Metric, val target: Double, val gold: Int, val iron: Int)

@Serializable
data class Rarity(val name: String, val multiplier: Double, val weight: Double, val iron: Int)

@Serializable
data class Rules(
    val minutesPerFight: Int,
    val stagesPerZone: Int,
    val checkpointEvery: Int,
    val restMinutes: Int,
    val healBetweenFights: Double,
    val energyPerFight: Double,
    val baseDailyEnergy: Double,
    val energyDaysStored: Double,
    val energyDaysBack: Int,
    val initialHistoryDays: Int,
    val maxOfflineDays: Int,
    val attributeCurveBase: Double,
    val attributeCurvePower: Double,
    val monsterHp: Double,
    val monsterAttack: Double,
    val monsterDefense: Double,
    val monsterGrowth: Double,
    val bossHp: Double,
    val bossAttack: Double,
    val temperBonus: Double,
    val dropChance: Double,
    val dungeonMaxFloors: Int,
    val dungeonHeal: Double,
    val buildingCost: Double,
    val buildingMaxLevel: Int,
    val villageFromActivity: Double,
)

@Serializable
data class Content(
    val rules: Rules,
    val conversions: List<Conversion>,
    val upkeep: List<Upkeep>,
    val heroes: List<HeroType>,
    val zones: List<Zone>,
    val familiars: List<Familiar>,
    val buildings: List<Building>,
    val missions: List<Mission>,
    val rarities: List<Rarity>,
    val gearNames: Map<Slot, List<String>>,
) {
    fun hero(id: String) = heroes.firstOrNull { it.id == id } ?: heroes.first()

    companion object {
        /** El contenido del juego vive en content.json para poder cambiarlo sin tocar el motor. */
        val default: Content by lazy {
            val text = Content::class.java.getResourceAsStream("/content.json")!!.use { it.readBytes().decodeToString() }
            Json.decodeFromString(serializer(), text)
        }
    }
}
