package io.github.noafs.rphealth.core

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

/** Lo que un objeto trae de más o de menos. No se sabe hasta identificarlo. */
@Serializable
enum class Aura(private val es: String, private val en: String) {
    NORMAL("normal", "normal"), BLESSED("con bendición", "blessed"), CURSED("con maldición", "cursed");

    fun label(t: Language) = t(es, en)
}

/** Qué hace un objeto maldito mientras no se va la maldición. No quita nada de lo ganado ni para el juego. */
enum class Curse(private val es: String, private val en: String, private val textEs: String, private val textEn: String) {
    BLEED("Sed de sangre", "Bloodthirst", "Pierde un 2 % de la vida en cada turno.", "Loses 2% of health every turn."),
    WITHER("Marchitez", "Withering", "Todo lo que cura, cura la mitad.", "All healing works by half."),
    HEAVY("Peso muerto", "Dead weight", "Cada combate gasta la mitad más de energía.", "Every fight uses half as much energy again."),
    GREED("Avaricia", "Greed", "Se queda con la mitad del oro.", "Keeps half of the gold."),
    CLUMSY("Torpeza", "Clumsiness", "Sus habilidades cuestan más de la mitad más.", "Skills cost over half as much again."),
    BRITTLE("Piel de cristal", "Glass skin", "Recibe un 20 % más de daño.", "Takes 20% more damage.");

    fun label(t: Language) = t(es, en)
    fun text(t: Language) = t(textEs, textEn)
}

/** El trabajo de identificar: cuánto lleva con el primero de la lista y cuánta práctica tiene. */
@Serializable
data class Appraisal(val work: Double = 0.0, val practice: Double = 0.0)

/** Objetos sin identificar. Todo ocurre solo, combate a combate; aquí están las cuentas. */
class Relics(private val content: Content, private val stats: Stats) {
    private val rules = content.rules

    fun skill(s: GameState): Int = 1 + floor(sqrt(s.appraisal.practice / 3)).toInt()

    /** Tandas de diez minutos que pide un objeto. */
    fun workFor(item: Item): Double = rules.appraisalWork[item.rarity]

    /** Trabajo que hace en una tanda. Lo que más ayuda es haber leído; la inteligencia, un poco. Sentado junto al fuego cunde el doble. */
    fun pace(s: GameState): Double {
        val lore = rules.appraisalPace + rules.appraisalPerBook * s.library.books.size + rules.appraisalPerSkill * (skill(s) - 1)
        return lore * (1 + 0.01 * stats.of(s, Attribute.INTELIGENCIA)) * if (s.status == HeroStatus.FIGHTING) 1.0 else 2.0
    }

    fun progress(s: GameState): Double = s.unknown.firstOrNull()?.let { (s.appraisal.work / workFor(it)).coerceIn(0.0, 1.0) } ?: 0.0

    /** Siempre la misma para el mismo objeto. */
    fun curse(item: Item): Curse? = if (item.aura != Aura.CURSED) null else Curse.entries[(item.level + item.rarity * 2 + item.slot.ordinal) % Curse.entries.size]

    fun curses(s: GameState): Set<Curse> = (s.gear.values + s.weapons.values).mapNotNull(::curse).toSet()

    /** La que más estorba y, entre iguales, la que menos le queda. */
    fun worst(cursed: List<Item>): Item = cursed.minWith(compareBy<Item> { WORST.indexOf(curse(it)) }.thenBy { -it.lifted })

    /** Probabilidad de que lo maldito se le pegue al estudiarlo. */
    fun sticks(s: GameState): Double = max(0.05, rules.curseSticks - rules.curseSticksPerSkill * (skill(s) - 1) - rules.curseSticksPerBook * s.library.books.size)

    fun roll(rng: Rng): Aura = rng.nextDouble().let { if (it < rules.cursedChance) Aura.CURSED else if (it < rules.cursedChance + rules.blessedChance) Aura.BLESSED else Aura.NORMAL }

    fun factor(item: Item): Double = when (item.aura) {
        Aura.NORMAL -> 1.0
        Aura.BLESSED -> rules.blessedPower
        Aura.CURSED -> rules.cursedPower
    }

    private companion object { val WORST = listOf(Curse.HEAVY, Curse.BLEED, Curse.BRITTLE, Curse.WITHER, Curse.CLUMSY, Curse.GREED) }
}
