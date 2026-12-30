package io.github.noafs.rphealth

import kotlinx.coroutines.flow.MutableStateFlow

/** Los códigos se guardan en los ajustes: no se pueden cambiar. */
enum class Theme(val code: String, private val es: String, private val en: String) {
    LIGHT("claro", "Claro", "Light"), DARK("oscuro", "Oscuro", "Dark"), SYSTEM("sistema", "Seguir al sistema", "Follow system"),
    AMOLED("amoled", "AMOLED", "AMOLED"), EINK("tinta", "Tinta electrónica", "E-ink");

    val label get() = tr(es, en)
}

/** Cómo se ve el juego en este teléfono. No va con la partida. */
data class Look(
    val theme: Theme = Theme.DARK,
    val animations: Boolean = true,
    /** El texto, con una letra pensada para leerse bien. Los títulos no cambian. */
    val easyText: Boolean = false,
    /** Los widgets no enseñan cifras: la pantalla de inicio la ve cualquiera. */
    val quietWidgets: Boolean = false,
)

/** Se cambia con [RPHealthApp.show]. */
val chosenLook = MutableStateFlow(Look())
