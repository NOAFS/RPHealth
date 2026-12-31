package io.github.noafs.rphealth.ui

import io.github.noafs.rphealth.core.Move
import io.github.noafs.rphealth.language
import io.github.noafs.rphealth.tr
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
import io.github.noafs.rphealth.GameViewModel
import io.github.noafs.rphealth.core.Affinity
import io.github.noafs.rphealth.core.Attribute
import io.github.noafs.rphealth.core.Engine
import io.github.noafs.rphealth.core.ForgeFocus
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.Item
import io.github.noafs.rphealth.core.Region
import io.github.noafs.rphealth.core.Slot
import io.github.noafs.rphealth.core.Stance
import kotlin.math.roundToInt

private fun source(a: Attribute, s: GameState) = when (a) {
    Attribute.FUERZA -> tr("Sube con tu ejercicio: ", "Rises with your exercise: ") + (s.exercise.joinToString { it.label(language).lowercase() }.ifEmpty { tr("ninguno elegido", "none chosen") }) + tr(". Da algo de defensa.", ". Adds some defense.")
    Attribute.AGILIDAD -> tr("Sube corriendo. Da críticos, esquiva y percepción.", "Rises by running. Adds critical hits, dodge and perception.")
    Attribute.INTELIGENCIA -> tr("Sube meditando. Cura mejor y ayuda a identificar.", "Rises by meditating. Improves healing and helps to identify.")
}

/** «Fuerza y Agilidad». */
fun callingText(r: Region) = listOfNotNull(r.main, r.second).joinToString(tr(" y ", " and ")) { it.label(language) }.replace(" y I", " e I")

@Composable
fun HeroScreen(model: GameViewModel, s: GameState, modifier: Modifier) {
    val engine = model.engine
    val content = engine.content
    val hero = content.hero(s.heroId)
    var choosing by rememberSaveable { mutableStateOf(false) }
    // De quién se está cambiando el nombre. Vacío es el héroe.
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Portrait(hero.id, Modifier.size(112.dp, 120.dp), engine.loadout(s).seen)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("${s.heroName}, nivel ${engine.heroLevel(s)}", "${s.heroName}, level ${engine.heroLevel(s)}"), style = MaterialTheme.typography.titleMedium)
                    Muted("${engine.stats.calling(s).name}: ${callingText(engine.stats.calling(s))}")
                    Body(tr("Entrena en la zona de ${engine.talents.region(s.region).name}.", "Training in the ${engine.talents.region(s.region).name} region."))
                }
            }
            Bar(tr("Experiencia", "Experience"), "${(engine.stats.progress(s) * 100).toInt()}$percentSign", engine.stats.progress(s), Palette.ochre, tr("Solo se gana combatiendo.", "Only earned by fighting."))
            if (renaming == "") RenameBox(s.heroName, canBeEmpty = false, onSave = { name -> model.manage { nameHero(it, name) } }) { renaming = null }
            else LinkButton(tr("Cambiar nombre", "Rename")) { renaming = "" }
            LinkButton(if (choosing) tr("Dejarlo como está", "Leave it as it is") else tr("Cambiar de personaje", "Change character")) { choosing = !choosing }
            if (choosing) content.heroes.forEach { h ->
                HeroOption(content, h, h.id == s.heroId) {
                    // Con el personaje nuevo se pelea ya, sin esperar a que toque.
                    val now = model.now()
                    if (h.id != s.heroId) model.manage { advance(hurry(chooseHero(it, h.id), now), now) }
                    choosing = false
                }
            }
        }
        StatsCard(model, s)
        Card(tr("En combate", "In combat")) {
            Body(hero.fighting.text)
            val f = engine.heroFighter(s)
            f.resource?.let {
                Text(it.name, style = MaterialTheme.typography.bodyMedium, color = resourceColor(it.id))
                Muted("${it.text} ${skillText(content, hero)}")
            }
            MoveList(tr("Sus golpes: usa el que pide cada momento", "Attacks: uses the one each moment calls for"), hero.moves)
            MoveList(tr("Con la luna llena", "Under the full moon"), hero.forms)
            val best = s.fletching?.let { ". " + tr("Las mejora el Artesano", "Improved by the Artisan") }.orEmpty()
            MoveList(tr("Flechas especiales: ${rareText(engine, s)}", "Special arrows: ${rareText(engine, s)}") + best, hero.rare)
            StatRow(tr("Vida de hoy", "Health today"), tr("${number(f.maxHp)}, al ${percentOf(engine.life(s))} por lo dormido", "${number(f.maxHp)}, at ${percentOf(engine.life(s))} from sleep"))
            StatRow(tr("Ataque", "Attack"), number(f.attack))
            StatRow(tr("Defensa", "Defense"), number(f.defense))
            StatRow(tr("Golpe crítico", "Critical hit"), "${(f.crit * 100).roundToInt()}$percentSign")
            StatRow(tr("Percepción", "Perception"), "${(engine.perception(s) * 100).roundToInt()}$percentSign")
            StatRow(tr("Esquiva", "Dodge"), "${(f.dodge * 100).roundToInt()}$percentSign")
        }
        Card(tr("Armas", "Weapons")) {
            val now = engine.weaponFor(s, engine.monsterAt(s.stage).style)
            if (s.weapons.isEmpty()) Muted(tr("Nada todavía. Las irá encontrando.", "Nothing yet. They will turn up."))
            s.weapons.values.sortedByDescending { engine.attack(s, it) }.forEach { w ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ItemIcon(engine, w)
                    Column(Modifier.weight(1f)) {
                        Text(engine.gearName(w), style = MaterialTheme.typography.bodyMedium, color = rarityColors[w.rarity])
                        Muted(listOfNotNull(engine.weaponWeight(s, w).label(language).lowercase(), engine.hybridNote(w), content.rarities[w.rarity].name.lowercase()).joinToString(", ").replaceFirstChar { it.uppercase() })
                        AffinityNote(engine, s, w)
                        AuraNote(engine, s, w)
                    }
                    if (w == now) Text(tr("En uso", "In use"), color = Palette.moss, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Muted(tr("Usa la que más conviene contra cada enemigo, contando lo bien que la maneja. Forja: +${s.temper[Slot.ARMA] ?: 0} para todas.${s.enchants[Slot.ARMA]?.let { " Encanto: +$it." }.orEmpty()}", "Uses whichever works best against each enemy, counting how well they handle it. Forging: +${s.temper[Slot.ARMA] ?: 0} for all of them.${s.enchants[Slot.ARMA]?.let { " Enchantment: +$it." }.orEmpty()}"))
        }
        Card(tr("Equipo", "Gear")) {
            Slot.entries.filter { it != Slot.ARMA }.forEach { slot ->
                val item = s.gear[slot]
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (item != null) ItemIcon(engine, item)
                    Column(Modifier.weight(1f)) {
                        Text(item?.let(engine::gearName) ?: tr("Nada todavía", "Nothing yet"), style = MaterialTheme.typography.bodyMedium, color = item?.let { rarityColors[it.rarity] } ?: Palette.muted)
                        Muted(item?.let { "${it.weight?.cloth(language) ?: slot.label(language)}, ${content.rarities[it.rarity].name.lowercase()}" } ?: slot.label(language))
                        if (item != null) AuraNote(engine, s, item)
                    }
                    if (item != null) Column(horizontalAlignment = Alignment.End) {
                        Body("+${s.temper[slot] ?: 0}")
                        s.enchants[slot]?.let { Muted(tr("Encanto +$it", "Enchant +$it")) }
                    }
                }
            }
            Muted(tr("Se equipa y se forja solo. El tope de forja ahora es +${engine.temperCap(s)} y sube con tu nivel.", "Equipped and forged automatically. The forging limit is now +${engine.temperCap(s)} and rises with your level."))
        }
        RetinueCard(engine, s)
        WeightCard(model, s)
        UnknownCard(model, s)
        CraftsCard(model, s)
        if (s.familiars.isNotEmpty()) Card(tr("Familiares", "Familiars")) {
            content.familiars.filter { it.id in s.familiars }.forEach { f ->
                val active = engine.activeFamiliar(s)?.id == f.id
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    familiarSprites[f.id]?.let { SpriteImage(it, plainTint, Modifier.size(40.dp)) }
                    Column(Modifier.weight(1f)) {
                        val level = engine.familiarLevel(s.familiars.getValue(f.id))
                        Body(tr("${engine.familiarName(s, f)}, nivel $level", "${engine.familiarName(s, f)}, level $level"))
                        Muted("${f.text} ${statName(f.stat).replaceFirstChar { it.uppercase() }} ${percent(f.perLevel * level)}.")
                    }
                    CompanionButtons(engine.familiarName(s, f), active, onRename = { renaming = f.id }) { model.manage { it.copy(familiarChoice = f.id) } }
                }
                if (renaming == f.id) RenameBox(engine.familiarName(s, f), canBeEmpty = true, onSave = { name -> model.manage { rename(it, f.id, name) } }) { renaming = null }
            }
        }
        if (s.allies.isNotEmpty()) Card(tr("Aliados", "Allies")) {
            Muted(tr("Pelean a su lado y suben ganando combates. Va uno cada vez, además del familiar.", "They fight alongside the hero and level up by winning. One at a time, as well as the familiar."))
            content.allies.filter { it.id in s.allies }.forEach { a ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    SpriteImage(allySprites.getValue(a.id), allyTints.getValue(a.id), Modifier.background(Palette.backdrop, pixelCorners).padding(4.dp).size(44.dp, 52.dp))
                    Column(Modifier.weight(1f)) {
                        val level = engine.allyLevel(s.allies.getValue(a.id))
                        Body(tr("${engine.allyName(s, a)}, nivel $level", "${engine.allyName(s, a)}, level $level"))
                        Muted("${a.text} ${statName(a.stat).replaceFirstChar { it.uppercase() }} ${percent(a.perLevel * level)}.")
                    }
                    CompanionButtons(engine.allyName(s, a), engine.activeAlly(s) == a, onRename = { renaming = a.id }) { model.manage { it.copy(allyChoice = a.id) } }
                }
                if (renaming == a.id) RenameBox(engine.allyName(s, a), canBeEmpty = true, onSave = { name -> model.manage { rename(it, a.id, name) } }) { renaming = null }
            }
        }
        Card(tr("Consejos para el héroe", "Advice for the hero")) {
            Muted(tr("Opcional. Si no tocas nada, se apaña.", "Optional. If you leave it alone, they manage."))
            Body(tr("Forma de luchar", "Fighting style"))
            Choices(Stance.entries, s.stance, { it.label(language) }) { v -> model.manage { it.copy(stance = v) } }
            Muted(s.stance.text(language) + ".")
            Body(tr("Qué forjar", "What to forge"))
            Choices(ForgeFocus.entries, s.forgeFocus, { it.label(language) }) { v -> model.manage { it.copy(forgeFocus = v) } }
        }
    }
}

private fun percentOf(v: Double) = "${(v * 100).roundToInt()}$percentSign"

/** Las tres stats: lo entrenado más los puntos de nivel, que van solos a la de su clase si nadie los reparte. */
@Composable
private fun StatsCard(model: GameViewModel, s: GameState) {
    val stats = model.engine.stats
    val calling = stats.calling(s)
    Card("Stats") {
        Muted(tr("Nunca bajan. Suben entrenando y con un punto por nivel. Los puntos que no repartas van solos a ${calling.main.label(language)}.", "They never go down. They rise with training and with one point per level. Points you don't hand out go to ${calling.main.label(language)}."))
        Attribute.entries.forEach { a ->
            val points = s.attributePoints[a] ?: 0.0
            val level = stats.trained(points)
            val from = stats.pointsFor(level)
            val given = (s.given[a] ?: 0) + if (a == calling.main) stats.spare(s) else 0
            Bar(a.label(language), number(stats.of(s, a)), (points - from) / (stats.pointsFor(level + 1) - from), Palette.moss, tr("$level de entrenar y $given de nivel. ", "$level from training and $given from levels. ") + source(a, s))
            if (a != calling.main && given + stats.spare(s) > 0) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Muted(tr("Puntos de nivel aquí: $given", "Level points here: $given"), Modifier.weight(1f))
                Stepper(tr("los puntos de ${a.label(language)}", "the points in ${a.label(language)}"), given, 0..given + stats.spare(s)) { n -> model.manage { it.let { g -> this.stats.give(g, a, n) } } }
            }
        }
    }
}

/** Las stats que usa [w], cuánto se nota y qué falta para sacarle más. */
@Composable
private fun AffinityNote(engine: Engine, s: GameState, w: Item) {
    val rules = engine.content.rules
    val now = engine.affinity(s, w)
    val uses = engine.origins(w).joinToString(tr(" o ", " or "), transform = ::callingText)
    val change = (engine.affinityFactor(now) * 100).roundToInt() - 100
    Text(
        tr("Usa $uses: ", "Uses $uses: ") + when (now) {
            Affinity.LOW -> tr("pega un ${-change}$percentSign menos.", "hits ${-change}$percentSign softer.")
            Affinity.NORMAL -> tr("normal.", "normal.")
            Affinity.HIGH -> tr("pega un $change$percentSign más.", "hits $change$percentSign harder.")
        },
        style = MaterialTheme.typography.bodySmall,
        color = when (now) { Affinity.LOW -> Palette.clay; Affinity.NORMAL -> Palette.muted; Affinity.HIGH -> Palette.moss },
    )
    val (a, points) = engine.missing(s, w).minByOrNull { it.value } ?: return
    val have = engine.stats.of(s, a)
    val habit = when (a) {
        Attribute.FUERZA -> tr("haz más ejercicio", "exercise more")
        Attribute.AGILIDAD -> tr("corre más", "run more")
        Attribute.INTELIGENCIA -> tr("medita más", "meditate more")
    }
    val gain = ((rules.affinityGain - 1) * 100).roundToInt()
    Muted("${a.label(language)}, ${number(have)}${tr(" de ", " of ")}${number(have + points)}: $habit" + if (now == Affinity.LOW) tr(" y ${s.heroName} la manejará bien.", " and ${s.heroName} will handle it well.") else tr(" y pegará un $gain$percentSign más.", " and it will hit $gain$percentSign harder."))
}

/** Lo que sabe hacer sin que nadie se lo diga. */
@Composable
private fun MoveList(title: String, moves: List<Move>) {
    if (moves.isEmpty()) return
    Text(title, style = MaterialTheme.typography.labelMedium, color = Palette.muted)
    moves.forEach { m -> Column { Text(m.name, style = MaterialTheme.typography.bodyMedium); Muted(m.text) } }
}

/** Los que se levantaron y siguen al Umbrío. */
@Composable
private fun RetinueCard(engine: Engine, s: GameState) {
    if (s.raised.isEmpty()) return
    val captains = engine.captains(s)
    val all = engine.content.zones.size
    Card(tr("Séquito", "Retinue")) {
        // El guiño: seis rangos, de la E a la S.
        val rank = "EDCBAS"[captains.size * 5 / all]
        Body(tr("Rango $rank. Le siguen ${s.raised.size}, y ${captains.size} de $all son capitanes.", "Rank $rank. ${s.raised.size} follow, and ${captains.size} of $all are captains."))
        captains.forEach { z -> Muted(tr("${z.captain}, que fue ${z.boss.name}", "${z.captain}, once ${z.boss.name}")) }
        Muted(
            if (engine.follower(s) == null) tr("Ahora esperan: solo pelean si lleva el talento Séquito.", "They are waiting: they only fight if the Retinue talent is in use.")
            else tr("Cada uno que se levanta suma un poco a su golpe, y los capitanes bastante más.", "Each one that rises adds a little to their blow, and captains a good deal more."),
        )
    }
}

@Composable
private fun CompanionButtons(name: String, active: Boolean, onRename: () -> Unit, onBring: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (active) Text(tr("Contigo", "With you"), color = Palette.moss, style = MaterialTheme.typography.bodyMedium)
        else TextButton(onClick = onBring, Modifier.semantics { contentDescription = tr("Llevar a $name", "Bring $name") }) { Text(tr("Llevar", "Bring")) }
        TextButton(onClick = onRename, Modifier.semantics { contentDescription = tr("Cambiar el nombre de $name", "Rename $name") }) { Text(tr("Renombrar", "Rename")) }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Body(label); Body(value) }
}

@Composable
private fun <T> Choices(options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { Choice(label(it), it == selected) { onPick(it) } }
    }
}
