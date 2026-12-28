package io.github.noafs.andanza.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.noafs.andanza.GameViewModel
import io.github.noafs.andanza.core.Attribute
import io.github.noafs.andanza.core.Content
import io.github.noafs.andanza.core.ForgeFocus
import io.github.noafs.andanza.core.GameState
import io.github.noafs.andanza.core.Metric
import io.github.noafs.andanza.core.Slot
import io.github.noafs.andanza.core.Stance
import kotlin.math.roundToInt

private fun metricName(m: Metric) = when (m) {
    Metric.STEPS -> "pasos"
    Metric.FLOORS -> "pisos"
    Metric.CARDIO_MIN -> "cardio"
    Metric.STRENGTH_MIN -> "fuerza"
    Metric.CALM_MIN -> "yoga y estiramientos"
    Metric.SLEEP_MIN -> "sueño"
    Metric.READING_PAGES -> "lectura"
    Metric.VARIETY -> "variedad"
    Metric.STREAK -> "constancia"
}

private fun sources(c: Content, a: Attribute) =
    "Sube con " + c.conversions.filter { it.attribute == a }.map { metricName(it.metric) }.let { if (it.size < 2) it.joinToString() else it.dropLast(1).joinToString() + " y " + it.last() } + "."

@Composable
fun HeroScreen(model: GameViewModel, s: GameState, modifier: Modifier) {
    val engine = model.engine
    val content = engine.content
    val hero = content.hero(s.heroId)
    var choosing by rememberSaveable { mutableStateOf(false) }
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Portrait(hero.id, Modifier.size(88.dp, 104.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${hero.name}, nivel ${engine.heroLevel(s)}", style = MaterialTheme.typography.titleMedium)
                    Body("Entrena en la zona de ${engine.talents.region(s.region).name}.")
                }
            }
            LinkButton(if (choosing) "Dejarlo como está" else "Cambiar de aspecto") { choosing = !choosing }
            if (choosing) content.heroes.forEach { h ->
                HeroOption(content, h, h.id == s.heroId) { model.manage { chooseHero(it, h.id) }; choosing = false }
            }
        }
        Card("Atributos") {
            Muted("Son permanentes: nunca bajan.")
            Attribute.entries.forEach { a ->
                val points = s.attributePoints[a] ?: 0.0
                val level = engine.attributeLevel(points)
                val from = engine.pointsForLevel(level)
                val to = engine.pointsForLevel(level + 1)
                Bar(a.label, "Nivel $level", (points - from) / (to - from), Palette.moss, sources(content, a))
            }
        }
        Card("En combate") {
            val f = engine.heroFighter(s)
            StatRow("Vida", number(f.maxHp))
            StatRow("Ataque", number(f.attack))
            StatRow("Defensa", number(f.defense))
            StatRow("Golpe crítico", "${(f.crit * 100).roundToInt()} %")
            StatRow("Percepción", "${(engine.perception(s) * 100).roundToInt()} %")
            StatRow("Esquiva", "${(f.dodge * 100).roundToInt()} %")
        }
        Card("Armas") {
            val now = engine.weaponFor(s, engine.monsterAt(s.stage).style)
            if (s.weapons.isEmpty()) Muted("Nada todavía. Las irá encontrando.")
            s.weapons.values.sortedByDescending { engine.weaponPower(s, it) }.forEach { w ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ItemIcon(w)
                    Column(Modifier.weight(1f)) {
                        Text(engine.gearName(w), style = MaterialTheme.typography.bodyMedium, color = rarityColors[w.rarity])
                        Muted("${engine.weaponKind(w)}, ${content.rarities[w.rarity].name.lowercase()}")
                        AuraNote(engine, s, w)
                        if (engine.weaponCap(s, w) < w.level) Muted("Aún no le saca todo el partido: falta nivel en su zona.")
                    }
                    if (w == now) Text("En uso", color = Palette.moss, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Muted("Usa la que más conviene contra cada enemigo. Forja: +${s.temper[Slot.ARMA] ?: 0} para todas.")
        }
        Card("Equipo") {
            Slot.entries.filter { it != Slot.ARMA }.forEach { slot ->
                val item = s.gear[slot]
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (item != null) ItemIcon(item)
                    Column(Modifier.weight(1f)) {
                        Text(item?.let(engine::gearName) ?: "Nada todavía", style = MaterialTheme.typography.bodyMedium, color = item?.let { rarityColors[it.rarity] } ?: Palette.muted)
                        Muted(item?.let { "${slot.label}, ${content.rarities[it.rarity].name.lowercase()}" } ?: slot.label)
                        if (item != null) AuraNote(engine, s, item)
                    }
                    if (item != null) Body("+${s.temper[slot] ?: 0}")
                }
            }
            Muted("Se equipa y se forja solo. El tope de forja ahora es +${engine.temperCap(s)} y sube con tu nivel.")
        }
        UnknownCard(model, s)
        SpellsCard(model, s)
        CraftsCard(model, s)
        if (s.familiars.isNotEmpty()) Card("Familiares") {
            content.familiars.filter { it.id in s.familiars }.forEach { f ->
                val active = engine.activeFamiliar(s)?.id == f.id
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    familiarSprites[f.id]?.let { SpriteImage(it, plainTint, Modifier.size(40.dp)) }
                    Column(Modifier.weight(1f)) {
                        val level = engine.familiarLevel(s.familiars.getValue(f.id))
                        Body("${f.name}, nivel $level")
                        Muted("${f.text} ${statName(f.stat).replaceFirstChar { it.uppercase() }} ${percent(f.perLevel * level)}.")
                    }
                    if (active) Text("Contigo", color = Palette.moss, style = MaterialTheme.typography.bodyMedium)
                    else TextButton(onClick = { model.manage { it.copy(familiarChoice = f.id) } }) { Text("Llevar") }
                }
            }
        }
        if (s.allies.isNotEmpty()) Card("Aliados") {
            Muted("Pelean a su lado y suben ganando combates. Va uno cada vez, además del familiar.")
            content.allies.filter { it.id in s.allies }.forEach { a ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    SpriteImage(allySprites.getValue(a.id), allyTints.getValue(a.id), Modifier.background(Palette.backdrop, pixelCorners).padding(4.dp).size(44.dp, 52.dp))
                    Column(Modifier.weight(1f)) {
                        val level = engine.allyLevel(s.allies.getValue(a.id))
                        Body("${a.name}, nivel $level")
                        Muted("${a.text} ${statName(a.stat).replaceFirstChar { it.uppercase() }} ${percent(a.perLevel * level)}.")
                    }
                    if (engine.activeAlly(s) == a) Text("Contigo", color = Palette.moss, style = MaterialTheme.typography.bodyMedium)
                    else TextButton(onClick = { model.manage { it.copy(allyChoice = a.id) } }, Modifier.semantics { contentDescription = "Llevar a ${a.name}" }) { Text("Llevar") }
                }
            }
        }
        ReadingCard(model)
        Card("Consejos para el héroe") {
            Muted("Opcional. Si no tocas nada, se apaña.")
            Body("Forma de luchar")
            Choices(Stance.entries, s.stance, { it.label }) { v -> model.manage { it.copy(stance = v) } }
            Muted(s.stance.text + ".")
            Body("Qué forjar")
            Choices(ForgeFocus.entries, s.forgeFocus, { it.label }) { v -> model.manage { it.copy(forgeFocus = v) } }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Body(label); Body(value) }
}

@Composable
private fun <T> Choices(options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { Choice(label(it), it == selected, { onPick(it) }) }
    }
}
