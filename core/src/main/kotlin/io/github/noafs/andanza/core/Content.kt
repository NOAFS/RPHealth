package io.github.noafs.andanza.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json

/** Atributos permanentes: solo suben, nunca bajan. */
@Serializable
enum class Attribute(private val es: String, private val en: String) {
    VIGOR("Vigor", "Vigor"), FUERZA("Fuerza", "Strength"), DESTREZA("Destreza", "Dexterity"), TEMPLE("Temple", "Poise");

    fun label(t: Language) = t(es, en)
}

/** Medidas diarias que llegan de los datos de salud. Los minutos y pasos son totales del día. */
@Serializable
enum class Metric {
    STEPS, FLOORS, CARDIO_MIN, STRENGTH_MIN, CALM_MIN, SLEEP_MIN, READING_PAGES,

    /** Las dos siguientes las calcula el motor: cuántas clases de actividad hubo ese día y cuántos días seguidos van. */
    VARIETY, STREAK,
}

/** Valores sobre los que pueden actuar héroes, familiares, edificios y posturas. */
@Serializable
enum class Stat {
    HP, ATTACK, DEFENSE, CRIT, DODGE, HEAL, LOOT, GOLD, ENERGY_COST, FORGE_COST, REST, DAILY_ENERGY, FAMILIAR,

    /** Lo deprisa que se va una maldición. */
    CURSE,

    /** Provisiones que da el huerto cada día. */
    PROVISIONS,

    /** Ver trampas y encontrar secretos. */
    PERCEPTION,
}

/** Talentos con efecto propio en combate. value es su fuerza. */
@Serializable
enum class SpecialType {
    /** Con menos de media vida recibe menos daño (value = fracción que se resta). */
    THICK_SKIN,

    /** El primer golpe de cada combate se multiplica por value. */
    FIRST_BLOW,

    /** Una vez por combate, al bajar de un cuarto de vida, recupera value de la vida máxima. */
    SECOND_WIND,

    /** Pega más cuanta menos vida queda, hasta value más. */
    RAGE,

    /** Cada tres turnos, un golpe extra de value veces el ataque que ignora la defensa. */
    BOLT,

    /** Cada turno, un golpe extra de value veces el ataque. */
    MINION,

    /** Siempre tiene ventaja de estilo. */
    SHAPESHIFT,
}

/** Cada estilo gana al siguiente y el último al primero. */
@Serializable
enum class Style(private val es: String, private val en: String) {
    MELEE("Cuerpo a cuerpo", "Melee"), RANGED("Distancia", "Ranged"), MAGIC("Magia", "Magic");

    fun label(t: Language) = t(es, en)

    fun beats(other: Style) = other.ordinal == (ordinal + 1) % entries.size
}

@Serializable
enum class Slot(private val es: String, private val en: String) {
    ARMA("Arma", "Weapon"), ARMADURA("Armadura", "Armor"), BOTAS("Botas", "Boots"), AMULETO("Amuleto", "Amulet");

    fun label(t: Language) = t(es, en)
}

/** Subida permanente: cada [per] unidades de [metric] dan [points] puntos, hasta [dailyCap] unidades al día. */
@Serializable
data class Conversion(val metric: Metric, val attribute: Attribute, val per: Double, val points: Double, val dailyCap: Double)

/** Mantenimiento: llegar a [full] da [energy]. Dentro de un mismo [group] cuenta solo la mejor medida. */
@Serializable
data class Upkeep(val group: String, val metric: Metric, val full: Double, val energy: Double)

/** Lo que gasta un personaje al pelear, de 0 a [FULL]. Empieza cada combate en [start]. */
@Serializable
data class Resource(
    val id: String,
    val name: String,
    val text: String,
    val start: Double,
    /** Lo que gana cada turno, al acertar un golpe y al recibirlo. */
    val perTurn: Double,
    val perHit: Double,
    val perWound: Double,
    val cost: Double,
    /** Los hechizos aprendidos se lanzan con este recurso, por turno con el propio, en vez de cada tantas rondas. */
    val casts: Boolean = false,
) {
    companion object {
        const val FULL = 100.0
    }
}

/** Un personaje: su aspecto, con qué recurso pelea, en qué lo gasta y en qué zona del mapa empieza. El nombre lo pone la persona. */
@Serializable
data class HeroType(val id: String, val region: String, val text: String, val resource: String, val skill: Spell)

@Serializable
data class Special(val type: SpecialType, val value: Double)

/** Se puede aprender cuando se sabe alguno de [requires]. Los [effects] son fracciones que se suman: 0.06 es un 6 % más. */
@Serializable
data class Talent(
    val id: String,
    val name: String,
    val text: String? = null,
    val requires: List<String> = emptyList(),
    val effects: Map<Stat, Double> = emptyMap(),
    val special: Special? = null,
)

/** Cada [per] unidades de [metric] dan [points] puntos de zona, hasta [dailyCap] unidades al día. */
@Serializable
data class RegionGain(val metric: Metric, val per: Double, val points: Double, val dailyCap: Double)

/** Una zona del mapa de talentos. [gains] se suma a lo que dan todas las zonas; [weapons] va de peor a mejor. */
@Serializable
data class Region(
    val id: String,
    val name: String,
    val text: String,
    val style: Style,
    val trains: String,
    val gains: List<RegionGain>,
    val weapons: List<String>,
    val talents: List<Talent>,
)

@Serializable
data class Monster(val name: String, val sprite: String, val style: Style, val hp: Double = 1.0, val attack: Double = 1.0, val defense: Double = 1.0)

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

/** [perLevel] se suma por nivel; en DAILY_ENERGY y PROVISIONS es cantidad al día, en el resto fracción del multiplicador. */
@Serializable
data class Building(val id: String, val name: String, val text: String, val stat: Stat, val perLevel: Double)

/**
 * Un oficio, que sube con las etiquetas de tareas que se le asignen. Si tiene [metric], lo hecho cuenta como esa medida del día;
 * si tiene [stat], cada nivel suma [perLevel]. [hints] son comienzos de palabra para asignar una etiqueta sin preguntar.
 */
@Serializable
data class Craft(
    val id: String,
    val name: String,
    val text: String,
    val hints: List<String> = emptyList(),
    val metric: Metric? = null,
    val stat: Stat? = null,
    val perLevel: Double = 0.0,
)

/**
 * Alguien que se une al llegar por primera vez a [stage] y pelea al lado del héroe: pega [blow] veces su ataque cada turno,
 * algo más con cada nivel, y suma [perLevel] a [stat]. Va aparte del familiar.
 */
@Serializable
data class Ally(val id: String, val name: String, val text: String, val stage: Int, val blow: Double, val stat: Stat, val perLevel: Double)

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
    val regionCurveBase: Double,
    val regionCurvePower: Double,
    val talentSlots: Int,
    val heroLevelsPerSlot: Int,
    val maxTalentSlots: Int,
    val masteryFrom: Int,
    val mastery: Double,
    val styleAdvantage: Double,
    val hybridFrom: Int,
    val hybridBonus: Double,
    val weaponLevelBase: Int,
    val weaponLevelPerRegion: Int,
    val spellEvery: Int,
    val spellSlots: Int,
    val maxSpellSlots: Int,
    val pagesPerDayCap: Double,
    /** Fuerza del hechizo de un libro largo. Uno muy corto da la mitad. */
    val bookSpells: Map<SpellEffect, Double>,
    val bookSpellFullPages: Double,
    val craftCurveBase: Double,
    val craftCurvePower: Double,
    /** Parte del botín que sale sin identificar. */
    val unknownChance: Double,
    val unknownMax: Int,
    /** Tandas de diez minutos para identificar, según la rareza. */
    val appraisalWork: List<Double>,
    val appraisalPerPage: Double,
    val appraisalPerSleepHour: Double,
    val blessedChance: Double,
    val cursedChance: Double,
    val blessedPower: Double,
    val cursedPower: Double,
    /** Días que tarda en irse una maldición, que baja con cada nivel del altar. Sin altar no se va. */
    val curseDays: Double,
    /** Probabilidad de que lo maldito se le pegue al estudiarlo, y lo que baja con cada nivel de tasación. */
    val curseSticks: Double,
    val curseSticksPerSkill: Double,
    /** Páginas que hacen un grimorio si solo se cuentan por etiquetas, sin saber de qué libro son. */
    val looseBookPages: Double,
    val booksPerSpellSlot: Int,
    /** Energía que da cada provisión, y cuántas caben sin huerto y por cada nivel del huerto. */
    val provisionEnergy: Double,
    val provisionBag: Int,
    val provisionBagPerLevel: Int,
    val trapChance: Double,
    /** Parte de la vida que quita una trampa. Nunca tumba al héroe. */
    val trapDamage: Double,
    val secretChance: Double,
    val allyCurveBase: Double,
    val allyCurvePower: Double,
    val allyBlowPerLevel: Double,
)

@Serializable
data class Content(
    val rules: Rules,
    val conversions: List<Conversion>,
    val upkeep: List<Upkeep>,
    val regionGains: List<RegionGain>,
    val resources: List<Resource>,
    val heroes: List<HeroType>,
    val regions: List<Region>,
    val zones: List<Zone>,
    val familiars: List<Familiar>,
    val buildings: List<Building>,
    val missions: List<Mission>,
    val rarities: List<Rarity>,
    val gearNames: Map<Slot, List<String>>,
    val spells: List<Spell>,
    val crafts: List<Craft>,
    val allies: List<Ally>,
    val traps: List<String>,
    val secrets: List<String>,
    @Transient val language: Language = Language.ES,
) {
    fun hero(id: String) = heroes.firstOrNull { it.id == id } ?: heroes.first()
    fun resource(h: HeroType) = resources.first { it.id == h.resource }

    companion object {
        /** El contenido del juego vive en content.json para poder cambiarlo sin tocar el motor. */
        val default: Content by lazy { Json.decodeFromString(serializer(), Translation.resource("/content.json")) }

        private val english by lazy {
            Json.decodeFromJsonElement(serializer(), Translation.translate(Json.parseToJsonElement(Translation.resource("/content.json")))).copy(language = Language.EN)
        }

        fun of(language: Language): Content = if (language == Language.EN) english else default
    }
}
