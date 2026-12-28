package io.github.noafs.andanza.core

import kotlin.math.floor
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

/** Lo que un objeto trae de más o de menos. No se sabe hasta identificarlo. */
@Serializable
enum class Aura(private val es: String, private val en: String) {
    NORMAL("normal", "normal"), BLESSED("bendito", "blessed"), CURSED("maldito", "cursed");

    fun label(t: Language) = t(es, en)
}

/** El trabajo de identificar: cuánto lleva con el primero de la lista y cuánta práctica tiene. */
@Serializable
data class Appraisal(val work: Double = 0.0, val practice: Double = 0.0)

/** Objetos sin identificar. Todo ocurre solo, combate a combate; aquí están las cuentas. */
class Relics(private val content: Content) {
    private val rules = content.rules

    fun skill(s: GameState): Int = 1 + floor(sqrt(s.appraisal.practice / 3)).toInt()

    /** Tandas de diez minutos que pide un objeto. */
    fun workFor(item: Item): Double = rules.appraisalWork[item.rarity]

    /** Trabajo que hace en una tanda. Sentado junto al fuego cunde más. */
    fun pace(s: GameState): Double = (1 + 0.08 * (skill(s) - 1)) * if (s.status == HeroStatus.FIGHTING) 1.0 else 2.0

    fun progress(s: GameState): Double = s.unknown.firstOrNull()?.let { (s.appraisal.work / workFor(it)).coerceIn(0.0, 1.0) } ?: 0.0

    fun roll(rng: Rng): Aura = rng.nextDouble().let { if (it < rules.cursedChance) Aura.CURSED else if (it < rules.cursedChance + rules.blessedChance) Aura.BLESSED else Aura.NORMAL }

    fun factor(item: Item): Double = when (item.aura) {
        Aura.NORMAL -> 1.0
        Aura.BLESSED -> rules.blessedPower
        Aura.CURSED -> rules.cursedPower
    }
}
