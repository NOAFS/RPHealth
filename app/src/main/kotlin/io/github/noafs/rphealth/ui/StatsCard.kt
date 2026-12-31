package io.github.noafs.rphealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.noafs.rphealth.GameViewModel
import io.github.noafs.rphealth.core.Attribute
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.language
import io.github.noafs.rphealth.tr

/** Las tres stats: lo entrenado y los puntos de nivel, que se reparten solos o como diga la persona. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsCard(model: GameViewModel, s: GameState) {
    val stats = model.engine.stats
    val main = stats.calling(s).main
    val (first, second) = Attribute.entries.filter { it != main }
    val all = stats.toShare(s)
    var isEditing by rememberSaveable(s.heroId) { mutableStateOf(false) }
    // Mientras se edita, lo puesto en las dos que no son de su clase. Hasta «Listo» no cuenta.
    var one by rememberSaveable(s.heroId) { mutableIntStateOf(0) }
    var two by rememberSaveable(s.heroId) { mutableIntStateOf(0) }
    val points = if (isEditing) mapOf(first to one, second to two, main to all - one - two) else stats.points(s)
    val trained = Attribute.entries.associateWith { stats.trained(s.attributePoints[it] ?: 0.0) }
    val most = maxOf(1, Attribute.entries.maxOf { trained.getValue(it) + (points[it] ?: 0) })
    Card("Stats") {
        Muted(tr("Nivel ${all + 1}", "Level ${all + 1}"))
        Attribute.entries.forEach { a ->
            val given = points[a] ?: 0
            val name = a.label(language)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Body(name, Modifier.weight(1f))
                    Text(number(trained.getValue(a) + given), style = MaterialTheme.typography.titleMedium)
                    if (isEditing && a == main) Muted(tr("el resto", "the rest"))
                    if (isEditing && a != main) {
                        fun move(by: Int) { if (a == first) one += by else two += by }
                        FilledTonalIconButton({ move(-1) }, Modifier.semantics { contentDescription = tr("Quitar un punto de $name", "Take a point from $name") }, enabled = given > 0, shape = pixelCorners) { Text("−") }
                        FilledTonalIconButton({ move(1) }, Modifier.semantics { contentDescription = tr("Poner un punto en $name", "Put a point in $name") }, enabled = points.getValue(main) > 0, shape = pixelCorners) { Text("+") }
                    }
                }
                Box(Modifier.fillMaxWidth().height(10.dp).background(Palette.cardHigh)) {
                    Box(Modifier.fillMaxWidth((trained.getValue(a) + given) / most.toFloat()).fillMaxHeight().background(Palette.ochre))
                    Box(Modifier.fillMaxWidth(trained.getValue(a) / most.toFloat()).fillMaxHeight().background(Palette.moss))
                }
                Muted(tr("${trained.getValue(a)} por ${by(a)}", "${trained.getValue(a)} from ${by(a)}") + if (given > 0) tr(" + $given por nivel", " + $given from levels") else "")
            }
        }
        Text(buildAnnotatedString {
            withStyle(SpanStyle(Palette.moss)) { append("■") }
            append(tr(" Lo que entrenas  ", " What you train  "))
            withStyle(SpanStyle(Palette.ochre)) { append("■") }
            append(tr(" Lo que dan los niveles", " What levels give"))
        }, style = MaterialTheme.typography.bodySmall, color = Palette.muted)
        Muted(tr("La Fuerza da algo de defensa. La Agilidad, críticos, esquiva y percepción. La Inteligencia cura mejor y ayuda a identificar.", "Strength adds some defense. Agility, critical hits, dodge and perception. Intelligence heals better and helps to identify."))
        Box(Modifier.fillMaxWidth().background(Palette.cardHigh, pixelCorners).padding(12.dp)) {
            Text(
                if (isEditing) buildAnnotatedString { append(tr("Mueve tus puntos de nivel. Lo que no pongas en ${first.label(language)} o ${second.label(language)} se queda en ${main.label(language)}, la stat de tu clase.", "Move your level points. Whatever you don't put in ${first.label(language)} or ${second.label(language)} stays in ${main.label(language)}, your class stat.")) }
                else if (s.given.isNotEmpty()) lead(tr("Este es tu reparto.", "This is your split."), tr(" Los próximos puntos lo seguirán solos.", " The next points will follow it on their own."))
                else lead(tr("Tus puntos de nivel se reparten solos.", "Your level points are shared out for you."), tr(" Puedes editarlos a tu gusto.", " You can edit them to your liking.")),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isEditing) MainButton(tr("Listo", "Done")) {
                val chosen = mapOf(first to one, second to two)
                model.manage { this.stats.share(it, chosen) }
                isEditing = false
            } else {
                SideButton(tr("Editar", "Edit"), enabled = all > 0) { one = points[first] ?: 0; two = points[second] ?: 0; isEditing = true }
                if (s.given.isNotEmpty()) SideButton(tr("Volver a automático", "Back to automatic")) { model.manage { this.stats.shareAlone(it) } }
            }
        }
    }
}

private fun lead(strong: String, rest: String) = buildAnnotatedString {
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(strong) }
    append(rest)
}

private fun by(a: Attribute) = when (a) {
    Attribute.FUERZA -> tr("ejercicio", "exercise")
    Attribute.AGILIDAD -> tr("correr", "running")
    Attribute.INTELIGENCIA -> tr("meditar", "meditating")
}
