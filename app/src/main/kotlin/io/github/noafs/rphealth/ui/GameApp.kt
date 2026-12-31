package io.github.noafs.rphealth.ui

import io.github.noafs.rphealth.chosenLanguage
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import io.github.noafs.rphealth.core.EventKind
import io.github.noafs.rphealth.core.HeroStatus
import io.github.noafs.rphealth.sound.Effect
import io.github.noafs.rphealth.sound.Track
import io.github.noafs.rphealth.language
import io.github.noafs.rphealth.tr
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import io.github.noafs.rphealth.core.Engine
import io.github.noafs.rphealth.core.Figure
import io.github.noafs.rphealth.core.Language
import androidx.activity.compose.BackHandler
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.noafs.rphealth.GameViewModel
import io.github.noafs.rphealth.core.Attribute
import io.github.noafs.rphealth.core.Content
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.HeroType
import io.github.noafs.rphealth.core.Region
import io.github.noafs.rphealth.core.Spell
import io.github.noafs.rphealth.core.SpellEffect
import io.github.noafs.rphealth.core.Stat
import io.github.noafs.rphealth.data.Save
import io.github.noafs.rphealth.reading.ReadingState
import kotlin.math.abs
import kotlin.math.roundToInt

enum class Tab(private val es: String, private val en: String, val icon: String) {
    CAMINO("Camino", "Road", "camino"), HEROE("Héroe", "Hero", "heroe"), TALENTOS("Talentos", "Talents", "talentos"),
    LIBROS("Libros", "Books", "libros"), POBLADO("Poblado", "Village", "poblado"), CRONICA("Crónica", "Log", "cronica");

    val label get() = tr(es, en)
}

@Composable
fun GameApp(model: GameViewModel) {
    val save by model.save.collectAsStateWithLifecycle()
    val current = save
    val chosen by chosenLanguage.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.CAMINO) }
    var settings by rememberSaveable { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize()) {
        // Al cambiar de idioma se rehace todo, menos la pantalla en la que se está.
        key(chosen) {
            when {
                current == null -> Box(Modifier.fillMaxSize())
                chosen == null -> ChooseLanguage(model::speak)
                current.game == null -> ChooseHero(model) { id, name, figure -> tab = Tab.CAMINO; settings = false; model.start(id, name, figure) }
                else -> {
                    val reading by model.reading.collectAsStateWithLifecycle()
                    // Quien no usa la lectura no ve una pestaña vacía.
                    val tabs = if (reading is ReadingState.Connected || model.engine.hasReading(current.game)) Tab.entries else Tab.entries - Tab.LIBROS
                    Game(model, current, current.game, tabs, if (tab in tabs) tab else Tab.CAMINO, settings) { t, open -> tab = t; settings = open }
                }
            }
        }
    }
}

/** Cada sitio con su música, y un aviso cuando pasa algo bueno. El combate pone la suya mientras se ve. */
@Composable
private fun Music(model: GameViewModel, s: GameState, tab: Tab?) {
    val place = model.engine.place(s.stage)
    val zone = model.engine.content.zones.indexOf(place.zone)
    val isWatching = model.isWatching.collectAsStateWithLifecycle().value && tab == Tab.CAMINO
    val isCalm = model.meditation.round.collectAsStateWithLifecycle().value != null
    val track = when {
        // Para meditar, silencio.
        isCalm -> null
        isWatching -> Track("combate", shift = ZONE_SHIFTS[zone % ZONE_SHIFTS.size] / 2, speed = if (place.isBoss) 1.15 else 1.0)
        tab == Tab.POBLADO -> Track("poblado")
        s.status != HeroStatus.FIGHTING -> Track("campamento")
        else -> Track("camino", ZONE_SHIFTS[zone % ZONE_SHIFTS.size])
    }
    LaunchedEffect(track) { model.sound.scene(track) }
    var known by remember { mutableStateOf(s.chronicle.lastOrNull()?.time ?: 0) }
    LaunchedEffect(s.chronicle) {
        if (s.chronicle.any { it.time > known && it.kind in GOOD_NEWS }) model.sound.play(Effect.NEWS)
        known = maxOf(known, s.chronicle.lastOrNull()?.time ?: 0)
    }
}

/** En semitonos. Cada zona suena algo más alta o más baja que la de antes. */
private val ZONE_SHIFTS = listOf(0, -3, 2, -5, 4, -2)
private val GOOD_NEWS = setOf(EventKind.LEVEL, EventKind.LEARN, EventKind.VILLAGE, EventKind.SPELL, EventKind.RELIC, EventKind.SECRET, EventKind.ALLY, EventKind.NEIGHBOR, EventKind.FAMILIAR)

/** Lo primero que se ve. Está en los dos idiomas porque aún no se sabe cuál es el suyo. */
@Composable
private fun ChooseLanguage(pick: (Language) -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Idioma\nLanguage", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Language.entries.forEach { l -> MainButton(l.label, Modifier.widthIn(max = 320.dp).fillMaxWidth()) { pick(l) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Game(model: GameViewModel, save: Save, state: GameState, tabs: List<Tab>, tab: Tab, settings: Boolean, go: (Tab, Boolean) -> Unit) {
    Music(model, state, tab.takeUnless { settings })
    // El edificio cuya ficha está abierta.
    var building by rememberSaveable(tab, settings) { mutableStateOf<String?>(null) }
    // En Héroe, si se mira su evolución en vez de su ficha.
    var growing by rememberSaveable { mutableStateOf(false) }
    fun name(t: Tab) = if (t == Tab.HEROE) state.figure.label(language) else t.label
    BackHandler(enabled = settings || tab != Tab.CAMINO) { if (settings) go(tab, false) else go(Tab.CAMINO, false) }

    Scaffold(
        bottomBar = {
            Row(Modifier.fillMaxWidth().background(Palette.card).drawBehind { drawRect(Palette.line, size = Size(size.width, 2.dp.toPx())) }.navigationBarsPadding()) {
                tabs.forEach { t ->
                    val selected = t == tab && !settings
                    NavItem(name(t), t.icon, selected) { go(t, false) }
                }
            }
        },
    ) { padding ->
        // Cada pantalla conserva su propio desplazamiento y empieza arriba. Ajustes es una sola: al desconectar la lectura
        // desaparece la pestaña Libros y, si se venía de ella, la de debajo cambia sin que tenga que notarse.
        key(if (settings) null else tab) {
            Column(
                Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding()).statusBarsPadding().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (settings) tr("Ajustes", "Settings") else name(tab), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    if (settings) TextButton(onClick = { go(tab, false) }) { Text(tr("Cerrar", "Close")) }
                    else IconButton(onClick = { go(tab, true) }, Modifier.semantics { contentDescription = tr("Ajustes", "Settings") }) {
                        SpriteImage(gear, MaterialTheme.colorScheme.primary.let { Tint(it, it, it) }, Modifier.size(28.dp))
                    }
                }
                val width = Modifier.widthIn(max = 640.dp)
                if (settings) {
                    SettingsScreen(model, save, width)
                } else when (tab) {
                    Tab.CAMINO -> AdventureScreen(model, save, state, width, openChronicle = { go(Tab.CRONICA, false) }, openGrowth = { growing = true; go(Tab.HEROE, false) })
                    Tab.HEROE -> {
                        FlowRow(width.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Choice(tr("Ficha", "Sheet"), !growing) { growing = false }
                            Choice(tr("Evolución", "Progress"), growing) { growing = true }
                        }
                        if (growing) GrowthScreen(model.engine, state, width) else HeroScreen(model, state, width)
                    }
                    Tab.TALENTOS -> TalentsScreen(model, state, width)
                    Tab.LIBROS -> BooksScreen(model, state, width)
                    Tab.POBLADO -> VillageScreen(model, save, state, width) { building = it }
                    Tab.CRONICA -> ChronicleScreen(model.engine, state, width)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        building?.let { id ->
            Box(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding()).statusBarsPadding(), contentAlignment = Alignment.BottomCenter) {
                // Deja ver la parte de arriba del valle, y se puede tocar otro edificio sin cerrar esta ficha.
                key(id) { BuildingSheet(model, state, id, Modifier.widthIn(max = 640.dp).fillMaxHeight(0.62f).wrapContentHeight(Alignment.Bottom)) { building = null } }
            }
        }
    }
}

@Composable
private fun ChooseHero(model: GameViewModel, start: (String, String, Figure) -> Unit) {
    val content = model.engine.content
    var restoring by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = restoring) { restoring = false }
    if (restoring) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp).widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(tr("Recuperar una partida", "Restore a game"), style = MaterialTheme.typography.headlineSmall)
            SaveCards(model, hasGame = false)
            LinkButton(tr("Empezar una nueva", "Start a new one")) { restoring = false }
        }
        return
    }
    var chosen by rememberSaveable { mutableStateOf(content.heroes.first().id) }
    var figure by rememberSaveable { mutableStateOf(Figure.HERO) }
    var name by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.weight(1f).widthIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(tr("¿Quién se pone en camino?", "Who is setting out?"), style = MaterialTheme.typography.headlineSmall)
            Body(tr("Tu personaje avanza por su cuenta. Caminar le da energía, dormir le da vida, y entrenar, correr o meditar le dan más fuerza.", "Your hero travels alone. Walking gives them energy, sleeping gives them health, and training, running or meditating make them stronger."))
            LinkButton(tr("Ya tengo una partida guardada", "I already have a saved game")) { restoring = true }
            FigureChoice(figure) { figure = it }
            content.heroes.forEach { hero -> HeroOption(content, hero, figure, hero.id == chosen) { chosen = hero.id } }
            Muted(tr("Esto decide el aspecto, el recurso con el que pelea y por dónde empieza. Después podrá aprender de todas las zonas.", "This decides the look, the resource they fight with and the starting region. Later they can learn from every region."))
        }
        Column(Modifier.widthIn(max = 640.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NameField(name) { name = it }
            MainButton(tr("Empezar", "Start"), Modifier.fillMaxWidth(), enabled = name.isNotBlank()) { start(chosen, name, figure) }
        }
    }
}

@Composable
private fun NameField(name: String, onChange: (String) -> Unit) = OutlinedTextField(
    name, { onChange(it.take(Engine.MAX_NAME)) }, Modifier.widthIn(max = 640.dp).fillMaxWidth(),
    label = { Text(tr("Nombre", "Name")) }, singleLine = true, shape = pixelCorners,
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
)

/** Va dentro de la ficha de quien cambia de nombre. [onSave] puede recibir un texto vacío si [canBeEmpty]: vuelve al de siempre. */
@Composable
fun RenameBox(current: String, canBeEmpty: Boolean, onSave: (String) -> Unit, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(current.take(Engine.MAX_NAME)) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NameField(name) { name = it }
        if (canBeEmpty) Muted(tr("Si lo dejas vacío, vuelve a su nombre de siempre.", "Leave it empty to go back to the original name."))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SideButton(tr("Guardar", "Save"), enabled = canBeEmpty || name.isNotBlank()) { onClose(); onSave(name) }
            TextButton(onClick = onClose) { Text(tr("Cancelar", "Cancel")) }
        }
    }
}

/** Héroe o heroína. Solo cambia el dibujo y las palabras, y se puede cambiar cuando se quiera. */
@Composable
fun FigureChoice(figure: Figure, onPick: (Figure) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Figure.entries.forEach { Choice(it.label(language), it == figure) { onPick(it) } } }
    Muted(tr("Solo cambia el dibujo. Pelean igual, y puedes cambiarlo cuando quieras.", "Only the drawing changes. They fight the same, and you can switch whenever you like."))
}

@Composable
fun HeroOption(content: Content, hero: HeroType, figure: Figure, selected: Boolean, onSelect: () -> Unit) {
    Surface(
        Modifier.fillMaxWidth().border(2.dp, if (selected) Palette.ochre else Palette.line, pixelCorners).selectable(selected, role = Role.RadioButton, onClick = onSelect),
        shape = pixelCorners,
        color = if (selected) Palette.cardHigh else Palette.card,
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Portrait(Outfit(hero.id, figure), Modifier.size(68.dp, 80.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val region = content.regions.first { it.id == hero.region }
                val first = region.talents.first()
                Text(region.title(figure), style = MaterialTheme.typography.titleMedium)
                Body(hero.text)
                Muted(hero.fighting.text)
                Muted("${first.name}: ${talentText(first)}")
                Muted(resourceText(content, hero))
                Muted(callingText(region))
                Body(tr("Aprende el doble de rápido los días que ${habitText(content, region)}.", "Learns twice as fast on days when you ${habitText(content, region)}."))
            }
            PickMark(selected)
        }
    }
}

/** «meditas 10 minutos»: lo que hay que hacer un día para que las victorias en [r] valgan enteras. */
fun habitText(content: Content, r: Region): String {
    val much = content.rules.habitDone.getValue(content.habit(r)).toInt()
    return when (r.main) {
        Attribute.FUERZA -> tr("haces $much minutos de ejercicio", "exercise for $much minutes")
        Attribute.AGILIDAD -> tr("corres $much minutos", "run for $much minutes")
        Attribute.INTELIGENCIA -> tr("meditas $much minutos", "meditate for $much minutes")
    }
}

/** «Golpe brutal: un golpe extra...» */
fun skillText(content: Content, hero: HeroType): String = "${hero.skill.name}: ${techniqueText(content, hero, hero.skill).replaceFirstChar { it.lowercase() }}"

/** Quien no hace magia no lanza rayos: da golpes. */
fun techniqueText(content: Content, hero: HeroType, t: Spell): String {
    val much = "${(t.value * 100).roundToInt()}$percentSign"
    return if (t.effect == SpellEffect.BOLT && !content.resource(hero).casts) tr("Un golpe extra del $much de su ataque que ignora la defensa.", "An extra blow worth $much of their attack that ignores defense.") + besides(t)
    else spellText(t)
}

fun resourceText(content: Content, hero: HeroType) = "${content.resource(hero).name}. ${skillText(content, hero)}"

/** En español, el signo va separado. */
val percentSign get() = tr("\u00A0%", "%")

fun percent(v: Double): String = "${if (v < 0) "−" else "+"}${abs(v * 100).roundToInt()}$percentSign"

fun statName(stat: Stat): String = when (stat) {
    Stat.HP -> tr("vida", "health")
    Stat.ATTACK -> tr("ataque", "attack")
    Stat.DEFENSE -> tr("defensa", "defense")
    Stat.CRIT -> tr("críticos", "critical hits")
    Stat.DODGE -> tr("esquiva", "dodge")
    Stat.HEAL -> tr("cura entre combates", "healing between fights")
    Stat.LOOT -> tr("botín", "loot")
    Stat.GOLD -> tr("oro", "gold")
    Stat.ENERGY_COST -> tr("gasto de energía", "energy use")
    Stat.FORGE_COST -> tr("coste de forja", "forging cost")
    Stat.REST -> tr("tiempo de reposo", "resting time")
    Stat.CURSE -> tr("ritmo del altar", "altar pace")
    Stat.PROVISIONS -> tr("provisiones", "provisions")
    Stat.PERCEPTION -> tr("percepción", "perception")
}
