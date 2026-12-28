package io.github.noafs.andanza.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.noafs.andanza.GameViewModel
import io.github.noafs.andanza.core.Aura
import io.github.noafs.andanza.core.DayTasks
import io.github.noafs.andanza.core.Engine
import io.github.noafs.andanza.core.GameState
import io.github.noafs.andanza.core.Item
import io.github.noafs.andanza.core.Metric
import io.github.noafs.andanza.core.Stat
import io.github.noafs.andanza.core.TaskTag
import kotlin.math.ceil

val rarityColors = listOf(Palette.parchment, Palette.moss, Palette.sky, Color(0xFFD898F8), Palette.ochre)
private val strangeTint = Tint(Color(0xFF8890B8), Color(0xFF505880), Color(0xFFC0C8E8))

@Composable
fun ItemIcon(item: Item, known: Boolean = true) {
    val color = rarityColors[item.rarity]
    SpriteImage(itemSprites.getValue(item.slot), if (known) Tint(color, lerp(color, Color.Black, 0.4f), Palette.parchment) else strangeTint, Modifier.size(36.dp))
}

/** «bendito», o cuánto le queda a la maldición. */
@Composable
fun AuraNote(engine: Engine, s: GameState, item: Item) {
    when (item.aura) {
        Aura.NORMAL -> Unit
        Aura.BLESSED -> Text("Bendito: algo mejor de lo normal.", style = MaterialTheme.typography.bodySmall, color = Palette.ochre)
        Aura.CURSED -> {
            val days = ceil((1 - item.lifted) * engine.content.rules.curseDays / engine.multiplier(s, Stat.CURSE)).toInt()
            Text("Maldito: no se lo puede quitar. Se le pasa en ${if (days == 1) "un día" else "$days días"}.", style = MaterialTheme.typography.bodySmall, color = Palette.clay)
        }
    }
}

@Composable
fun UnknownCard(model: GameViewModel, s: GameState) {
    if (s.unknown.isEmpty() && s.appraisal.practice == 0.0) return
    val engine = model.engine
    var risk by remember { mutableStateOf<Item?>(null) }
    Card("Sin identificar") {
        Muted("Tasación, nivel ${engine.relics.skill(s)}. Los estudia de uno en uno; leer, dormir y sentarse junto al fuego lo aceleran.")
        if (s.unknown.isEmpty()) Body("Ahora no tiene nada que estudiar.")
        s.unknown.forEachIndexed { i, item ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                ItemIcon(item, known = false)
                val name = engine.strangeName(item)
                Column(Modifier.weight(1f)) {
                    Body(name)
                    if (i == 0) BlockBar(engine.relics.progress(s).toFloat(), Palette.sky) else Muted("A la espera")
                }
                TextButton(onClick = { risk = item }, Modifier.semantics { contentDescription = "Arriesgarse con $name" }) { Text("Arriesgarse") }
            }
        }
    }
    risk?.let { item ->
        AlertDialog(
            onDismissRequest = { risk = null },
            title = { Text("¿Ponérselo sin saber qué es?") },
            text = { Text("Sustituye a lo que lleva en ese hueco, que se deshace. Puede ser mejor o peor. Si está maldito, no se lo podrá quitar durante un tiempo.") },
            confirmButton = { TextButton(onClick = { risk = null; val now = model.now(); model.manage { wearUnknown(it, it.unknown.indexOf(item), now) } }) { Text("Ponérselo") } },
            dismissButton = { TextButton(onClick = { risk = null }) { Text("Esperar") } },
        )
    }
}

@Composable
fun CraftsCard(model: GameViewModel, s: GameState) {
    val engine = model.engine
    val known = engine.content.crafts.filter { it.id in s.crafts }
    if (known.isEmpty()) return
    Card("Oficios") {
        Muted("Suben con las etiquetas de tus tareas. Se eligen en Poblado.")
        known.forEach { c ->
            val level = engine.craftLevel(s, c.id)
            val from = engine.craftPoints(level)
            val bonus = c.stat?.takeIf { level > 0 }?.let { " Ahora: ${statName(it)} ${percent(c.perLevel * level)}." }.orEmpty()
            Bar(c.name, "Nivel $level", (s.crafts.getValue(c.id) - from) / (engine.craftPoints(level + 1) - from), Palette.sky, c.text + bonus)
        }
    }
}

/** A qué oficio va cada etiqueta de la app de tareas. */
@Composable
fun TagRules(model: GameViewModel, s: GameState, day: DayTasks) {
    val shared = day.tags.filter { !it.kept }
    if (shared.isEmpty()) return
    Text("Etiquetas", style = MaterialTheme.typography.titleMedium)
    Muted("Cada etiqueta puede alimentar un oficio del héroe. Si dos van al mismo, cuenta la que más tenga.")
    shared.forEach { TagRow(model, s, it) }
}

@Composable
private fun TagRow(model: GameViewModel, s: GameState, tag: TaskTag) {
    val engine = model.engine
    val rule = engine.tagRule(s, tag)
    val craft = engine.content.crafts.firstOrNull { it.id == rule.craft }
    fun set(id: String?, amount: Int = rule.amount) { val now = model.now(); model.manage { changeTagRule(it, tag.id, rule.copy(craft = id, amount = amount), now) } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Body(tag.name); Body("${tag.done} de ${tag.due}") }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // El elegido va primero para que se vea sin desplazar la fila.
            (listOfNotNull(craft) + engine.content.crafts.filter { it != craft }).forEach { c -> Choice(c.name, c == craft) { set(c.id) } }
            Choice("Ninguno", craft == null) { set(null) }
        }
        if (craft != null) Muted(craft.text)
        if (craft?.metric != null && tag.minutes == null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Muted("Cada vez cuenta como ${rule.amount} ${if (craft.metric == Metric.READING_PAGES) "páginas" else "minutos"}", Modifier.weight(1f))
            Stepper("lo que vale ${tag.name}", rule.amount, 5..60, step = 5) { set(craft.id, it) }
        }
    }
}
