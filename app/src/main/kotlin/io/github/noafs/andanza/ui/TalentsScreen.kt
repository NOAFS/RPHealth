package io.github.noafs.andanza.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.noafs.andanza.GameViewModel
import io.github.noafs.andanza.core.Content
import io.github.noafs.andanza.core.Engine
import io.github.noafs.andanza.core.GameState
import io.github.noafs.andanza.core.Region
import io.github.noafs.andanza.core.Stat
import io.github.noafs.andanza.core.Style
import io.github.noafs.andanza.core.Talent
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val BUILDS = 3

@Composable
fun TalentsScreen(model: GameViewModel, s: GameState, modifier: Modifier) {
    val engine = model.engine
    val talents = engine.talents
    var shown by rememberSaveable { mutableStateOf(s.region) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val region = talents.region(shown)
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Body(guidance(engine, s))
        WorldMap(engine, s, shown) { shown = it; picked = null }
        RegionCard(model, s, region, picked) { picked = it }
        BuildCard(model, s)
    }
}

private fun guidance(engine: Engine, s: GameState): String {
    val here = engine.talents.region(s.region)
    val goal = s.goal?.let(engine.talents::talent)
    val next = engine.talents.next(s, here)
    return when {
        goal != null -> "Entrena en la zona de ${here.name}, camino de ${goal.name}."
        next != null -> "Entrena en la zona de ${here.name}. Lo próximo que aprenderá es ${next.name}."
        else -> "Sigue perfeccionando la zona de ${here.name}."
    }
}

/** Las ocho zonas en círculo. Todas están comunicadas: se puede ir de una a cualquier otra. */
@Composable
private fun WorldMap(engine: Engine, s: GameState, shown: String, onPick: (String) -> Unit) {
    val content = engine.content
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        val side = minOf(maxWidth, 400.dp)
        val tileWidth = 92.dp
        val tileHeight = 78.dp
        val radius = (side - tileWidth) / 2
        fun center(i: Int): Pair<Dp, Dp> {
            val angle = 2 * PI * i / content.regions.size - PI / 2
            return side / 2 + radius * cos(angle).toFloat() to side / 2 + radius * sin(angle).toFloat()
        }
        Box(Modifier.size(side)) {
            Canvas(Modifier.size(side)) {
                content.regions.indices.forEach { a ->
                    for (b in a + 1 until content.regions.size) {
                        val (ax, ay) = center(a)
                        val (bx, by) = center(b)
                        val known = content.regions[a].id in s.regions && content.regions[b].id in s.regions
                        val neighbours = b - a == 1 || b - a == content.regions.size - 1
                        if (known || neighbours) drawLine(if (known) Palette.moss else Palette.cardHigh, Offset(ax.toPx(), ay.toPx()), Offset(bx.toPx(), by.toPx()), 2.dp.toPx())
                    }
                }
            }
            content.regions.forEachIndexed { i, r ->
                val (x, y) = center(i)
                val level = engine.talents.level(s, r.id)
                val border = when (r.id) { shown -> Palette.parchment; s.region -> Palette.ochre; else -> Palette.cardHigh }
                Surface(
                    Modifier.offset(x - tileWidth / 2, y - tileHeight / 2).size(tileWidth, tileHeight)
                        .border(2.dp, border, RoundedCornerShape(10.dp))
                        .selectable(r.id == shown, role = Role.Tab) { onPick(r.id) },
                    shape = RoundedCornerShape(10.dp), color = Palette.card,
                ) {
                    Column(Modifier.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        SpriteImage(heroSprites.getValue(iconOf(content, r)), heroTints.getValue(iconOf(content, r)), Modifier.size(32.dp))
                        Text(r.name, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        Text(
                            if (level == 0) "Sin pisar" else "Nivel $level",
                            style = MaterialTheme.typography.labelSmall, color = if (r.id == s.region) Palette.ochre else Palette.muted,
                        )
                    }
                }
            }
        }
    }
}

private fun iconOf(content: Content, r: Region) = content.heroes.first { it.region == r.id }.id

@Composable
private fun RegionCard(model: GameViewModel, s: GameState, r: Region, picked: String?, onPick: (String) -> Unit) {
    val talents = model.engine.talents
    val progress = s.regions[r.id]
    val level = talents.level(s, r.id)
    Card(r.name) {
        Body(r.text)
        Muted("${r.style.label}: ventaja contra ${beaten(r)}. Le rinde más: ${r.trains}.")
        if (progress != null) {
            val from = talents.pointsForLevel(level)
            Bar("Nivel $level", "${progress.learned.size} de ${r.talents.size} talentos", (progress.points - from) / (talents.pointsForLevel(level + 1) - from), Palette.moss)
        }
        TalentTree(model.engine, s, r, picked, onPick)
        val t = picked?.let(talents::talent) ?: talents.next(s, r) ?: r.talents.first()
        TalentDetail(model, s, r, t)
        if (r.id == s.region) {
            Text("Entrenando aquí", color = Palette.ochre, style = MaterialTheme.typography.bodyMedium)
        } else {
            Button(onClick = { val now = model.now(); model.manage { trainIn(it, r.id, now) } }) { Text("Entrenar aquí") }
            if (progress == null) Muted("Empieza de cero en esta zona y conserva todo lo demás.")
        }
    }
}

private fun beaten(r: Region) = Style.entries.first { r.style.beats(it) }.label.lowercase()

private fun depth(r: Region, t: Talent): Int = if (t.requires.isEmpty()) 0 else 1 + t.requires.minOf { id -> depth(r, r.talents.first { it.id == id }) }

@Composable
private fun TalentTree(engine: Engine, s: GameState, r: Region, picked: String?, onPick: (String) -> Unit) {
    val known = s.regions[r.id]?.learned.orEmpty().toSet()
    val active = engine.loadout(s).talents.map { it.id }.toSet()
    val rows = r.talents.groupBy { depth(r, it) }.toSortedMap().values.toList()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val nodeWidth = minOf(104.dp, (maxWidth - 16.dp) / 3)
        val nodeHeight = 48.dp
        val rowHeight = 68.dp
        val centers = rows.flatMapIndexed { y, row -> row.mapIndexed { x, t -> t.id to (maxWidth * ((x + 0.5f) / row.size) to rowHeight * y.toFloat() + nodeHeight / 2) } }.toMap()
        Canvas(Modifier.fillMaxWidth().height(rowHeight * (rows.size - 1).toFloat() + nodeHeight)) {
            for (t in r.talents) for (from in t.requires) {
                val (ax, ay) = centers.getValue(from)
                val (bx, by) = centers.getValue(t.id)
                drawLine(if (from in known && t.id in known) Palette.moss else Palette.cardHigh, Offset(ax.toPx(), ay.toPx()), Offset(bx.toPx(), by.toPx()), 3.dp.toPx())
            }
        }
        for (t in r.talents) {
            val (x, y) = centers.getValue(t.id)
            val state = when (t.id) { in active -> "activo"; in known -> "aprendido"; s.goal -> "meta"; else -> "sin aprender" }
            val border = when { t.id == picked -> Palette.parchment; t.id == s.goal -> Palette.ochre; t.id in known -> Palette.moss; else -> Palette.cardHigh }
            Surface(
                Modifier.offset(x - nodeWidth / 2, y - nodeHeight / 2).width(nodeWidth).height(nodeHeight)
                    .border(2.dp, border, RoundedCornerShape(8.dp))
                    .selectable(t.id == picked, role = Role.Button) { onPick(t.id) }
                    .semantics { contentDescription = "${t.name}, $state" },
                shape = RoundedCornerShape(8.dp),
                color = if (t.id in active) Palette.moss else Palette.card,
                contentColor = if (t.id in active) Palette.ink else if (t.id in known) Palette.parchment else Palette.muted,
            ) {
                Box(Modifier.padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                    Text(t.name, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    Muted("En verde, los que lleva al combate. Con borde verde, los que sabe.")
}

@Composable
private fun TalentDetail(model: GameViewModel, s: GameState, r: Region, t: Talent) {
    val engine = model.engine
    val isKnown = t.id in s.regions[r.id]?.learned.orEmpty()
    val build = s.build()
    Text(t.name, style = MaterialTheme.typography.titleMedium)
    Body(talentText(t))
    when {
        !isKnown && t.id == s.goal -> {
            val steps = engine.talents.pathTo(t.id, s.regions[r.id]?.learned.orEmpty().toSet()).size
            Text(if (steps == 1) "Es la meta. Lo aprende en el próximo nivel." else "Es la meta. Faltan $steps niveles.", color = Palette.ochre, style = MaterialTheme.typography.bodyMedium)
        }
        !isKnown -> OutlinedButton(onClick = { val now = model.now(); model.manage { aimFor(it, t.id, now) } }) { Text("Marcar como meta") }
        build == null -> Muted(if (t in engine.loadout(s).talents) "Lo lleva puesto." else "Lo sabe, pero ahora prefiere otros.")
        t.id in build.talents -> OutlinedButton(onClick = { model.manage { toggleTalent(it, t.id) } }) { Text("Quitar de ${build.name}") }
        else -> {
            val isFull = build.talents.size >= engine.talents.slots(engine.heroLevel(s))
            OutlinedButton(onClick = { model.manage { toggleTalent(it, t.id) } }, enabled = !isFull) { Text("Fijar en ${build.name}") }
            if (isFull) Muted("La mezcla está llena. Quita otro antes.")
        }
    }
}

fun talentText(t: Talent): String {
    val effects = t.effects.map { (stat, v) -> if (stat == Stat.DAILY_ENERGY) "${statName(stat)} +${number(v)}" else "${statName(stat)} ${percent(v)}" }
    return listOfNotNull(t.text, effects.joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { null }?.let { "$it." }).joinToString(" ")
}

@Composable
private fun BuildCard(model: GameViewModel, s: GameState) {
    val engine = model.engine
    val active = engine.loadout(s).talents
    val slots = engine.talents.slots(engine.heroLevel(s))
    val fixed = s.build()?.talents.orEmpty()
    Card("Lo que lleva al combate") {
        Muted("Sabe ${engine.talents.learned(s).size} talentos y puede llevar $slots a la vez. El límite crece con su nivel. Cambiar es gratis.")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = s.activeBuild == null, onClick = { model.manage { useBuild(it, null) } }, label = { Text("Elige el héroe") })
            repeat(BUILDS) { i ->
                FilterChip(selected = s.activeBuild == i, onClick = { model.manage { useBuild(it, i) } }, label = { Text(s.builds.getOrNull(i)?.name ?: "Mezcla ${i + 1}") })
            }
        }
        if (s.activeBuild != null) Muted("Toca un talento aprendido del mapa para fijarlo aquí. Los huecos libres los llena el héroe.")
        active.forEach { t ->
            Column {
                Body("${t.name}, ${engine.talents.regionOf(t.id)?.name}${if (t.id in fixed) " (fijado)" else ""}")
                Muted(talentText(t))
            }
        }
    }
}
