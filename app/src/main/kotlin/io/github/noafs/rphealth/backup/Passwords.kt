package io.github.noafs.rphealth.backup

import io.github.noafs.rphealth.core.Language
import java.security.SecureRandom

/** Quien tenga una copia puede probar contraseñas sin límite, así que una corta no protege. El juego propone una de palabras. */
object Passwords {
    const val MIN_LENGTH = 12
    private const val WORDS = 6

    /** Seis palabras de 2048: 66 bits, además de lo que cuesta probar cada una. */
    fun suggest(language: Language): String {
        val words = words(language)
        val random = SecureRandom()
        return List(WORDS) { words[random.nextInt(words.size)] }.joinToString(" ")
    }

    fun isAcceptable(password: String): Boolean = password.trim().let { it.length >= MIN_LENGTH && it.toSet().size >= 6 }

    private fun words(language: Language): List<String> =
        Passwords::class.java.getResourceAsStream("/io/github/noafs/rphealth/backup/words-${language.code}.txt")!!.bufferedReader().use { it.readLines() }
}
