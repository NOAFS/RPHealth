package io.github.noafs.rphealth.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.noafs.rphealth.GameViewModel
import io.github.noafs.rphealth.core.Building
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.Lack
import io.github.noafs.rphealth.core.Neighbor
import io.github.noafs.rphealth.core.Order
import io.github.noafs.rphealth.core.Product
import io.github.noafs.rphealth.core.Site
import io.github.noafs.rphealth.core.Slot
import io.github.noafs.rphealth.core.Stat
import io.github.noafs.rphealth.core.Trades
import io.github.noafs.rphealth.language
import io.github.noafs.rphealth.tr
import kotlin.math.ceil

/** Todos los edificios por su nombre, para quien no quiera o no pueda buscarlos en el dibujo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BuildingsCard(model: GameViewModel, s: GameState, open: (String) -> Unit) {
    val engine = model.engine
    val trades = engine.trades
    Card(tr("Edificios", "Buildings")) {
        Muted(tr("Toca uno aquí o en el valle para ver su ficha. Si no tocas nada, todo se construye y se trabaja solo.", "Tap one here or in the valley to see its details. If you touch nothing, everything gets built and worked on its own."))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            engine.content.buildings.filter { trades.canBuild(s, it) }.forEach { b ->
                val level = s.village.levels[b.id] ?: 0
                SideButton(if (level == 0) b.name else "${b.name} $level", Modifier.semantics { contentDescription = "${b.name}, ${levelText(level)}" }) { open(b.id) }
            }
        }
        val waiting = engine.content.buildings.count { !trades.canBuild(s, it) && !trades.isSecret(s, it) }
        if (waiting > 0) Muted(if (waiting == 1) tr("Queda uno por descubrir más adelante en el camino.", "One left to discover further along the road.") else tr("Quedan $waiting por descubrir más adelante en el camino.", "$waiting left to discover further along the road."))
        val vacant = trades.vacant(s).joinToString(", ") { it.name.lowercase() }
        if (vacant.isNotEmpty()) Muted(tr("Sin nadie que trabaje: $vacant. Puede que llegue alguien. Tarda, y cada victoria lo acerca.", "Nobody working at: $vacant. Someone may come. It takes a while, and each victory brings it closer."))
        val busy = trades.workers(s).values.toSet()
        val idle = engine.content.neighbors.filter { it.id in s.neighbors && it !in busy }
        if (idle.isNotEmpty()) Muted(tr("Sin sitio donde trabajar todavía: ", "Nowhere to work yet: ") + idle.joinToString("; ") { engine.neighborName(s, it) } + ".")
    }
}

private fun levelText(level: Int) = if (level == 0) tr("sin construir", "not built") else tr("nivel $level", "level $level")

/** La ficha de un edificio: qué hace, quién trabaja y qué se le puede encargar. Va encima de la pantalla, abajo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BuildingSheet(model: GameViewModel, s: GameState, id: String, modifier: Modifier, close: () -> Unit) {
    val engine = model.engine
    val b = engine.content.buildings.firstOrNull { it.id == id } ?: return
    val level = s.village.levels[id] ?: 0
    val scroll = rememberScrollState()
    // Al tocar un encargo, lo que hace se lee sin tener que bajar a buscarlo.
    var asked by remember { mutableIntStateOf(0) }
    LaunchedEffect(asked) { if (asked > 0) { withFrameNanos { }; scroll.animateScrollTo(scroll.maxValue) } }
    BackHandler(onBack = close)
    Surface(modifier.fillMaxWidth().border(2.dp, Palette.ochre, pixelCorners).semantics { paneTitle = b.name }, shape = pixelCorners, color = Palette.card) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                buildingSprites[id]?.let { SpriteImage(it, buildingTints[id] ?: plainTint, Modifier.background(Palette.backdrop, pixelCorners).padding(4.dp).size(52.dp)) }
                Column(Modifier.weight(1f)) {
                    Text(b.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = Palette.ochre)
                    Body(levelText(level).replaceFirstChar { it.uppercase() })
                }
                TextButton(tapped(close)) { Text(tr("Cerrar", "Close")) }
            }
            Column(Modifier.verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Body(engine.trades.told(s, b.text, b.later) + if (level > 0 && b.stat != null) tr(" Ahora: ${effect(b, level)}.", " Now: ${effect(b, level)}.") else "")
                if (level > (s.village.levelsSeen(model.today())[id] ?: 0)) Muted(tr("Terminado hoy. Mañana se quitan los andamios.", "Finished today. The scaffolding comes down tomorrow."))
                when {
                    level >= engine.content.rules.buildingMaxLevel -> Muted(tr("Completo: ya no puede crecer más.", "Complete: it can't grow any further."))
                    engine.nextBuilding(s)?.id == id -> Text(tr("Es el siguiente en obras.", "It is the next one to be built."), color = Palette.ochre, style = MaterialTheme.typography.bodyMedium)
                    else -> SideButton(if (level == 0) tr("Construir antes este", "Build this one next") else tr("Ampliar antes este", "Expand this one next")) { val now = model.now(); model.manage { chooseBuilding(it, id, now) } }
                }
                if (level > 0) {
                    val worker = engine.trades.workers(s)[b]
                    if (b.trade != null) if (worker == null) Muted(tr("Nadie trabaja aquí todavía. Puede que llegue alguien.", "Nobody works here yet. Someone may come.")) else WorkerRow(model, s, b, worker)
                    val orders = engine.trades.orders(s, b)
                    if (orders.size > 1) {
                        val chosen = engine.trades.order(s, b) ?: orders.first()
                        Text(tr("Encargo", "Orders"), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            orders.forEach { o -> Choice(o.name, o == chosen) { asked++; model.manage { order(it, id, o.id.takeIf { o != orders.first() }) } } }
                        }
                        Body(engine.trades.told(s, chosen.text, chosen.later))
                        OrderNotes(model, s, b, chosen)
                        Muted(if (b.trade != null && worker == null) tr("Se hará cuando alguien trabaje aquí.", "It will be done once someone works here.") else tr("Cambia en qué se trabaja, no cuánto.", "It changes what gets done, not how much."))
                    } else orders.forEach { OrderNotes(model, s, b, it) }
                }
            }
        }
    }
}

/** Por qué el encargo no sirve de nada todavía, si es que no sirve. */
@Composable
private fun OrderNotes(model: GameViewModel, s: GameState, b: Building, o: Order) =
    orderNotes(model, s, b, o).forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = Palette.clay) }

private fun orderNotes(model: GameViewModel, s: GameState, b: Building, o: Order): List<String> {
    val trades = model.engine.trades
    val (needs, uses) = trades.lacks(s, b, o).partition { it.isSource }
    fun list(lacks: List<Lack>) = lacks.joinToString(", ") { lack ->
        val why = when (lack.site) {
            Site.EMPTY -> tr("sin nadie que trabaje", "nobody working")
            Site.UNBUILT -> tr("sin construir", "not built")
            else -> tr("por descubrir en el camino", "to be discovered on the road")
        }
        "${lack.material.name.lowercase()} (${lack.building.name.lowercase()}, $why)"
    }
    return listOfNotNull(
        needs.ifEmpty { null }?.let { tr("Aún no se puede hacer. Falta ${list(it)}.", "Can't be done yet. Missing: ${list(it)}.") },
        uses.ifEmpty { null }?.let { tr("Aún no hay quien use: ${list(it)}. Se guarda en el almacén.", "Nobody to use it yet: ${list(it)}. It is kept in the storehouse.") },
        when (trades.unfit(s, b, o)) {
            Product.ARMOR -> tr("A ${s.heroName} no le sirve ahora, porque lleva ropa de ${clothes(trades, s)}. Lo que se haga se vende si sobra material.", "No use to ${s.heroName} now, who wears ${clothes(trades, s)}. Whatever is made gets sold if there is material to spare.")
            Product.WEAPON -> tr("A ${s.heroName} no le sirve ahora: ni ha entrenado con esas armas ni tiene stats de sobra para ellas.", "No use to ${s.heroName} now: they haven't trained with those weapons, nor have stats to spare for them.")
            Product.ARROWS -> tr("A ${s.heroName} no le sirven ahora, porque no lleva arco.", "No use to ${s.heroName} now, who carries no bow.")
            else -> null
        },
    )
}

/** Quién trabaja en [b], con su nivel, y lo que se puede cambiar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkerRow(model: GameViewModel, s: GameState, b: Building, n: Neighbor) {
    val engine = model.engine
    val trades = engine.trades
    val trade = b.trade ?: return
    val name = engine.neighborName(s, n)
    var choosing by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable(n.id) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        neighborSprites[n.id]?.let { (art, tint) -> SpriteImage(art, tint, Modifier.background(Palette.backdrop, pixelCorners).padding(4.dp).size(44.dp, 52.dp)) }
        Column(Modifier.weight(1f)) {
            val level = trades.level(s, n, b)
            Bar(trade.name, tr("Nivel $level", "Level $level"), trades.progress(s, n, b), Palette.sky, "$name. ${trades.told(s, trade.text, trade.later)}")
        }
    }
    if (choosing) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice(tr("Que se repartan solos", "Let them sort it out"), b.id !in s.posts) { model.manage { post(it, b.id, null) }; choosing = false }
            engine.content.neighbors.filter { it.id in s.neighbors }.sortedByDescending { trades.level(s, it, b) }.forEach { p ->
                Choice(tr("${engine.neighborName(s, p)}, nivel ${trades.level(s, p, b)}", "${engine.neighborName(s, p)}, level ${trades.level(s, p, b)}"), s.posts[b.id] == p.id) { model.manage { post(it, b.id, p.id) }; choosing = false }
            }
        }
        Muted(tr("Cualquiera puede aprender cualquier profesión, y lo aprendido no se pierde al cambiar. La suya la aprende más deprisa.", "Anyone can learn any profession, and nothing learned is lost by moving. They learn their own faster."))
    }
    if (renaming) RenameBox(name, canBeEmpty = true, onSave = { to -> model.manage { rename(it, n.id, to) } }) { renaming = false }
    else Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        val where = b.name.lowercase()
        TextButton(tapped { choosing = !choosing }, Modifier.semantics { contentDescription = tr("Cambiar quién trabaja: $where", "Change who works here: $where") }) { Text(if (choosing) tr("Dejarlo así", "Leave it") else tr("Cambiar", "Change")) }
        TextButton(tapped { renaming = true }, Modifier.semantics { contentDescription = tr("Cambiar el nombre de $name", "Rename $name") }) { Text(tr("Renombrar", "Rename")) }
    }
}

private fun effect(b: Building, level: Int): String {
    val total = b.perLevel * level
    val stat = b.stat ?: return ""
    if (b.stat == Stat.PROVISIONS) return tr("una provisión cada ${if (total >= 1) "día o menos" else "${ceil(1 / total).toInt()} días"}", "one provision every ${if (total >= 1) "day or less" else "${ceil(1 / total).toInt()} days"}")
    return "${statName(stat)} ${percent(total)}"
}

/** De qué va vestido: «tela», o «tela y cuero» si la persona ha elegido piezas distintas. */
private fun clothes(trades: Trades, s: GameState) = listOf(Slot.ARMADURA, Slot.BOTAS).map { trades.wears(s, it).cloth(language).lowercase() }.distinct().joinToString(tr(" y ", " and "))
