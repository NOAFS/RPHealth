package io.github.noafs.andanza.ui

import androidx.activity.compose.BackHandler
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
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
import io.github.noafs.andanza.GameViewModel
import io.github.noafs.andanza.core.Content
import io.github.noafs.andanza.core.GameState
import io.github.noafs.andanza.core.HeroType
import io.github.noafs.andanza.core.Stat
import io.github.noafs.andanza.data.Save
import kotlin.math.abs
import kotlin.math.roundToInt

enum class Tab(val label: String, val icon: String) {
    CAMINO("Camino", "camino"), HEROE("Héroe", "heroe"), TALENTOS("Talentos", "talentos"), POBLADO("Poblado", "poblado"), CRONICA("Crónica", "cronica")
}

@Composable
fun GameApp(model: GameViewModel) {
    val save by model.save.collectAsStateWithLifecycle()
    val current = save
    Surface(Modifier.fillMaxSize()) {
        when {
            current == null -> Box(Modifier.fillMaxSize())
            current.game == null -> ChooseHero(model.engine.content, model::start)
            else -> Game(model, current, current.game)
        }
    }
}

@Composable
private fun Game(model: GameViewModel, save: Save, state: GameState) {
    var tab by rememberSaveable { mutableStateOf(Tab.CAMINO) }
    var settings by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = settings || tab != Tab.CAMINO) { if (settings) settings = false else tab = Tab.CAMINO }

    Scaffold(
        bottomBar = {
            Row(Modifier.fillMaxWidth().background(Palette.card).drawBehind { drawRect(Palette.line, size = Size(size.width, 2.dp.toPx())) }.navigationBarsPadding()) {
                Tab.entries.forEach { t ->
                    val selected = t == tab && !settings
                    NavItem(t.label, t.icon, selected) { tab = t; settings = false }
                }
            }
        },
    ) { padding ->
        // Cada pantalla conserva su propio desplazamiento y empieza arriba.
        key(tab, settings) {
            Column(
                Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding()).statusBarsPadding().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (settings) "Ajustes" else tab.label, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = { settings = !settings }) { Text(if (settings) "Cerrar" else "Ajustes") }
                }
                val width = Modifier.widthIn(max = 640.dp)
                if (settings) {
                    SettingsScreen(model, save, width)
                } else when (tab) {
                    Tab.CAMINO -> AdventureScreen(model, save, state, width, openChronicle = { tab = Tab.CRONICA })
                    Tab.HEROE -> HeroScreen(model, state, width)
                    Tab.TALENTOS -> TalentsScreen(model, state, width)
                    Tab.POBLADO -> VillageScreen(model, save, state, width)
                    Tab.CRONICA -> ChronicleScreen(state, width)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ChooseHero(content: Content, start: (String) -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(content.heroes.first().id) }
    Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.weight(1f).widthIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("¿Quién se pone en camino?", style = MaterialTheme.typography.headlineSmall)
            Body("Tu héroe avanza solo. Lo que caminas, entrenas y duermes lo hace más fuerte y le da energía para seguir.")
            content.heroes.forEach { hero -> HeroOption(content, hero, hero.id == chosen) { chosen = hero.id } }
            Muted("Esto solo decide el aspecto y por dónde empieza. Después podrá aprender de todas las zonas.")
        }
        MainButton("Empezar con ${content.hero(chosen).name}", Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(16.dp)) { start(chosen) }
    }
}

@Composable
fun HeroOption(content: Content, hero: HeroType, selected: Boolean, onSelect: () -> Unit) {
    Surface(
        Modifier.fillMaxWidth().border(2.dp, if (selected) Palette.ochre else Palette.line, pixelCorners).selectable(selected, role = Role.RadioButton, onClick = onSelect),
        shape = pixelCorners,
        color = if (selected) Palette.cardHigh else Palette.card,
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Portrait(hero.id, Modifier.size(68.dp, 80.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val region = content.regions.first { it.id == hero.region }
                val first = region.talents.first()
                Text("${hero.name}, ${region.name.lowercase()}", style = MaterialTheme.typography.titleMedium)
                Body(hero.text)
                Muted("${first.name}: ${talentText(first)}")
                Muted("Le rinde más: ${region.trains}.")
            }
            PickMark(selected)
        }
    }
}

fun percent(v: Double): String = "${if (v < 0) "−" else "+"}${abs(v * 100).roundToInt()}\u00A0%"

fun statName(stat: Stat): String = when (stat) {
    Stat.HP -> "vida"
    Stat.ATTACK -> "ataque"
    Stat.DEFENSE -> "defensa"
    Stat.CRIT -> "críticos"
    Stat.DODGE -> "esquiva"
    Stat.HEAL -> "cura entre combates"
    Stat.LOOT -> "botín"
    Stat.GOLD -> "oro"
    Stat.ENERGY_COST -> "gasto de energía"
    Stat.FORGE_COST -> "coste de forja"
    Stat.REST -> "tiempo de reposo"
    Stat.DAILY_ENERGY -> "energía diaria"
    Stat.FAMILIAR -> "ayuda del familiar"
    Stat.CURSE -> "ritmo del altar"
    Stat.PROVISIONS -> "provisiones"
    Stat.PERCEPTION -> "percepción"
}
