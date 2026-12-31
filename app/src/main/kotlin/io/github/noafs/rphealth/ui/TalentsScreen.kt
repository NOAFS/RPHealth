package io.github.noafs.rphealth.ui

import io.github.noafs.rphealth.language
import io.github.noafs.rphealth.tr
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.unit.dp
import io.github.noafs.rphealth.GameViewModel
import io.github.noafs.rphealth.core.Attribute
import io.github.noafs.rphealth.core.Content
import io.github.noafs.rphealth.core.Engine
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.Region
import io.github.noafs.rphealth.core.Stat
import io.github.noafs.rphealth.core.Style
import io.github.noafs.rphealth.core.Talent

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
        key(shown) { ResetCard(model, s, region) }
        BuildCard(model, s)
    }
}

private fun guidance(engine: Engine, s: GameState): String {
    val here = engine.talents.region(s.region)
    val goal = s.goal?.let(engine.talents::talent)
    val next = engine.talents.next(s, here)
    return when {
        goal != null -> tr("Entrena en la zona de ${here.name}, camino de ${goal.name}.", "Training in the ${here.name} region, on the way to ${goal.name}.")
        next != null -> tr("Entrena en la zona de ${here.name}. Lo próximo que aprenderá es ${next.name}.", "Training in the ${here.name} region. Next to learn: ${next.name}.")
        else -> tr("Sigue perfeccionando la zona de ${here.name}.", "Still perfecting the ${here.name} region.")
    }
}

/** Las nueve zonas: cada fila, una stat principal. Se puede ir de una a cualquier otra. */
@Composable
private fun WorldMap(engine: Engine, s: GameState, shown: String, onPick: (String) -> Unit) {
    val content = engine.content
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Attribute.entries.forEach { main ->
            Text(main.label(language), style = MaterialTheme.typography.labelMedium, color = Palette.muted)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                content.regions.filter { it.main == main }.forEach { r ->
                    val level = engine.talents.level(s, r.id)
                    val border = when (r.id) { shown -> Palette.parchment; s.region -> Palette.ochre; else -> Palette.line }
                    Surface(
                        Modifier.weight(1f).border(2.dp, border, pixelCorners).selectable(r.id == shown, role = Role.Tab) { onPick(r.id) },
                        shape = pixelCorners, color = Palette.card,
                    ) {
                        Column(Modifier.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Portrait(Outfit(iconOf(content, r), s.figure), Modifier.size(48.dp, 44.dp))
                            Label(r.title(s.figure))
                            Text(
                                if (r.id !in s.regions) tr("Sin pisar", "Unvisited") else tr("Nivel $level", "Level $level"),
                                style = MaterialTheme.typography.labelSmall, color = if (r.id == s.region) Palette.ochre else Palette.muted,
                            )
                        }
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
        Muted(tr("${r.style.label(language)}: ventaja contra ${beaten(r)}. Pega con ${callingText(r)}.", "${r.style.label(language)}: advantage against ${beaten(r)}. Hits with ${callingText(r)}."))
        if (progress != null) {
            Bar(tr("Nivel $level", "Level $level"), tr("${progress.learned.size} de ${r.talents.size} talentos", "${progress.learned.size} of ${r.talents.size} talents"), talents.toNextLevel(progress), Palette.moss)
        }
        TalentTree(model.engine, s, r, picked, onPick)
        val t = picked?.let(talents::talent) ?: talents.next(s, r) ?: r.talents.first()
        TalentDetail(model, s, r, t)
        val habit = habitText(model.engine.content, r)
        Muted(tr("Sube ganando combates mientras entrena aquí. Cada victoria vale el doble los días que $habit.", "Rises by winning fights while training here. Each win is worth double on days when you $habit."))
        if (r.id == s.region) {
            if (talents.isHabitDone(r, s.days[model.today()])) Text(tr("Hoy ya lo has hecho: las victorias valen el doble.", "Done for today: wins are worth double."), color = Palette.moss, style = MaterialTheme.typography.bodyMedium)
            else {
                val wins = s.days[model.today()]?.owed?.get(r.id)?.wins ?: 0
                Muted(tr("Hoy todavía no.", "Not yet today.") + when (wins) {
                    0 -> ""
                    1 -> tr(" Si lo haces, la victoria que lleva hoy también valdrá el doble.", " Once you do, today's win will be worth double too.")
                    else -> tr(" Si lo haces, las $wins victorias que lleva hoy también valdrán el doble.", " Once you do, today's $wins wins will be worth double too.")
                })
            }
        }
        if (level == 0) {
            val wins = model.engine.content.rules.firstTalentWins
            Muted(tr("El primer talento se aprende con unas $wins victorias de las que valen el doble, o ${wins * 2} de las otras. Un jefe cuenta más.", "The first talent takes about $wins wins worth double, or ${wins * 2} of the others. A boss counts for more."))
        }
        if (r.id == s.region) {
            Text(tr("Entrenando aquí", "Training here"), color = Palette.ochre, style = MaterialTheme.typography.bodyMedium)
        } else {
            MainButton(tr("Entrenar aquí", "Train here")) { val now = model.now(); model.manage { trainIn(it, r.id, now) } }
            if (progress == null) Muted(tr("Empieza de cero en esta zona y conserva todo lo demás.", "Starts from scratch in this region and keeps everything else."))
        }
    }
}

private fun beaten(r: Region) = Style.entries.first { r.style.beats(it) }.label(language).lowercase()

private fun depth(r: Region, t: Talent): Int = if (t.requires.isEmpty()) 0 else 1 + t.requires.minOf { id -> depth(r, r.talents.first { it.id == id }) }

@Composable
private fun TalentTree(engine: Engine, s: GameState, r: Region, picked: String?, onPick: (String) -> Unit) {
    val known = s.regions[r.id]?.learned.orEmpty().toSet()
    val active = engine.loadout(s).talents.map { it.id }.toSet()
    val rows = r.talents.groupBy { depth(r, it) }.toSortedMap().values.toList()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val nodeWidth = minOf(104.dp, (maxWidth - 16.dp) / 3)
        val nodeHeight = 50.dp
        val rowHeight = 70.dp
        val centers = rows.flatMapIndexed { y, row -> row.mapIndexed { x, t -> t.id to (maxWidth * ((x + 0.5f) / row.size) to rowHeight * y.toFloat() + nodeHeight / 2) } }.toMap()
        Canvas(Modifier.fillMaxWidth().height(rowHeight * (rows.size - 1).toFloat() + nodeHeight)) {
            for (t in r.talents) for (from in t.requires) {
                val (ax, ay) = centers.getValue(from)
                val (bx, by) = centers.getValue(t.id)
                pixelLine(if (from in known && t.id in known) Palette.moss else Palette.line, Offset(ax.toPx(), ay.toPx()), Offset(bx.toPx(), by.toPx()), 3.dp.toPx())
            }
        }
        for (t in r.talents) {
            val (x, y) = centers.getValue(t.id)
            val state = when (t.id) { in active -> tr("activo", "active"); in known -> tr("aprendido", "learned"); s.goal -> tr("meta", "goal"); else -> tr("sin aprender", "not learned") }
            val border = when { t.id == picked -> Palette.parchment; t.id == s.goal -> Palette.ochre; t.id in known -> Palette.moss; else -> Palette.line }
            Surface(
                Modifier.offset(x - nodeWidth / 2, y - nodeHeight / 2).width(nodeWidth).height(nodeHeight)
                    .border(2.dp, border, pixelCorners)
                    .selectable(t.id == picked, role = Role.Button) { onPick(t.id) }
                    .semantics { contentDescription = "${t.name}, $state" },
                shape = pixelCorners,
                color = if (t.id in active) Palette.moss else Palette.card,
                contentColor = if (t.id in active) Palette.onAccent else if (t.id in known) Palette.parchment else Palette.muted,
            ) {
                Box(Modifier.padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                    Label(t.name, lines = 2)
                }
            }
        }
    }
    Muted(tr("En verde, los que lleva al combate. Con borde verde, los que sabe.", "In green, the ones carried into combat. With a green border, the ones known."))
}

@Composable
private fun TalentDetail(model: GameViewModel, s: GameState, r: Region, t: Talent) {
    val engine = model.engine
    val isKnown = t.id in s.regions[r.id]?.learned.orEmpty()
    val build = s.build()
    val buildName = mixName(s.activeBuild ?: 0)
    Text(t.name, style = MaterialTheme.typography.titleMedium)
    Body(talentText(t))
    if (t.isSeen) Muted(tr("Se ve en el dibujo, sea de la clase que sea.", "Shows on the drawing, whatever the class."))
    if (t.isOffhand) Muted(tr("Va en la otra mano. Con un arma a dos manos la guarda: en vez de esto, esa arma pega un ${gain(engine)}$percentSign más, y no se acumula con otro así.", "Goes in the off hand. With a two-handed weapon it is put away: instead of this, that weapon hits ${gain(engine)}$percentSign harder, and it doesn't stack with another like it."))
    when {
        !isKnown && t.id == s.goal -> {
            val steps = engine.talents.pathTo(t.id, s.regions[r.id]?.learned.orEmpty().toSet()).size
            Text(if (steps == 1) tr("Es la meta. Lo aprende en el próximo nivel.", "This is the goal. Learned at the next level.") else tr("Es la meta. Faltan $steps niveles.", "This is the goal. $steps levels to go."), color = Palette.ochre, style = MaterialTheme.typography.bodyMedium)
        }
        !isKnown -> SideButton(tr("Marcar como meta", "Set as goal")) { val now = model.now(); model.manage { aimFor(it, t.id, now) } }
        build == null -> Muted(if (t in engine.loadout(s).talents) tr("Lo lleva puesto.", "In use.") else tr("Lo sabe, pero ahora prefiere otros.", "Known, but others are preferred right now."))
        t.id in build.talents -> SideButton(tr("Quitar de $buildName", "Remove from $buildName")) { model.manage { toggleTalent(it, t.id) } }
        else -> {
            val isFull = build.talents.size >= engine.talents.slots(engine.heroLevel(s))
            SideButton(tr("Fijar en $buildName", "Pin to $buildName"), enabled = !isFull) { model.manage { toggleTalent(it, t.id) } }
            if (isFull) Muted(tr("La mezcla está llena. Quita otro antes.", "The mix is full. Remove another first."))
        }
    }
}

private fun mixName(i: Int) = tr("Mezcla ${i + 1}", "Mix ${i + 1}")

fun talentText(t: Talent): String {
    val effects = t.effects.map { (stat, v) -> "${statName(stat)} ${percent(v)}" }
    val text = t.text?.let { all ->
        t.specials.fold(all) { text, sp -> text.replace("{${sp.type}}", "${number(sp.value * 100)}$percentSign").replace("{#${sp.type}}", number(sp.value)) }
    }
    return listOfNotNull(text, effects.joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { null }?.let { "$it." }).joinToString(" ")
}

@Composable
private fun BuildCard(model: GameViewModel, s: GameState) {
    val engine = model.engine
    val active = engine.loadout(s).talents
    val slots = engine.talents.slots(engine.heroLevel(s))
    val fixed = s.build()?.talents.orEmpty()
    Card(tr("Lo que lleva al combate", "Carried into combat")) {
        Muted(tr("Sabe ${engine.talents.learned(s).size} talentos y puede llevar $slots a la vez. El límite crece con su nivel. Cambiar es gratis.", "Knows ${engine.talents.learned(s).size} talents and can carry $slots at once. The limit grows with level. Changing is free."))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice(tr("Elige ${s.heroName}", "Hero's choice"), s.activeBuild == null) { model.manage { useBuild(it, null) } }
            repeat(BUILDS) { i ->
                Choice(mixName(i), s.activeBuild == i) { model.manage { useBuild(it, i) } }
            }
        }
        if (s.activeBuild != null) Muted(tr("Toca un talento aprendido del mapa para fijarlo aquí. Los huecos libres los llena ${s.heroName}.", "Tap a learned talent on the map to pin it here. The hero fills the free slots."))
        active.forEach { t ->
            Column {
                Body(tr("${t.name}, ${engine.talents.regionOf(t.id)?.name}${if (t.id in fixed) " (fijado)" else ""}", "${t.name}, ${engine.talents.regionOf(t.id)?.name}${if (t.id in fixed) " (pinned)" else ""}"))
                Muted(talentText(t))
            }
        }
    }
}
