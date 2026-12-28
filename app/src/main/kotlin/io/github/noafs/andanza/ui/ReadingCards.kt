package io.github.noafs.andanza.ui

import io.github.noafs.andanza.tr
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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

/** Los libros: lo que se está leyendo, los grimorios y los hechizos que salen de ellos. */
@Composable
fun BooksScreen(model: GameViewModel, s: GameState, modifier: Modifier) {
    val state by model.reading.collectAsStateWithLifecycle()
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state is ReadingState.Connected) NowReadingCard(model, s) else if (s.library.loose > 0) LooseCard(model, s)
        SpellsCard(model, s)
        GrimoiresCard(model, s)
        ReadingCard(model)
    }
}

private fun nextSpell(model: GameViewModel, s: GameState) =
    model.engine.spells.next(s)?.let { tr("El próximo libro que termines enseñará ${it.name}. ", "The next book you finish will teach ${it.name}. ") + spellText(it) }
        ?: tr("Ya sabe todos los hechizos comunes. Cada libro que termines dará uno propio con su nombre.", "Knows every common spell. Each book you finish will give one of its own, named after it.")

@Composable
private fun NowReadingCard(model: GameViewModel, s: GameState) {
    Card(tr("Leyendo ahora", "Reading now")) {
        val open = s.library.open
        if (open.isEmpty()) Body(tr("Marca un libro como «leyendo» en Hardcover y aquí verás por dónde vas.", "Mark a book as “currently reading” on Hardcover and you will see your progress here."))
        open.forEach { b ->
            if (b.pages > 0) Bar(b.title, "${(b.read / b.pages * 100).roundToInt().coerceIn(0, 100)}$percentSign", b.read / b.pages, Palette.sky, tr("Página ${number(b.read)} de ${number(b.pages)}", "Page ${number(b.read)} of ${number(b.pages)}"))
            else { Body(b.title); Muted(tr("Página ${number(b.read)}", "Page ${number(b.read)}")) }
        }
        Muted(nextSpell(model, s))
    }
}

/** Lectura apuntada solo con etiquetas de tareas. */
@Composable
private fun LooseCard(model: GameViewModel, s: GameState) {
    val full = model.engine.content.rules.looseBookPages
    Card(tr("Lectura de tus tareas", "Reading from your tasks")) {
        Bar(tr("Próximo grimorio", "Next grimoire"), tr("${number(s.library.loose)} de ${number(full)} páginas", "${number(s.library.loose)} of ${number(full)} pages"), s.library.loose / full, Palette.sky)
        Muted(nextSpell(model, s))
    }
}

@Composable
private fun GrimoiresCard(model: GameViewModel, s: GameState) {
    val books = s.library.books
    if (books.isEmpty()) return
    val known = model.engine.spells.known(s).associateBy { it.id }
    Card(tr("Grimorios", "Grimoires")) {
        Muted(tr("Cada libro terminado enseña un hechizo.", "Every finished book teaches a spell."))
        books.reversed().forEach { b ->
            Column {
                Body(b.title.ifEmpty { tr("Libro sin título", "Untitled book") })
                Muted(b.spell?.let { tr("Enseñó ${known[it]?.name.orEmpty()}.", "Taught ${known[it]?.name.orEmpty()}.") } ?: tr("Dejó su propio eco.", "Left its own echo."))
            }
        }
    }
}

@Composable
fun SpellsCard(model: GameViewModel, s: GameState) {
    val spells = model.engine.spells
    val known = spells.known(s)
    if (known.isEmpty()) return
    val active = spells.active(s)
    val slots = spells.slots(s)
    var all by remember { mutableStateOf(false) }
    val resource = model.engine.content.run { resource(hero(s.heroId)) }
    val how = if (resource.casts) tr(", gastando ${resource.name.lowercase()}", ", spending ${resource.name.lowercase()}") else tr(", uno cada ${model.engine.content.rules.spellEvery} rondas", ", one every ${model.engine.content.rules.spellEvery} rounds")
    Card(tr("Hechizos", "Spells")) {
        Muted(tr("Sabe ${known.size} y lleva hasta $slots. Los lanza por turno$how. Elige él, salvo que fijes alguno.", "Knows ${known.size} and carries up to $slots. Casts them in turn$how. The hero chooses, unless you pin some."))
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
                    Modifier.semantics { contentDescription = tr("${if (fixed) "Soltar" else "Fijar"} ${spell.name}", "${if (fixed) "Unpin" else "Pin"} ${spell.name}") },
                ) { Text(if (fixed) tr("Soltar", "Unpin") else tr("Fijar", "Pin")) }
            }
        }
        if (known.size > active.size) LinkButton(if (all) tr("Ver solo los que lleva", "Show only the ones carried") else tr("Ver todos", "Show all")) { all = !all }
    }
}

fun spellText(s: Spell): String {
    val much = "${(s.value * 100).roundToInt()}$percentSign"
    return when (s.effect) {
        SpellEffect.BOLT -> tr("Un rayo del $much de su ataque que ignora la defensa.", "A bolt worth $much of their attack that ignores defense.")
        SpellEffect.HEAL -> tr("Recupera un $much de la vida.", "Recovers $much of health.")
        SpellEffect.SHIELD -> tr("El siguiente golpe del enemigo hace un $much menos.", "The enemy's next hit does $much less.")
        SpellEffect.WEAKEN -> tr("El enemigo pega un $much menos hasta el final.", "The enemy hits $much weaker until the end.")
    }
}

@Composable
fun ReadingCard(model: GameViewModel) {
    val state by model.reading.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun open(page: String) = try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page))) } catch (_: ActivityNotFoundException) { }
    when (val now = state) {
        is ReadingState.Off -> Card(tr("Que aprenda de lo que lees", "Learn from what you read")) {
            var typing by remember { mutableStateOf(!model.canSignInToHardcover) }
            var key by remember { mutableStateOf("") }
            now.problem?.let { Text(problemText(it), style = MaterialTheme.typography.bodyMedium, color = Palette.clay) }
            Body(tr("Cada libro que termines es un grimorio y enseña un hechizo. El progreso se lee de tu cuenta de Hardcover.", "Every book you finish is a grimoire and teaches a spell. Progress is read from your Hardcover account."))
            Muted(tr("El juego se lo pregunta a Hardcover por internet y no le envía nada de tu salud ni de tu partida.", "The game asks Hardcover over the internet and sends it nothing about your health or your game."))
            if (model.canSignInToHardcover) MainButton(tr("Conectar con Hardcover", "Connect to Hardcover"), onClick = model::connectHardcover)
            if (typing) {
                OutlinedTextField(
                    key, { key = it }, Modifier.fillMaxWidth(), label = { Text(tr("Clave personal de Hardcover", "Hardcover personal key")) }, singleLine = true, shape = pixelCorners,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
                )
                SideButton(tr("Usar esta clave", "Use this key"), enabled = key.isNotBlank()) { model.useHardcoverKey(key); key = "" }
                LinkButton(tr("Crear una en Hardcover", "Create one on Hardcover")) { open(Hardcover.KEYS_PAGE) }
                Muted(tr("Al crearla, marca «read:me:content» y «read:library».", "When creating it, tick “read:me:content” and “read:library”."))
            } else LinkButton(tr("Tengo una clave personal", "I have a personal key")) { typing = true }
        }
        is ReadingState.Waiting -> Card(tr("Acepta en Hardcover", "Accept on Hardcover")) {
            Body(tr("Comprueba que la web enseña este código y acéptalo:", "Check that the website shows this code and accept it:"))
            Text(now.code, style = MaterialTheme.typography.displaySmall, color = Palette.ochre)
            MainButton(tr("Abrir Hardcover", "Open Hardcover")) { open(now.page) }
            LinkButton(tr("Cancelar", "Cancel"), model::cancelHardcover)
        }
        is ReadingState.Connected -> Card("Hardcover") {
            now.problem?.let { Text(problemText(it), style = MaterialTheme.typography.bodyMedium, color = Palette.clay) }
            Body(tr("Conectado con Hardcover. Cuentan los libros que termines y las páginas que apuntes allí desde que conectaste.", "Connected to Hardcover. Books you finish and pages you log there since you connected count."))
            LinkButton(tr("Desconectar", "Disconnect"), model::disconnectHardcover)
        }
    }
}

private fun problemText(p: ReadingProblem) = when (p) {
    ReadingProblem.OFFLINE -> tr("No hay conexión con Hardcover. Se probará más tarde y no se pierde nada.", "Can't reach Hardcover. It will try again later and nothing is lost.")
    ReadingProblem.REFUSED -> tr("Hardcover no ha dado permiso para leer tu biblioteca.", "Hardcover did not grant permission to read your library.")
    ReadingProblem.EXPIRED -> tr("El permiso ha caducado. Hay que conectar otra vez.", "The permission has expired. You need to connect again.")
    ReadingProblem.BAD_KEY -> tr("Hardcover no acepta esa clave. Mira que esté entera y que tenga los dos permisos.", "Hardcover doesn't accept that key. Check that it is complete and has both permissions.")
    ReadingProblem.LATER -> tr("Hardcover no puede contestar ahora. Se probará más tarde.", "Hardcover can't answer right now. It will try again later.")
    ReadingProblem.ODD -> tr("Hardcover ha contestado algo que el juego no entiende. Puede que haga falta actualizar el juego.", "Hardcover answered something the game doesn't understand. The game may need an update.")
}
