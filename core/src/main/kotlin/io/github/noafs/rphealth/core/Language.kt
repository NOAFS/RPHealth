package io.github.noafs.rphealth.core

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.floor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Los idiomas del juego. Cada texto se escribe en los dos a la vez: `t("Camino", "Road")`. */
enum class Language(val code: String, val label: String) {
    ES("es", "Español"), EN("en", "English");

    operator fun invoke(es: String, en: String) = if (this == ES) es else en

    /** Sin decimales y con los miles separados. */
    fun number(v: Number): String = NumberFormat.getIntegerInstance(Locale.forLanguageTag(this("es-ES", "en-US"))).format(floor(v.toDouble()))

    companion object {
        fun of(code: String?): Language? = entries.firstOrNull { it.code == code }
    }
}

/** Traduce content.json con content-en.json, que lleva cada texto en español y el suyo en inglés. */
internal object Translation {
    /** Lo que se lee en pantalla. Todo lo demás son identificadores y números. */
    private val TEXTS = setOf("name", "heroine", "text", "later", "intro", "outro", "captain", "weapons", "gearNames", "armorNames", "traps", "secrets")

    val english: Map<String, String> by lazy { Json.decodeFromString(resource("/content-en.json")) }

    fun resource(name: String): String = Content::class.java.getResourceAsStream(name)!!.use { it.readBytes().decodeToString() }

    fun translate(e: JsonElement, isText: Boolean = false): JsonElement = when (e) {
        is JsonObject -> JsonObject(e.mapValues { (key, value) -> translate(value, isText || key in TEXTS) })
        is JsonArray -> JsonArray(e.map { translate(it, isText) })
        is JsonPrimitive -> if (isText && e.isString) JsonPrimitive(english[e.content] ?: e.content) else e
    }

    /** Todos los textos de content.json, para comprobar que no falta ninguno. */
    fun texts(e: JsonElement, isText: Boolean = false): List<String> = when (e) {
        is JsonObject -> e.flatMap { (key, value) -> texts(value, isText || key in TEXTS) }
        is JsonArray -> e.flatMap { texts(it, isText) }
        is JsonPrimitive -> if (isText && e.isString) listOf(e.content) else emptyList()
    }
}
