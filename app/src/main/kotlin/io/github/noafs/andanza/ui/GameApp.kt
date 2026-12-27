package io.github.noafs.andanza.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.RadioButton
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
    CAMINO("Camino", "camino"), HEROE("Héroe", "heroe"), POBLADO("Poblado", "poblado"), CRONICA("Crónica", "cronica")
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
            NavigationBar(containerColor = Palette.card) {
                Tab.entries.forEach { t ->
                    val selected = t == tab && !settings
                    NavigationBarItem(
                        selected = selected,
                        onClick = { tab = t; settings = false },
                        icon = {
                            val color = if (selected) Palette.ochre else Palette.muted
                            SpriteImage(navIcons.getValue(t.icon), Tint(color, color, color), Modifier.size(24.dp))
                        },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(selectedTextColor = Palette.ochre, indicatorColor = Palette.cardHigh),
                    )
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
            content.heroes.forEach { hero -> HeroOption(hero, hero.id == chosen) { chosen = hero.id } }
            Muted("Podrás cambiar de héroe cuando quieras sin perder nada.")
        }
        Button(onClick = { start(chosen) }, Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(16.dp)) {
            Text("Empezar con ${content.hero(chosen).name}")
        }
    }
}

@Composable
fun HeroOption(hero: HeroType, selected: Boolean, onSelect: () -> Unit) {
    Surface(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onSelect),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) Palette.cardHigh else Palette.card,
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            SpriteImage(heroSprites.getValue(hero.id), heroTints.getValue(hero.id), Modifier.size(64.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(hero.name, style = MaterialTheme.typography.titleMedium)
                Body(hero.text)
                Muted("${hero.passive.name}: ${hero.passive.text}")
                heroModifiers(hero)?.let { Muted(it) }
            }
            RadioButton(selected, onClick = null)
        }
    }
}

/** Lista corta de ventajas y desventajas, por ejemplo "Vida +15 %, ataque −5 %". */
fun heroModifiers(hero: HeroType): String? {
    val stats = hero.modifiers.map { (stat, m) -> "${statName(stat)} ${percent(m - 1)}" }
    val training = hero.training.map { (a, m) -> "entrenar ${a.label.lowercase()} ${percent(m - 1)}" }
    return (stats + training).joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { null }
}

fun percent(v: Double): String = "${if (v < 0) "−" else "+"}${abs(v * 100).roundToInt()} %"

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
}
