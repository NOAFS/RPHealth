package io.github.noafs.rphealth.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.RippleConfiguration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.noafs.rphealth.Theme
import io.github.noafs.rphealth.chosenLook
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.noafs.rphealth.R

/** Pocos colores y planos, en la línea de las consolas de 8 bits. Los nombres son del tema oscuro, que fue el primero. */
class Inks(
    val isDark: Boolean,
    /** El fondo de la pantalla, y lo que se lee encima. */
    val ink: Color, val parchment: Color, val muted: Color,
    val card: Color, val cardHigh: Color, val line: Color,
    /** Detrás de los retratos. */
    val backdrop: Color,
    val ochre: Color, val moss: Color, val clay: Color, val sky: Color, val violet: Color,
    /** Lo que se lee sobre un color vivo. */
    val onAccent: Color,
    val isGray: Boolean = false,
)

/** El tema oscuro. Sus colores son también los de lo que brilla de noche, sea cual sea el tema. */
val darkInks = Inks(
    isDark = true, ink = Color(0xFF0C0C18), parchment = Color(0xFFF8F0D8), muted = Color(0xFFB4B8D0),
    card = Color(0xFF181830), cardHigh = Color(0xFF2C2C58), line = Color(0xFF6068A8), backdrop = Color(0xFF6878B8),
    ochre = Color(0xFFF8B800), moss = Color(0xFF70D048), clay = Color(0xFFF87858), sky = Color(0xFF58C0F8), violet = Color(0xFFD898F8),
    onAccent = Color(0xFF0C0C18),
)

/** Negro de verdad, para que esos píxeles se apaguen. */
private val amoledInks = Inks(
    isDark = true, ink = Color.Black, parchment = Color(0xFFF8F0D8), muted = Color(0xFFB4B8D0),
    card = Color.Black, cardHigh = Color(0xFF242448), line = Color(0xFF505890), backdrop = Color(0xFF586498),
    ochre = Color(0xFFF8B800), moss = Color(0xFF70D048), clay = Color(0xFFF87858), sky = Color(0xFF58C0F8), violet = Color(0xFFD898F8),
    onAccent = Color.Black,
)

private val lightInks = Inks(
    isDark = false, ink = Color(0xFFF0E8D0), parchment = Color(0xFF20203C), muted = Color(0xFF50546C),
    card = Color(0xFFFCF8EC), cardHigh = Color(0xFFE4DAB8), line = Color(0xFF8C80A0), backdrop = Color(0xFFA8B8E8),
    ochre = Color(0xFF8C4C00), moss = Color(0xFF2C6C10), clay = Color(0xFFB02C18), sky = Color(0xFF1058A0), violet = Color(0xFF7828A8),
    onAccent = Color(0xFFFCF8EC),
)

/** Solo blanco, negro y dos grises, que es lo que esas pantallas enseñan limpio. */
private val einkInks = Inks(
    isDark = false, ink = Color.White, parchment = Color.Black, muted = Color(0xFF333333),
    card = Color.White, cardHigh = Color(0xFFDDDDDD), line = Color.Black, backdrop = Color(0xFFDDDDDD),
    ochre = Color.Black, moss = Color.Black, clay = Color.Black, sky = Color(0xFF333333), violet = Color.Black,
    onAccent = Color.White, isGray = true,
)

fun inksFor(theme: Theme, systemDark: Boolean) = when (theme) {
    Theme.LIGHT -> lightInks
    Theme.DARK -> darkInks
    Theme.SYSTEM -> if (systemDark) darkInks else lightInks
    Theme.AMOLED -> amoledInks
    Theme.EINK -> einkInks
}

/** Los colores del tema de ahora. Quien los lee se redibuja al cambiarlo. */
object Palette {
    var inks by mutableStateOf(darkInks)
        private set

    fun use(theme: Theme, systemDark: Boolean) { inksFor(theme, systemDark).let { if (it !== inks) inks = it } }

    val isDark get() = inks.isDark
    val isGray get() = inks.isGray
    val ink get() = inks.ink
    val parchment get() = inks.parchment
    val muted get() = inks.muted
    val card get() = inks.card
    val cardHigh get() = inks.cardHigh
    val line get() = inks.line
    val backdrop get() = inks.backdrop
    val ochre get() = inks.ochre
    val moss get() = inks.moss
    val clay get() = inks.clay
    val sky get() = inks.sky
    val violet get() = inks.violet
    val onAccent get() = inks.onAccent
}

private fun colors() = (if (Palette.isDark) darkColorScheme() else lightColorScheme()).copy(
    primary = Palette.ochre, onPrimary = Palette.onAccent,
    secondary = Palette.moss, onSecondary = Palette.onAccent,
    secondaryContainer = Palette.cardHigh, onSecondaryContainer = Palette.parchment,
    background = Palette.ink, onBackground = Palette.parchment,
    surface = Palette.ink, onSurface = Palette.parchment, onSurfaceVariant = Palette.muted,
    surfaceVariant = Palette.cardHigh, surfaceContainer = Palette.card, surfaceContainerHigh = Palette.card,
    surfaceContainerHighest = Palette.cardHigh,
    outline = Palette.line, outlineVariant = Palette.cardHigh, error = Palette.clay, onError = Palette.onAccent,
)

/** Titulares con la letra de las recreativas; el resto, con otra de píxeles más estrecha que se lee bien en pequeño. */
private val arcade = FontFamily(Font(R.font.press_start_2p))
private val terminal = FontFamily(Font(R.font.vt323))
/** La que se elige en Ajustes para leer mejor. Es más ancha, así que va a [EASY_SCALE] y ocupa parecido. */
private val easy = FontFamily(Font(R.font.atkinson_hyperlegible))
const val EASY_SCALE = 0.8f
private fun typeWith(isEasy: Boolean): Typography {
    fun text(size: Int, line: Int) = TextStyle(fontFamily = if (isEasy) easy else terminal, fontSize = (if (isEasy) size * EASY_SCALE else size.toFloat()).sp, lineHeight = line.sp)
    return Typography(
        headlineSmall = TextStyle(fontFamily = arcade, fontSize = 17.sp, lineHeight = 26.sp),
        titleMedium = TextStyle(fontFamily = arcade, fontSize = 12.sp, lineHeight = 19.sp),
        bodyLarge = text(20, 23), bodyMedium = text(20, 23), bodySmall = text(18, 20),
        labelLarge = text(20, 22), labelMedium = text(17, 18), labelSmall = text(16, 17),
        displaySmall = TextStyle(fontFamily = arcade, fontSize = 26.sp, lineHeight = 36.sp),
    )
}
private val type = typeWith(isEasy = false)
private val easyType = typeWith(isEasy = true)
private val shapes = Shapes(pixelCorners, pixelCorners, pixelCorners, pixelCorners, pixelCorners)

/** false si la persona ha quitado las animaciones: todo se dibuja quieto. */
val LocalAnimations = staticCompositionLocalOf { true }

/** El ruido de tocar algo. */
val LocalTap = staticCompositionLocalOf { {} }

@Composable
fun tapped(onClick: () -> Unit): () -> Unit { val tap = LocalTap.current; return { tap(); onClick() } }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RPHealthTheme(content: @Composable () -> Unit) {
    val look by chosenLook.collectAsStateWithLifecycle()
    Palette.use(look.theme, isSystemInDarkTheme())
    MaterialTheme(colorScheme = colors(), typography = if (look.easyText) easyType else type, shapes = shapes) {
        // Sin animaciones tampoco sale la onda al tocar.
        CompositionLocalProvider(
            LocalAnimations provides look.animations,
            LocalRippleConfiguration provides if (look.animations) RippleConfiguration() else null,
            content = content,
        )
    }
}

/** En tinta electrónica los dibujos van en grises, algo más contrastados para que no se empasten. */
fun Modifier.inked(): Modifier = drawWithContent {
    if (!Palette.isGray) return@drawWithContent drawContent()
    val canvas = drawContext.canvas
    canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { colorFilter = grays })
    drawContent()
    canvas.restore()
}

val grays = ColorFilter.colorMatrix(
    ColorMatrix().apply {
        setToSaturation(0f)
        val contrast = 1.35f
        for (row in 0..2) {
            for (column in 0..2) this[row, column] *= contrast
            this[row, 4] = 128 * (1 - contrast) + 16
        }
    },
)

@Composable
fun Card(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth().border(2.dp, Palette.line, pixelCorners), shape = pixelCorners, color = Palette.card) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, color = Palette.ochre)
            content()
        }
    }
}

/** Acción secundaria alineada con el texto de la tarjeta. */
@Composable
fun LinkButton(text: String, onClick: () -> Unit) =
    TextButton(tapped(onClick), contentPadding = PaddingValues(vertical = 8.dp)) { Text(text) }

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Un rótulo en un sitio que no puede crecer: con la letra del sistema muy grande, se encoge hasta que cabe. */
@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, lines: Int = 1) {
    // Las líneas se juntan a la vez que encoge la letra.
    val style = MaterialTheme.typography.labelMedium.let { it.copy(lineHeight = (it.lineHeight.value / it.fontSize.value).em) }
    Text(
        text, modifier, color, TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
        style = style, textAlign = TextAlign.Center, maxLines = lines, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun Body(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = MaterialTheme.typography.bodyMedium)

@Composable
fun Bar(label: String, value: String, fraction: Double, color: Color, note: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Body(label)
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
        BlockBar(fraction.coerceIn(0.0, 1.0).toFloat(), color)
        if (note != null) Muted(note)
    }
}
