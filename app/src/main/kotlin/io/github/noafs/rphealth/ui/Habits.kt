package io.github.noafs.rphealth.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.noafs.rphealth.core.Drawing
import io.github.noafs.rphealth.core.Glances
import io.github.noafs.rphealth.core.Metric
import io.github.noafs.rphealth.tr

val Metric.drawing get() = when (this) {
    Metric.STEPS -> Drawing.STEPS
    Metric.EXERCISE_MIN -> Drawing.EXERCISE
    Metric.RUN_MIN -> Drawing.RUN
    Metric.CALM_MIN -> Drawing.CALM
    Metric.SLEEP_MIN -> Drawing.SLEEP
    Metric.READING_PAGES -> Drawing.READING
}

val Metric.habit get() = when (this) {
    Metric.STEPS -> tr("pasos", "steps")
    Metric.EXERCISE_MIN -> tr("ejercicio", "exercise")
    Metric.RUN_MIN -> tr("carrera", "running")
    Metric.CALM_MIN -> tr("calma", "calm")
    Metric.SLEEP_MIN -> tr("sueño", "sleep")
    Metric.READING_PAGES -> tr("lectura", "reading")
}

/** El color de cada hábito, el mismo en su icono y en las barras. El sueño va en gris porque no sale en ellas. */
fun Inks.of(m: Metric): Color = when (m) {
    Metric.STEPS -> moss
    Metric.EXERCISE_MIN -> clay
    Metric.RUN_MIN -> sky
    Metric.CALM_MIN -> violet
    Metric.SLEEP_MIN -> muted
    Metric.READING_PAGES -> ochre
}

/** En tinta electrónica no hay colores: cada hábito parte sus bloques en más trozos que el anterior. */
fun Inks.pieces(m: Metric): Int = if (isGray) Glances.IN_BARS.indexOf(m) + 1 else 1

/** Qué color es cada cosa en las barras. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BarColors(inks: Inks) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Glances.IN_BARS.forEach { m ->
            val color = inks.of(m)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                SpriteImage(glanceIcons.getValue(m.drawing), Tint(color, color, color), Modifier.size(20.dp))
                if (inks.isGray) Canvas(Modifier.size(28.dp, 6.dp)) {
                    val each = size.width / inks.pieces(m)
                    repeat(inks.pieces(m)) { drawRect(color, Offset(it * each, 0f), Size(each - 1.dp.toPx(), size.height)) }
                }
                Body(m.habit)
            }
        }
    }
}
