package io.github.noafs.rphealth

import io.github.noafs.rphealth.core.Language
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow

/** El idioma que eligió la persona, o null si aún no se le ha preguntado. Se cambia con [RPHealthApp.speak], y GameApp lo redibuja todo. */
val chosenLanguage = MutableStateFlow<Language?>(null)

/** Mientras no se elija, el que más se parezca al del teléfono. */
val language: Language
    get() = chosenLanguage.value ?: if (Locale.getDefault().language in setOf("es", "ca", "gl", "eu")) Language.ES else Language.EN

/** Un texto en el idioma de ahora. */
fun tr(es: String, en: String): String = language(es, en)
