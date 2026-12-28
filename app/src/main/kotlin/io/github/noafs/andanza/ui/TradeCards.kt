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
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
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
import io.github.noafs.andanza.core.GameState
import io.github.noafs.andanza.core.Slot
import io.github.noafs.andanza.core.Weight
import io.github.noafs.andanza.language
import io.github.noafs.andanza.tr

/** Quién trabaja en cada edificio y cómo lo lleva. */
@Composable
fun TradesCard(model: GameViewModel, s: GameState) {
    val engine = model.engine
    val trades = engine.trades
    val people = engine.content.neighbors.filter { it.id in s.neighbors }
    // El edificio en el que se está eligiendo, y a quién se le cambia el nombre.
    var choosing by rememberSaveable { mutableStateOf<String?>(null) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    Card(tr("Profesiones", "Professions")) {
        val vacant = trades.vacant(s).joinToString(", ") { it.name.lowercase() }
        if (vacant.isNotEmpty()) Body(tr("Sin nadie que trabaje: $vacant. Puede que llegue alguien. Tarda, y cada victoria del héroe lo acerca.", "Nobody working at: $vacant. Someone may come. It takes a while, and each victory brings it closer."))
        if (people.isEmpty()) {
            if (vacant.isEmpty()) Body(tr("Aún no vive nadie en el poblado. Para que venga alguien hace falta un edificio donde trabajar.", "No one lives in the village yet. For someone to come, there must be a building to work in."))
            return@Card
        }
        Muted(tr("Cada cual trabaja solo y aprende su profesión. Cuanto más crece el poblado en un día, más cunde.", "Everyone works on their own and learns their profession. The more the village grows in a day, the more gets done."))
        val workers = trades.workers(s)
        workers.forEach { (b, n) ->
            val trade = b.trade ?: return@forEach
            val name = engine.neighborName(s, n)
            val level = trades.level(s, n, b)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                neighborSprites[n.id]?.let { (art, tint) -> SpriteImage(art, tint, Modifier.background(Palette.backdrop, pixelCorners).padding(4.dp).size(44.dp, 52.dp)) }
                Column(Modifier.weight(1f)) { Bar(trade.name, tr("Nivel $level", "Level $level"), trades.progress(s, n, b), Palette.sky, "$name. ${trade.text}") }
            }
            if (choosing == b.id) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice(tr("Que se repartan solos", "Let them sort it out"), b.id !in s.posts) { model.manage { post(it, b.id, null) }; choosing = null }
                    people.sortedByDescending { trades.level(s, it, b) }.forEach { p ->
                        Choice(tr("${engine.neighborName(s, p)}, nivel ${trades.level(s, p, b)}", "${engine.neighborName(s, p)}, level ${trades.level(s, p, b)}"), s.posts[b.id] == p.id) { model.manage { post(it, b.id, p.id) }; choosing = null }
                    }
                }
                Muted(tr("Cualquiera puede aprender cualquier profesión, y lo aprendido no se pierde al cambiar. La suya la aprende más deprisa.", "Anyone can learn any profession, and nothing learned is lost by moving. They learn their own faster."))
            }
            if (renaming == n.id) RenameBox(name, canBeEmpty = true, onSave = { to -> model.manage { rename(it, n.id, to) } }) { renaming = null }
            else Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val where = b.name.lowercase()
                TextButton(onClick = { choosing = if (choosing == b.id) null else b.id }, Modifier.semantics { contentDescription = tr("Cambiar quién trabaja: $where", "Change who works here: $where") }) { Text(if (choosing == b.id) tr("Dejarlo así", "Leave it") else tr("Cambiar", "Change")) }
                TextButton(onClick = { renaming = n.id }, Modifier.semantics { contentDescription = tr("Cambiar el nombre de $name", "Rename $name") }) { Text(tr("Renombrar", "Rename")) }
            }
        }
        val idle = people - workers.values.toSet()
        if (idle.isNotEmpty()) Muted(tr("Sin sitio donde trabajar todavía: ", "Nowhere to work yet: ") + idle.joinToString("; ") { engine.neighborName(s, it) } + ".")
    }
}

@Composable
fun StoreCard(model: GameViewModel, s: GameState) {
    if (s.store.isEmpty()) return
    val content = model.engine.content
    Card(tr("Almacén", "Storehouse")) {
        content.materials.filter { it.id in s.store }.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                pair.forEach { m -> Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) { Body(m.name); Body(number(s.store.getValue(m.id))) } }
                if (pair.size == 1) Row(Modifier.weight(1f)) {}
            }
        }
        Muted(tr("Caben ${number(content.rules.storeMax)} de cada cosa. Con lo que sobra se hacen piezas para vender.", "Room for ${number(content.rules.storeMax)} of each. Whatever is left over goes into pieces for sale."))
    }
}

/** Tela, cuero o metal. */
@Composable
fun WeightCard(model: GameViewModel, s: GameState) {
    val engine = model.engine
    val own = engine.content.hero(s.heroId).wears
    Card(tr("Peso del equipo", "Gear weight")) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice(tr("Lo suyo: ${own.cloth(language).lowercase()}", "Their own: ${own.cloth(language).lowercase()}"), s.wears == null) { model.manage { wear(it, null) } }
            Weight.entries.forEach { w -> Choice(w.cloth(language), s.wears == w) { model.manage { wear(it, w) } } }
        }
        val asked = engine.trades.wears(s)
        Muted(engine.content.armor.getValue(asked).text)
        val missing = listOf(Slot.ARMADURA, Slot.BOTAS).filter { s.gear[it]?.weight != asked }
        if (missing.isNotEmpty()) Muted(tr("Aún no lo lleva todo de ${asked.cloth(language).lowercase()}: se cambiará cuando encuentre algo que merezca la pena, o se lo hagan en el poblado.", "Not everything is ${asked.cloth(language).lowercase()} yet: it will change when something worthwhile turns up or the village makes it."))
        Muted(tr("Las armas también pesan. Las ligeras pegan rápido y flojo; las pesadas, lento y fuerte.", "Weapons have weight too. Light ones hit fast and soft; heavy ones, slow and hard."))
    }
}
