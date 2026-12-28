package io.github.noafs.andanza.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import io.github.noafs.andanza.tr
import kotlin.math.roundToInt

/** Los libros: lo que se está leyendo, los terminados y lo que se saca de ellos. */
@Composable
fun BooksScreen(model: GameViewModel, s: GameState, modifier: Modifier) {
    val state by model.reading.collectAsStateWithLifecycle()
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state is ReadingState.Connected) NowReadingCard(model, s) else if (s.library.loose > 0) LooseCard(model, s)
        TechniquesCard(model, s)
        SpellsCard(model, s)
        FinishedCard(model, s)
        ReadingCard(model)
    }
}

private fun nextBook(model: GameViewModel, s: GameState): String {
    val spells = model.engine.spells
    val hero = model.engine.content.hero(s.heroId)
    val next = spells.next(s)
    val technique = hero.techniques.getOrNull(spells.techniqueBooks(s))
    val spell = next?.let { tr("el hechizo ${it.name}", "the spell ${it.name}") } ?: tr("un hechizo con su nombre", "a spell named after it")
    val skill = technique?.let { tr("la técnica ${it.name}", "the technique ${it.name}") } ?: tr("mejores técnicas", "better techniques")
    return tr("Del próximo libro que termines puede sacar $spell o $skill. Elige él, y tú puedes cambiarlo.", "From the next book you finish they can take $spell or $skill. The hero chooses, and you can change it.")
}

@Composable
private fun NowReadingCard(model: GameViewModel, s: GameState) {
    Card(tr("Leyendo ahora", "Reading now")) {
        val open = s.library.open
        if (open.isEmpty()) Body(tr("Marca un libro como «leyendo» en Hardcover y aquí verás por dónde vas.", "Mark a book as “currently reading” on Hardcover and you will see your progress here."))
        open.forEach { b ->
            if (b.pages > 0) Bar(b.title, "${(b.read / b.pages * 100).roundToInt().coerceIn(0, 100)}$percentSign", b.read / b.pages, Palette.sky, tr("Página ${number(b.read)} de ${number(b.pages)}", "Page ${number(b.read)} of ${number(b.pages)}"))
            else { Body(b.title); Muted(tr("Página ${number(b.read)}", "Page ${number(b.read)}")) }
        }
        Muted(nextBook(model, s))
    }
}

/** Lectura apuntada solo con etiquetas de tareas. */
@Composable
private fun LooseCard(model: GameViewModel, s: GameState) {
    val full = model.engine.content.rules.looseBookPages
    Card(tr("Lectura de tus tareas", "Reading from your tasks")) {
        Bar(tr("Próximo libro", "Next book"), tr("${number(s.library.loose)} de ${number(full)} páginas", "${number(s.library.loose)} of ${number(full)} pages"), s.library.loose / full, Palette.sky)
        Muted(nextBook(model, s))
    }
}

/** De cada libro terminado se saca un hechizo o una técnica, y se puede cambiar cuando se quiera. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FinishedCard(model: GameViewModel, s: GameState) {
    val books = s.library.books
    if (books.isEmpty()) return
    val content = model.engine.content
    fun className(heroId: String) = content.hero(heroId).region.let { id -> content.regions.first { it.id == id }.name }
    val mine = content.hero(s.heroId).id
    Card(tr("Libros terminados", "Finished books")) {
        Muted(tr("Cada uno enseña un hechizo o una técnica de clase, y hace más fácil identificar objetos para siempre.", "Each one teaches a spell or a class technique, and makes identifying items easier for good."))
        books.reversed().forEach { b ->
            val title = b.title.ifEmpty { tr("Libro sin título", "Untitled book") }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Body(title)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val spell = b.spell?.let { id -> content.spells.firstOrNull { it.id == id }?.name } ?: tr("su eco", "its echo")
                    Choice(tr("Hechizo: $spell", "Spell: $spell"), b.technique == null, Modifier.semantics { contentDescription = tr("Hechizo de $title", "Spell from $title") }) { model.manage { studyBook(it, b.bookId, technique = false) } }
                    b.technique?.takeIf { it != mine }?.let { Choice(tr("Técnica de ${className(it)}", "${className(it)} technique"), true) { } }
                    Choice(tr("Técnica de ${className(mine)}", "${className(mine)} technique"), b.technique == mine, Modifier.semantics { contentDescription = tr("Técnica de $title", "Technique from $title") }) { model.manage { studyBook(it, b.bookId, technique = true) } }
                }
            }
        }
    }
}

@Composable
private fun TechniquesCard(model: GameViewModel, s: GameState) {
    val spells = model.engine.spells
    val known = spells.techniques(s)
    if (known.isEmpty()) return
    val content = model.engine.content
    val hero = content.hero(s.heroId)
    val extra = spells.techniqueBooks(s) - hero.techniques.size
    Card(tr("Técnicas de ${model.engine.stats.calling(s).name}", "${model.engine.stats.calling(s).name} techniques")) {
        Muted(tr("Las alterna con ${hero.skill.name}, gastando ${content.resource(hero).name.lowercase()}. No ocupan sitio.", "Alternated with ${hero.skill.name}, spending ${content.resource(hero).name.lowercase()}. They take up no slots."))
        known.forEach { t -> Column { Text(t.name, style = MaterialTheme.typography.bodyMedium, color = Palette.ochre); Muted(techniqueText(content, hero, t)) } }
        if (extra >= 0) Muted(tr("Las sabe todas. Cada libro de más las hace un ${(content.rules.techniqueRank * 100).roundToInt()}$percentSign mejores.", "Knows them all. Every further book makes them ${(content.rules.techniqueRank * 100).roundToInt()}$percentSign better."))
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
    val how = if (resource.casts) tr(", gastando ${resource.name.lowercase()}", ", spending ${resource.name.lowercase()}") else tr(", uno cada ${model.engine.spellEvery(s)} rondas", ", one every ${model.engine.spellEvery(s)} rounds")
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
            Body(tr("Cada libro que termines enseña un hechizo o una técnica, y ayuda a identificar objetos. El progreso se lee de tu cuenta de Hardcover.", "Every book you finish teaches a spell or a technique, and helps to identify items. Progress is read from your Hardcover account."))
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
