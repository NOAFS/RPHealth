package io.github.noafs.rphealth.ui

import io.github.noafs.rphealth.language
import io.github.noafs.rphealth.tr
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
import io.github.noafs.rphealth.GameViewModel
import io.github.noafs.rphealth.core.Aura
import io.github.noafs.rphealth.core.DayTasks
import io.github.noafs.rphealth.core.Engine
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.HeroStatus
import io.github.noafs.rphealth.core.Item
import io.github.noafs.rphealth.core.Metric
import io.github.noafs.rphealth.core.Slot
import io.github.noafs.rphealth.core.Stat
import io.github.noafs.rphealth.core.TaskTag
import kotlin.math.ceil
import kotlin.math.roundToInt

val rarityColors get() = listOf(Palette.parchment, Palette.moss, Palette.sky, Palette.violet, Palette.ochre)
private val strangeTint = Tint(Color(0xFF8890B8), Color(0xFF505880), Color(0xFFC0C8E8))

@Composable
fun ItemIcon(engine: Engine, item: Item, known: Boolean = true) {
    val color = rarityColors[item.rarity]
    SpriteImage(if (item.slot == Slot.ARMA) weaponSprites.getValue(engine.kind(item)) else itemSprites.getValue(item.slot), if (known) Tint(color, lerp(color, Color.Black, 0.4f), Palette.parchment) else strangeTint, Modifier.size(36.dp))
}

/** «bendito», o cuánto le queda a la maldición. */
@Composable
fun AuraNote(engine: Engine, s: GameState, item: Item) {
    when (item.aura) {
        Aura.NORMAL -> Unit
        Aura.BLESSED -> Text(tr("Bendito: algo mejor de lo normal.", "Blessed: a bit better than usual."), style = MaterialTheme.typography.bodySmall, color = Palette.ochre)
        Aura.CURSED -> {
            val curse = engine.relics.curse(item) ?: return
            val hasAltar = engine.content.buildings.any { it.stat == Stat.CURSE && (s.village.levels[it.id] ?: 0) > 0 }
            val days = ceil((1 - item.lifted) * engine.content.rules.curseDays / engine.multiplier(s, Stat.CURSE)).toInt()
            val end = if (hasAltar) tr("El altar la deshace en ${if (days == 1) "un día" else "$days días"}.", "The altar breaks it in ${if (days == 1) "a day" else "$days days"}.") else tr("No se va hasta que el poblado tenga altar.", "It won't leave until the village has an altar.")
            Text(tr("Tiene una maldición y no se puede quitar. ", "Cursed, it can't come off. ") + "${curse.label(language)}: ${curse.text(language)} $end", style = MaterialTheme.typography.bodySmall, color = Palette.clay)
        }
    }
}

/** Cuánto más deprisa va que quien no ha leído nada: «×2,4». */
private fun pace(engine: Engine, s: GameState): String {
    val times = engine.relics.pace(s.copy(status = HeroStatus.FIGHTING)) / engine.content.rules.appraisalPace
    return "×" + String.format(java.util.Locale.forLanguageTag(tr("es-ES", "en-US")), "%.1f", times)
}

@Composable
fun UnknownCard(model: GameViewModel, s: GameState) {
    if (s.unknown.isEmpty() && s.appraisal.practice == 0.0) return
    val engine = model.engine
    var risk by remember { mutableStateOf<Item?>(null) }
    Card(tr("Sin identificar", "Unidentified")) {
        Muted(tr("Tasación, nivel ${engine.relics.skill(s)}. Los estudia de uno en uno; cada libro que terminas lo hace más fácil para siempre, y junto al fuego cunde el doble. Ahora va a ${pace(engine, s)} del ritmo con que empezó. Si algo está maldito, puede pegársele: ahora, ${(engine.relics.sticks(s) * 10).roundToInt()} de cada 10 veces.", "Appraisal, level ${engine.relics.skill(s)}. Studied one at a time; every book you finish makes it easier for good, and it goes twice as fast by the fire. The pace is now ${pace(engine, s)} what it was at the start. If something is cursed it may latch on: right now, ${(engine.relics.sticks(s) * 10).roundToInt()} out of 10 times."))
        if (s.unknown.isEmpty()) Body(tr("Ahora no tiene nada que estudiar.", "Nothing to study right now."))
        s.unknown.forEachIndexed { i, item ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                ItemIcon(engine, item, known = false)
                val name = engine.strangeName(item)
                Column(Modifier.weight(1f)) {
                    Body(name)
                    if (i == 0) BlockBar(engine.relics.progress(s).toFloat(), Palette.sky) else Muted(tr("A la espera", "Waiting"))
                }
                TextButton(onClick = { risk = item }, Modifier.semantics { contentDescription = tr("Arriesgarse con $name", "Risk $name") }) { Text(tr("Arriesgarse", "Risk it")) }
            }
        }
    }
    risk?.let { item ->
        AlertDialog(
            onDismissRequest = { risk = null },
            title = { Text(tr("¿Ponérselo sin saber qué es?", "Put it on without knowing what it is?")) },
            text = { Text(tr("Sustituye a lo que lleva en ese hueco, que se deshace. Puede ser mejor o peor. Si tiene una maldición, no se podrá quitar hasta que el altar la deshaga, y cada maldición trae lo suyo.", "It replaces what is in that slot, which gets scrapped. It may be better or worse. If it is cursed, it won't come off until the altar breaks it, and each curse brings its own trouble.")) },
            confirmButton = { TextButton(onClick = { risk = null; val now = model.now(); model.manage { wearUnknown(it, it.unknown.indexOf(item), now) } }) { Text(tr("Ponérselo", "Put it on")) } },
            dismissButton = { TextButton(onClick = { risk = null }) { Text(tr("Esperar", "Wait")) } },
        )
    }
}

@Composable
fun CraftsCard(model: GameViewModel, s: GameState) {
    val engine = model.engine
    val known = engine.content.crafts.filter { it.id in s.crafts }
    if (known.isEmpty()) return
    Card(tr("Oficios", "Crafts")) {
        Muted(tr("Suben con las etiquetas de tus tareas, que se eligen en Poblado. Meditación sube igual con lo que midan tus apps y con lo que medites aquí.", "They level up with your task tags, which you choose in Village. Meditation rises just the same with what your apps measure and with what you meditate here."))
        known.forEach { c ->
            val level = engine.craftLevel(s, c.id)
            val from = engine.craftPoints(level)
            val bonus = c.stat?.takeIf { level > 0 }?.let { tr(" Ahora: ${statName(it)} ${percent(c.perLevel * level)}.", " Now: ${statName(it)} ${percent(c.perLevel * level)}.") }.orEmpty()
            Bar(c.name, tr("Nivel $level", "Level $level"), (s.crafts.getValue(c.id) - from) / (engine.craftPoints(level + 1) - from), Palette.sky, c.text + bonus)
        }
    }
}

/** A qué oficio va cada etiqueta de la app de tareas. */
@Composable
fun TagRules(model: GameViewModel, s: GameState, day: DayTasks) {
    val shared = day.tags.filter { !it.kept }
    if (shared.isEmpty()) return
    Text(tr("Etiquetas", "Tags"), style = MaterialTheme.typography.titleMedium)
    Muted(tr("Cada etiqueta puede alimentar un oficio de ${s.heroName}. Si dos van al mismo, cuenta la que más tenga.", "Each tag can feed one of the hero's crafts. If two go to the same one, the larger counts."))
    shared.forEach { TagRow(model, s, it) }
}

@Composable
private fun TagRow(model: GameViewModel, s: GameState, tag: TaskTag) {
    val engine = model.engine
    val rule = engine.tagRule(s, tag)
    val craft = engine.content.crafts.firstOrNull { it.id == rule.craft }
    fun set(id: String?, amount: Int = rule.amount) { val now = model.now(); model.manage { changeTagRule(it, tag.id, rule.copy(craft = id, amount = amount), now) } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Body(tag.name); Body(tr("${tag.done} de ${tag.due}", "${tag.done} of ${tag.due}")) }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // El elegido va primero para que se vea sin desplazar la fila.
            (listOfNotNull(craft) + engine.content.crafts.filter { it != craft }).forEach { c -> Choice(c.name, c == craft) { set(c.id) } }
            Choice(tr("Ninguno", "None"), craft == null) { set(null) }
        }
        if (craft != null) Muted(craft.text)
        if (craft?.metric != null && tag.minutes == null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Muted(tr("Cada vez cuenta como ${rule.amount} ${if (craft.metric == Metric.READING_PAGES) "páginas" else "minutos"}", "Each time counts as ${rule.amount} ${if (craft.metric == Metric.READING_PAGES) "pages" else "minutes"}"), Modifier.weight(1f))
            Stepper(tr("lo que vale ${tag.name}", "the value of ${tag.name}"), rule.amount, 5..60, step = 5) { set(craft.id, it) }
        }
    }
}
