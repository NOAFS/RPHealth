package io.github.noafs.andanza.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Palette {
    val ink = Color(0xFF171B26)
    val card = Color(0xFF222838)
    val cardHigh = Color(0xFF2F374B)
    val parchment = Color(0xFFF1E7D3)
    val muted = Color(0xFFB3AFA6)
    val ochre = Color(0xFFE2A33C)
    val moss = Color(0xFF8DB86A)
    val clay = Color(0xFFDB7B58)
    val sky = Color(0xFF7FB2C4)
}

private val colors = darkColorScheme(
    primary = Palette.ochre, onPrimary = Palette.ink,
    secondary = Palette.moss, onSecondary = Palette.ink,
    secondaryContainer = Palette.cardHigh, onSecondaryContainer = Palette.parchment,
    background = Palette.ink, onBackground = Palette.parchment,
    surface = Palette.ink, onSurface = Palette.parchment, onSurfaceVariant = Palette.muted,
    surfaceVariant = Palette.cardHigh, surfaceContainer = Palette.card, surfaceContainerHigh = Palette.card,
    surfaceContainerHighest = Palette.cardHigh,
    outline = Color(0xFF6B7186), outlineVariant = Palette.cardHigh, error = Palette.clay, onError = Palette.ink,
)

private val serif = FontFamily.Serif
private val type = Typography().let {
    it.copy(
        headlineSmall = TextStyle(fontFamily = serif, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
        titleMedium = TextStyle(fontFamily = serif, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp),
        bodyMedium = it.bodyMedium.copy(fontSize = 15.sp, lineHeight = 21.sp),
        bodySmall = it.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
    )
}

@Composable
fun AndanzaTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = colors, typography = type, content = content)

@Composable
fun Card(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = Palette.card) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium)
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
            Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0.0, 1.0).toFloat() },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = color, trackColor = Palette.cardHigh, strokeCap = StrokeCap.Butt, gapSize = 0.dp, drawStopIndicator = {},
        )
        if (note != null) Muted(note)
    }
}
