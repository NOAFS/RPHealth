package io.github.noafs.rphealth.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.noafs.rphealth.core.Attribute
import io.github.noafs.rphealth.core.Engine
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.GrowthPoint
import io.github.noafs.rphealth.core.Metric
import io.github.noafs.rphealth.language
import io.github.noafs.rphealth.tr
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor

private enum class Span(private val es: String, private val en: String, val days: Long?) {
    WEEK("Semana", "Week", 7), MONTH("Mes", "Month", 30), ALL("Todo", "All", null);

    val label get() = tr(es, en)
}

/** Los hitos que se enseñan de golpe. */
private const val SHOWN = 12

/** «30 dic». */
private fun shortDay(day: LocalDate): String = DateTimeFormatter.ofPattern(tr("d MMM", "MMM d"), tr("es-ES", "en-US").let(Locale::forLanguageTag)).format(day)

/** Cómo ha ido creciendo el héroe, gracias a qué, y sus hitos. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GrowthScreen(engine: Engine, s: GameState, modifier: Modifier) {
    var span by rememberSaveable { mutableStateOf(Span.MONTH) }
    var isWhole by rememberSaveable(span) { mutableStateOf(false) }
    val start = LocalDate.parse(s.startDate)
    val today = LocalDate.parse(s.lastDate)
    val from = span.days?.let { today.minusDays(it - 1) }?.takeIf { it > start }
    val points = remember(s.days, s.growth, s.xp, s.attributePoints) { engine.evolution.points(s) }

    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Span.entries.forEach { Choice(it.label, it == span) { span = it } } }
        LevelCard(points, from ?: start, today)
        Card(tr("Tus stats y qué las sube", "Your stats and what raises them")) {
            // Cómo estaba al empezar el primer día.
            val before = points.lastOrNull { it.date < (from ?: start) } ?: points.first()
            val now = points.last().growth.trained
            val full = (now.values.max() / 10 + 1) * 10
            Attribute.entries.forEach { a ->
                val metric = engine.content.conversions.first { it.attribute == a }.metric
                StatGrowth(a.label(language), before.growth.trained[a] ?: 0, now.getValue(a), full, metric, engine.evolution.days(s, metric, from), span)
            }
            Muted(tr("La raya marca dónde estabas al empezar. Aquí solo cuenta lo que has entrenado: la ficha suma además los puntos de nivel.", "The line marks where you started. Only your training counts here: the sheet also adds the points from levels."))
        }
        Card(tr("Hitos", "Milestones")) {
            val all = s.chronicle.filter { it.isMilestone && engine.dateOf(it.time) >= (from ?: start) }.sortedByDescending { it.time }
            val shown = if (isWhole) all else all.take(SHOWN)
            shown.forEach { Milestone(shortDay(engine.dateOf(it.time)), it.text) }
            if (shown.size < all.size) LinkButton(tr("Ver los ${all.size}", "See all ${all.size}")) { isWhole = true }
            else if (from == null) Milestone(shortDay(start), tr("${s.heroName} se pone en camino.", "${s.heroName} sets out."))
            else if (all.isEmpty()) Muted(tr("Ninguno en estos días.", "None in these days."))
        }
    }
}

@Composable
private fun Milestone(day: String, text: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        Muted(day, Modifier.widthIn(min = 56.dp))
        Body(text, Modifier.weight(1f))
    }
}

/** El nivel, en escalones. Los días en que no se apuntó no se dibujan. */
@Composable
private fun LevelCard(points: List<GrowthPoint>, from: LocalDate, to: LocalDate) {
    val length = ChronoUnit.DAYS.between(from, to).toInt() + 1
    // Primero, cómo empezó; después, cómo acabó cada día.
    val values = (-1 until length).map { n -> from.plusDays(n.toLong()).let { day -> points.lastOrNull { it.date <= day } }?.growth?.level }
    val low = values.firstNotNullOf { it }
    val high = values.last() ?: low
    Card(tr("Nivel", "Level")) {
        Body(if (high > low) "$low → $high" else "$high")
        val since = dayText(from.plusDays((values.indexOfFirst { it != null } - 1).coerceAtLeast(0).toLong()))
        val said = tr("Nivel $high. El $since era $low.", "Level $high. On $since it was $low.")
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.End) {
                Muted("$high")
                if (high > low) Muted("$low")
            }
            Canvas(Modifier.weight(1f).heightIn(min = 96.dp).fillMaxHeight().semantics { contentDescription = said }) {
                val px = 4.dp.toPx()
                val thin = 1.dp.toPx()
                val base = size.height - px
                fun y(v: Int) = if (high == low) 0f else floor(base * (high - v) / (high - low))
                fun x(n: Int) = floor(size.width * n / values.size)
                drawRect(Palette.line, Offset(0f, 0f), Size(size.width, thin))
                values.forEachIndexed { n, v ->
                    if (v == null) return@forEachIndexed
                    val left = x(n)
                    val wide = ceil(x(n + 1) - left)
                    drawRect(Palette.cardHigh, Offset(left, y(v)), Size(wide, size.height - y(v)))
                    val before = values.getOrNull(n - 1)
                    if (before != null && before != v) drawRect(Palette.ochre, Offset(left, y(v)), Size(px, y(before) - y(v) + px))
                    drawRect(Palette.ochre, Offset(left, y(v)), Size(wide, px))
                }
                drawRect(Palette.line, Offset(0f, size.height - thin), Size(size.width, thin))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Muted(shortDay(from)); Muted(tr("Hoy", "Today")) }
    }
}

/** Cuánto tiene, cuánto ha subido y los días en que se hizo lo que la sube. */
@Composable
private fun StatGrowth(name: String, before: Int, now: Int, full: Int, metric: Metric, days: Int, span: Span) {
    val color = when (metric) { Metric.EXERCISE_MIN -> Palette.clay; Metric.RUN_MIN -> Palette.sky; else -> Palette.violet }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Body(name)
            Body("$now " + if (now > before) "(+${now - before})" else tr("(igual)", "(same)"))
        }
        Canvas(Modifier.fillMaxWidth().height(20.dp)) {
            val line = 2.dp.toPx()
            val top = 3.dp.toPx()
            val high = size.height - 2 * top
            drawRect(Palette.line, Offset(0f, top), Size(size.width, high))
            drawRect(Palette.ink, Offset(line, top + line), Size(size.width - 2 * line, high - 2 * line))
            val inner = size.width - 2 * line
            drawRect(color, Offset(line, top + line), Size(floor(inner * now / full), high - 2 * line))
            // Con un borde del fondo, para que se vea también sobre la barra.
            val mark = (line + floor(inner * before / full)).coerceIn(line, size.width - 2 * line)
            drawRect(Palette.card, Offset(mark - line, 0f), Size(3 * line, size.height))
            drawRect(Palette.parchment, Offset(mark, 0f), Size(line, size.height))
        }
        Muted(habitText(metric, days, span))
    }
}

/** «Has corrido 5 días». */
private fun habitText(m: Metric, days: Int, span: Span): String {
    val (es, en) = when (m) {
        Metric.EXERCISE_MIN -> "entrenado" to "trained"
        Metric.RUN_MIN -> "corrido" to "gone running"
        else -> "meditado" to "meditated"
    }
    val inTime = when (span) {
        Span.WEEK -> tr("en los últimos 7 días", "in the last 7 days")
        Span.MONTH -> tr("en los últimos 30 días", "in the last 30 days")
        Span.ALL -> tr("desde el principio", "since the start")
    }
    return if (days == 0) tr("No has $es $inTime.", "You haven't $en $inTime.")
    else tr("Has $es $days ${if (days == 1) "día" else "días"} $inTime.", "You have $en on $days ${if (days == 1) "day" else "days"} $inTime.")
}
