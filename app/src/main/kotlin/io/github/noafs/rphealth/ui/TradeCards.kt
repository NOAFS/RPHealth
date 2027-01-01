package io.github.noafs.rphealth.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.noafs.rphealth.GameViewModel
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.Slot
import io.github.noafs.rphealth.core.Weight
import io.github.noafs.rphealth.language
import io.github.noafs.rphealth.tr

@Composable
fun StoreCard(model: GameViewModel, s: GameState) {
    val content = model.engine.content
    val kept = model.engine.trades.materials(s).filter { it.id in s.store }
    if (kept.isEmpty()) return
    Card(tr("Almacén", "Storehouse")) {
        kept.chunked(2).forEach { pair ->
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
        val missing = listOf(Slot.ARMADURA, Slot.BOTAS).filter { it !in s.keeps && s.gear[it]?.weight != asked }
        if (missing.isNotEmpty()) Muted(tr("Aún no lo lleva todo de ${asked.cloth(language).lowercase()}: se cambiará cuando encuentre algo que merezca la pena, o se lo hagan en el poblado.", "Not everything is ${asked.cloth(language).lowercase()} yet: it will change when something worthwhile turns up or the village makes it."))
        s.keeps.keys.forEach { slot -> Muted(if (slot == Slot.ARMADURA) tr("La armadura la has elegido tú arriba, así que esto no la cambia.", "You chose the armor above, so this doesn't change it.") else tr("Las botas las has elegido tú arriba, así que esto no las cambia.", "You chose the boots above, so this doesn't change them.")) }
        Muted(tr("Las armas también pesan. Las ligeras pegan rápido y flojo; las pesadas, lento y fuerte.", "Weapons have weight too. Light ones hit fast and soft; heavy ones, slow and hard."))
    }
}
