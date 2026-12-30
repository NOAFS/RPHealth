package io.github.noafs.rphealth.core

import kotlin.math.max
import kotlin.math.min
import kotlinx.serialization.Serializable

/** Una lectura de un libro tal como la cuenta la fuente. Releerlo es otra lectura, con otro [id]. */
data class BookRead(
    val id: String,
    val bookId: String,
    val title: String,
    /** Páginas del libro, o 0 si no se saben. */
    val pages: Int,
    val read: Double,
    val startedOn: String? = null,
    val finishedOn: String? = null,
    /** Se está leyendo ahora mismo. */
    val isReading: Boolean = false,
)

/** Qué hace un hechizo al lanzarse. value es su fuerza. */
@Serializable
enum class SpellEffect {
    /** Daño de value veces el ataque que ignora la defensa. */
    BOLT,

    /** Recupera value de la vida máxima. */
    HEAL,

    /** El siguiente golpe del enemigo hace value menos. */
    SHIELD,

    /** El enemigo pega value menos hasta el final del combate. */
    WEAKEN,
}

/** Se aprenden por orden, uno con cada libro. */
@Serializable
data class Spell(
    val id: String, val name: String, val effect: SpellEffect, val value: Double,
    /** Lo que cura además, y si el golpe de ese turno es un crítico seguro. */
    val heal: Double = 0.0, val crit: Boolean = false,
)

/**
 * Un libro terminado. Enseña su hechizo o, si tiene [technique], una técnica de ese personaje: se puede cambiar cuando se quiera.
 * Sin [spell], el hechizo es propio y lleva el nombre del libro.
 */
@Serializable
data class BookSpell(
    val bookId: String, val title: String, val on: String, val effect: SpellEffect, val value: Double, val spell: String? = null, val technique: String? = null,
    /** Lo apuntó la persona, así que puede borrarlo. */
    val byHand: Boolean = false,
)

/** Un libro a medias. */
@Serializable
data class OpenBook(val title: String, val read: Double, val pages: Int)

/** Lo que el juego recuerda de la lectura. */
@Serializable
data class Library(
    /** Día en que se conectó la fuente. Lo leído antes no cuenta. null si no hay ninguna conectada. */
    val since: String? = null,
    val lastDay: String? = null,
    /** Páginas ya vistas de cada lectura. */
    val seen: Map<String, Double> = emptyMap(),
    val pages: Double = 0.0,
    val books: List<BookSpell> = emptyList(),
    /** Lo que se está leyendo, según la fuente. */
    val open: List<OpenBook> = emptyList(),
    /** Páginas apuntadas con etiquetas que aún no llegan a un libro. */
    val loose: Double = 0.0,
    /** Hechizos elegidos a mano. Los huecos que falten los llena el héroe. */
    val chosen: List<String> = emptyList(),
    /** La persona apunta sus libros a mano. */
    val byHand: Boolean = false,
)

/** Lo que se aprende leyendo: hechizos, que usa cualquier héroe, y técnicas, que son de cada uno. */
class Spells(private val content: Content) {
    private val rules = content.rules

    /** Lo que deja un libro terminado. Mientras nadie diga otra cosa, lo que más ayude al personaje. */
    fun fromBook(s: GameState, b: BookRead, on: String): BookSpell {
        val technique = if (prefersTechnique(s)) content.hero(s.heroId).id else null
        next(s)?.let { return BookSpell(b.bookId, b.title, on, it.effect, it.value, it.id, technique) }
        val effect = SpellEffect.entries[Math.floorMod(b.bookId.hashCode(), SpellEffect.entries.size)]
        val size = min(1.0, b.pages / rules.bookSpellFullPages)
        return BookSpell(b.bookId, b.title, on, effect, rules.bookSpells.getValue(effect) * (1 + size) / 2, technique = technique)
    }

    /** Los magos sacan más de los hechizos, que lanzan a cada paso. Los demás, de sus técnicas hasta saberlas todas. */
    private fun prefersTechnique(s: GameState): Boolean {
        val hero = content.hero(s.heroId)
        return if (content.resource(hero).casts) next(s) == null else techniqueBooks(s) < hero.techniques.size
    }

    /** Cuántos libros se han dedicado a las técnicas del personaje. */
    fun techniqueBooks(s: GameState): Int = content.hero(s.heroId).id.let { id -> s.library.books.count { it.technique == id } }

    /** Las técnicas que sabe su personaje. Cuando las sabe todas, cada libro de más las mejora. */
    fun techniques(s: GameState): List<Spell> {
        val hero = content.hero(s.heroId)
        val books = techniqueBooks(s)
        val rank = 1 + rules.techniqueRank * max(0, books - hero.techniques.size)
        return hero.techniques.take(books).map { it.copy(value = if (it.effect == SpellEffect.BOLT) it.value * rank else min(MOST, it.value * rank)) }
    }

    /** Los comunes que ya se saben y los propios de cada libro. */
    fun known(s: GameState): List<Spell> {
        val common = s.library.books.filter { it.technique == null }.mapNotNull { it.spell }.toSet()
        return content.spells.filter { it.id in common } +
            s.library.books.filter { it.spell == null && it.technique == null }.map { Spell(BOOK + it.bookId, content.language("Eco de «${it.title}»", "Echo of “${it.title}”"), it.effect, it.value) }
    }

    /** El hechizo del próximo libro, o null si ya no quedan comunes. */
    fun next(s: GameState): Spell? = s.library.books.mapNotNull { it.spell }.toSet().let { taken -> content.spells.firstOrNull { it.id !in taken } }

    /** El libro del que salió un hechizo. */
    fun source(s: GameState, spell: Spell): BookSpell? = s.library.books.firstOrNull { it.spell == spell.id }

    fun slots(s: GameState): Int = min(rules.maxSpellSlots, rules.spellSlots + known(s).size / rules.booksPerSpellSlot)

    /** El nombre de algo lanzado en combate, venga de donde venga. */
    fun name(s: GameState, id: String): String? = (content.spells + known(s) + content.heroes.flatMap { it.techniques + it.skill }).firstOrNull { it.id == id }?.name
        ?: content.heroes.flatMap { it.moves + it.forms + it.rare }.firstOrNull { it.id == id }?.name

    /** Los que van al combate: primero lo elegido y después el más fuerte de cada clase. */
    fun active(s: GameState): List<Spell> {
        val known = known(s)
        val slots = slots(s)
        val chosen = s.library.chosen.mapNotNull { id -> known.firstOrNull { it.id == id } }.take(slots)
        val best = (known - chosen.toSet()).sortedByDescending(::strength)
        val varied = best.distinctBy { it.effect }.filter { b -> chosen.none { it.effect == b.effect } }
        return (chosen + varied + (best - varied.toSet())).take(slots)
    }

    /** Fuerza comparable entre clases: 1 es lo que da el libro más largo. */
    private fun strength(spell: Spell) = spell.value / rules.bookSpells.getValue(spell.effect)

    private companion object {
        const val BOOK = "libro-"

        /** Ninguna cura ni escudo pasa de aquí. */
        const val MOST = 0.85
    }
}
