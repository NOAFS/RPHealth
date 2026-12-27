package io.github.noafs.andanza.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.noafs.andanza.R

/** Pocos colores y planos, en la línea de las consolas de 8 bits. */
object Palette {
    val ink = Color(0xFF0C0C18)
    val card = Color(0xFF181830)
    val cardHigh = Color(0xFF2C2C58)
    val backdrop = Color(0xFF6878B8)
    val line = Color(0xFF6068A8)
    val parchment = Color(0xFFF8F0D8)
    val muted = Color(0xFFB4B8D0)
    val ochre = Color(0xFFF8B800)
    val moss = Color(0xFF70D048)
    val clay = Color(0xFFF87858)
    val sky = Color(0xFF58C0F8)
}

private val colors = darkColorScheme(
    primary = Palette.ochre, onPrimary = Palette.ink,
    secondary = Palette.moss, onSecondary = Palette.ink,
    secondaryContainer = Palette.cardHigh, onSecondaryContainer = Palette.parchment,
    background = Palette.ink, onBackground = Palette.parchment,
    surface = Palette.ink, onSurface = Palette.parchment, onSurfaceVariant = Palette.muted,
    surfaceVariant = Palette.cardHigh, surfaceContainer = Palette.card, surfaceContainerHigh = Palette.card,
    surfaceContainerHighest = Palette.cardHigh,
    outline = Palette.line, outlineVariant = Palette.cardHigh, error = Palette.clay, onError = Palette.ink,
)

/** Titulares con la letra de las recreativas; el resto, con otra de píxeles más estrecha que se lee bien en pequeño. */
private val arcade = FontFamily(Font(R.font.press_start_2p))
private val terminal = FontFamily(Font(R.font.vt323))
private fun text(size: Int, line: Int) = TextStyle(fontFamily = terminal, fontSize = size.sp, lineHeight = line.sp)
private val type = Typography(
    headlineSmall = TextStyle(fontFamily = arcade, fontSize = 17.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = arcade, fontSize = 12.sp, lineHeight = 19.sp),
    bodyLarge = text(20, 23), bodyMedium = text(20, 23), bodySmall = text(18, 20),
    labelLarge = text(20, 22), labelMedium = text(17, 18), labelSmall = text(16, 17),
    displaySmall = TextStyle(fontFamily = arcade, fontSize = 26.sp, lineHeight = 36.sp),
)
private val shapes = Shapes(pixelCorners, pixelCorners, pixelCorners, pixelCorners, pixelCorners)

@Composable
fun AndanzaTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = colors, typography = type, shapes = shapes, content = content)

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
    TextButton(onClick, contentPadding = PaddingValues(vertical = 8.dp)) { Text(text) }

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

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
