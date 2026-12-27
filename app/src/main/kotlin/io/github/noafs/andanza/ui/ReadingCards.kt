package io.github.noafs.andanza.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.noafs.andanza.GameViewModel
import io.github.noafs.andanza.core.GameState
import io.github.noafs.andanza.core.Spell
import io.github.noafs.andanza.core.SpellEffect
import io.github.noafs.andanza.reading.Hardcover
import io.github.noafs.andanza.reading.ReadingProblem
import io.github.noafs.andanza.reading.ReadingState
import kotlin.math.roundToInt

@Composable
fun SpellsCard(model: GameViewModel, s: GameState) {
    val spells = model.engine.spells
    val known = spells.known(s)
    if (known.isEmpty()) return
    val active = spells.active(s)
    val slots = spells.slots(s)
    var all by remember { mutableStateOf(false) }
    Card("Hechizos") {
        Muted("Ha leído ${number(s.library.pages)} páginas y sabe ${known.size}. Lleva hasta $slots y los lanza por turno. Elige él, salvo que fijes alguno.")
        (if (all) active + (known - active.toSet()).reversed() else active).forEach { spell ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(spell.name, style = MaterialTheme.typography.bodyMedium, color = if (spell in active) Palette.sky else Palette.parchment)
                    Muted(spellText(spell))
                }
                val fixed = spell.id in s.library.chosen
                val isFull = s.library.chosen.size >= slots
                if (fixed || !isFull) TextButton(
                    onClick = { model.manage { toggleSpell(it, spell.id) } },
                    Modifier.semantics { contentDescription = "${if (fixed) "Soltar" else "Fijar"} ${spell.name}" },
                ) { Text(if (fixed) "Soltar" else "Fijar") }
            }
        }
        if (known.size > active.size) LinkButton(if (all) "Ver solo los que lleva" else "Ver todos") { all = !all }
        spells.next(s)?.let { Muted("El próximo, ${it.name}, a las ${number(it.pages)} páginas.") }
    }
}

private fun spellText(s: Spell): String {
    val much = "${(s.value * 100).roundToInt()}\u00A0%"
    return when (s.effect) {
        SpellEffect.BOLT -> "Un rayo del $much de su ataque que ignora la defensa."
        SpellEffect.HEAL -> "Recupera un $much de la vida."
        SpellEffect.SHIELD -> "El siguiente golpe del enemigo hace un $much menos."
        SpellEffect.WEAKEN -> "El enemigo pega un $much menos hasta el final."
    }
}

@Composable
fun ReadingCard(model: GameViewModel) {
    val state by model.reading.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun open(page: String) = try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page))) } catch (_: ActivityNotFoundException) { }
    when (val now = state) {
        is ReadingState.Off -> Card("Que aprenda de lo que lees") {
            var typing by remember { mutableStateOf(!model.canSignInToHardcover) }
            var key by remember { mutableStateOf("") }
            now.problem?.let { Text(problemText(it), style = MaterialTheme.typography.bodyMedium, color = Palette.clay) }
            Body("Cada página enseña hechizos, y terminar un libro da uno especial con su nombre. El progreso se lee de tu cuenta de Hardcover.")
            Muted("Solo entonces el juego usa internet. Tus datos de salud no salen del teléfono.")
            if (model.canSignInToHardcover) MainButton("Conectar con Hardcover", onClick = model::connectHardcover)
            if (typing) {
                OutlinedTextField(
                    key, { key = it }, Modifier.fillMaxWidth(), label = { Text("Clave personal de Hardcover") }, singleLine = true, shape = pixelCorners,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
                )
                SideButton("Usar esta clave", enabled = key.isNotBlank()) { model.useHardcoverKey(key); key = "" }
                LinkButton("Crear una en Hardcover") { open(Hardcover.KEYS_PAGE) }
                Muted("Al crearla, marca «read:me:content» y «read:library».")
            } else LinkButton("Tengo una clave personal") { typing = true }
        }
        is ReadingState.Waiting -> Card("Acepta en Hardcover") {
            Body("Comprueba que la web enseña este código y acéptalo:")
            Text(now.code, style = MaterialTheme.typography.displaySmall, color = Palette.ochre)
            MainButton("Abrir Hardcover") { open(now.page) }
            LinkButton("Cancelar", model::cancelHardcover)
        }
        is ReadingState.Connected -> Card("Lectura") {
            now.problem?.let { Text(problemText(it), style = MaterialTheme.typography.bodyMedium, color = Palette.clay) }
            Body("Conectado con Hardcover. Cuentan las páginas que apuntes allí a partir de ahora.")
            LinkButton("Desconectar", model::disconnectHardcover)
        }
    }
}

private fun problemText(p: ReadingProblem) = when (p) {
    ReadingProblem.OFFLINE -> "No hay conexión con Hardcover. Se probará más tarde y no se pierde nada."
    ReadingProblem.REFUSED -> "Hardcover no ha dado permiso para leer tu biblioteca."
    ReadingProblem.EXPIRED -> "El permiso ha caducado. Hay que conectar otra vez."
    ReadingProblem.BAD_KEY -> "Hardcover no acepta esa clave. Mira que esté entera y que tenga los dos permisos."
    ReadingProblem.LATER -> "Hardcover no puede contestar ahora. Se probará más tarde."
    ReadingProblem.ODD -> "Hardcover ha contestado algo que el juego no entiende. Puede que haga falta actualizar el juego."
}
