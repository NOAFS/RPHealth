package io.github.noafs.rphealth.ui

import io.github.noafs.rphealth.core.Move
import io.github.noafs.rphealth.language
import io.github.noafs.rphealth.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
                Portrait(outfit(engine, s, engine.monsterAt(s.stage).style), Modifier.size(112.dp, 120.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("${s.heroName}, nivel ${engine.heroLevel(s)}", "${s.heroName}, level ${engine.heroLevel(s)}"), style = MaterialTheme.typography.titleMedium)
                    Muted("${engine.stats.calling(s).title(s.figure)}: ${callingText(engine.stats.calling(s))}")
                    Body(tr("Entrena en la zona de ${engine.talents.region(s.region).name}.", "Training in the ${engine.talents.region(s.region).name} region."))
                }
            }
            Bar(tr("Experiencia", "Experience"), "${(engine.stats.progress(s) * 100).toInt()}$percentSign", engine.stats.progress(s), Palette.ochre, tr("Solo se gana combatiendo.", "Only earned by fighting."))
            if (renaming == "") RenameBox(s.heroName, canBeEmpty = false, onSave = { name -> model.manage { nameHero(it, name) } }) { renaming = null }
            else LinkButton(tr("Cambiar nombre", "Rename")) { renaming = "" }
            LinkButton(if (choosing) tr("Dejarlo como está", "Leave it as it is") else tr("Cambiar de personaje o de aspecto", "Change character or look")) { choosing = !choosing }
            if (choosing) FigureChoice(s.figure) { f -> model.manage { chooseFigure(it, f) } }
            if (choosing) content.heroes.forEach { h ->
                HeroOption(content, h, s.figure, h.id == s.heroId) {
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
        WeaponsCard(model, s)
        var open by rememberSaveable { mutableStateOf<Slot?>(null) }
        Card(tr("Equipo", "Gear")) {
            Slot.entries.filter { it != Slot.ARMA }.forEach { slot ->
                val item = s.gear[slot]
                val tap = if (item?.weight == null) Modifier else Modifier.clickable(onClickLabel = tr("Ver lo que tiene guardado", "See what is put away"), onClick = tapped { open = slot.takeIf { it != open } })
                Row(Modifier.fillMaxWidth().then(tap), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (item != null) ItemIcon(engine, item)
                    Column(Modifier.weight(1f)) {
                        Text(item?.let(engine::gearName) ?: tr("Nada todavía", "Nothing yet"), style = MaterialTheme.typography.bodyMedium, color = item?.let { rarityColors[it.rarity] } ?: Palette.muted)
                        Muted(item?.let { "${it.weight?.cloth(language) ?: slot.label(language)}, ${content.rarities[it.rarity].name.lowercase()}" } ?: slot.label(language))
                        if (item != null) AuraNote(engine, s, item)
                    }
                    if (item != null) Column(horizontalAlignment = Alignment.End) {
                        if (slot in s.keeps) Text(tr("Siempre", "Always"), color = Palette.ochre, style = MaterialTheme.typography.bodyMedium)
                        Body("+${s.temper[slot] ?: 0}")
                        s.enchants[slot]?.let { Muted(tr("Encanto +$it", "Enchant +$it")) }
                    }
                }
                if (open == slot && item?.weight != null) Wardrobe(model, s, slot, item)
            }
            Muted(tr("Toca la armadura o las botas para ver las que tiene guardadas y elegir cuáles lleva siempre.", "Tap the armor or the boots to see the ones put away and choose which to always wear."))
            Muted(tr("Se equipa por su cuenta, y la forja trabaja sola. El tope de forja ahora es +${engine.temperCap(s)} y sube con tu nivel.", "Equipped and forged automatically. The forging limit is now +${engine.temperCap(s)} and rises with your level."))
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
        Card(tr("Consejos para ${s.heroName}", "Advice for the hero")) {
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

/** Sus armas. Al tocar una se puede pedir que la lleve siempre. */
@Composable
private fun WeaponsCard(model: GameViewModel, s: GameState) {
    val engine = model.engine
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Card(tr("Armas", "Weapons")) {
        val now = engine.weaponFor(s, engine.monsterAt(s.stage).style)
        val canWield = engine.canWield(s)
        Muted(
            if (s.wields == null) tr("Automático: usa la que más conviene contra cada enemigo, contando lo bien que la maneja. Toca una si quieres que la lleve siempre.", "Automatic: uses whichever works best against each enemy, counting how well they handle it. Tap one to have it carried always.")
            else tr("Lleva siempre la que has elegido, sea cual sea el enemigo.", "Always carries the one you chose, whatever the enemy."),
        )
        if (!canWield) Text(tr("Tiene un arma maldita pegada: hasta que el altar la deshaga, no se puede elegir otra.", "A cursed weapon is stuck to their hand: until the altar breaks it, no other can be chosen."), style = MaterialTheme.typography.bodyMedium, color = Palette.clay)
        else if (s.wields != null) SideButton(tr("Volver a automático", "Back to automatic")) { model.manage { wield(it, null) } }
        s.weapons.entries.sortedByDescending { engine.attack(s, it.value) }.forEach { (region, w) ->
            val name = engine.gearName(w)
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = tr("Ver qué hacer con ella", "See what to do with it"), onClick = tapped { open = region.takeIf { it != open } }),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                ItemIcon(engine, w)
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.bodyMedium, color = rarityColors[w.rarity])
                    Muted(listOfNotNull(engine.weaponWeight(s, w).label(language).lowercase(), tr("a dos manos", "two-handed").takeIf { engine.isTwoHanded(w) }, engine.hybridNote(w), engine.content.rarities[w.rarity].name.lowercase()).joinToString(", ").replaceFirstChar { it.uppercase() })
                    AffinityNote(engine, s, w)
                    if (engine.twoHandGain(s, w) > 1) Text(tr("Guarda lo de la otra mano y pega un ${gain(engine)}$percentSign más.", "Puts the off hand away and hits ${gain(engine)}$percentSign harder."), style = MaterialTheme.typography.bodySmall, color = Palette.moss)
                    AuraNote(engine, s, w)
                }
                if (region == s.wields) Text(tr("Siempre", "Always"), color = Palette.ochre, style = MaterialTheme.typography.bodyMedium)
                else if (w == now) Text(tr("En uso", "In use"), color = Palette.moss, style = MaterialTheme.typography.bodyMedium)
            }
            if (open == region && region != s.wields) SideButton(tr("Llevar siempre esta", "Always carry this one"), enabled = canWield) { model.manage { wield(it, region) }; open = null }
        }
        Muted(tr("Forja: +${s.temper[Slot.ARMA] ?: 0} para todas.${s.enchants[Slot.ARMA]?.let { " Encanto: +$it." }.orEmpty()}", "Forging: +${s.temper[Slot.ARMA] ?: 0} for all of them.${s.enchants[Slot.ARMA]?.let { " Enchantment: +$it." }.orEmpty()}"))
    }
}

/** Lo que tiene de un hueco, con lo que cambiaría al ponérselo, y cuál lleva siempre. */
@Composable
private fun Wardrobe(model: GameViewModel, s: GameState, slot: Slot, worn: Item) {
    val engine = model.engine
    val canKeep = engine.canKeep(s, slot)
    val all = engine.wardrobe(s, slot)
    Column(Modifier.fillMaxWidth().padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!canKeep) Text(tr("Lleva algo maldito pegado: hasta que el altar lo deshaga, no se puede elegir.", "Something cursed is stuck on: until the altar breaks it, there is no choosing."), style = MaterialTheme.typography.bodyMedium, color = Palette.clay)
        else if (slot in s.keeps) {
            Muted(tr("Lleva siempre lo que has elegido. Si encuentra algo mejor de ${worn.weight!!.cloth(language).lowercase()}, ocupa su sitio.", "Always wears what you chose. If something better of the same kind turns up, it takes its place."))
            SideButton(tr("Volver a automático", "Back to automatic")) { model.manage { keep(it, slot, null) } }
        }
        if (all.size == 1) Muted(tr("No tiene nada más guardado. De cada peso guarda lo mejor que encuentra.", "Nothing else is put away. The best find of each weight is kept."))
        all.forEach { item ->
            val f = engine.heroFighter(s.copy(gear = s.gear + (slot to item)))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                ItemIcon(engine, item)
                Column(Modifier.weight(1f)) {
                    Text(engine.gearName(item), style = MaterialTheme.typography.bodyMedium, color = rarityColors[item.rarity])
                    Muted("${item.weight!!.cloth(language)}, ${engine.content.rarities[item.rarity].name.lowercase()}")
                    Muted(tr("Con esto: vida ${number(f.maxHp)}, defensa ${number(f.defense)}, esquiva ${percentOf(f.dodge)}.", "With this: health ${number(f.maxHp)}, defense ${number(f.defense)}, dodge ${percentOf(f.dodge)}."))
                }
                if (item == worn) Text(tr("Puesta", "Worn").let { if (slot == Slot.BOTAS) tr("Puestas", "Worn") else it }, color = Palette.moss, style = MaterialTheme.typography.bodyMedium)
            }
            if (canKeep && item.weight != s.keeps[slot]) SideButton(if (slot == Slot.BOTAS) tr("Llevar siempre estas", "Always wear these") else tr("Llevar siempre esta", "Always wear this one")) { model.manage { keep(it, slot, item.weight) } }
        }
    }
}

/** Lo que pega de más un arma a dos manos con un talento de la otra mano, en tanto por ciento. */
fun gain(engine: Engine) = ((engine.content.rules.twoHandGain - 1) * 100).roundToInt()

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
