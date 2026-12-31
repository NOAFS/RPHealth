package io.github.noafs.rphealth.data

import android.util.AtomicFile
import android.util.Log
import io.github.noafs.rphealth.core.BookRead
import io.github.noafs.rphealth.core.DayTasks
import io.github.noafs.rphealth.core.Engine
import io.github.noafs.rphealth.core.Figure
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.Urdimbre
import io.github.noafs.rphealth.link.Reading
import java.io.File
import java.io.FileNotFoundException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Todo lo que se guarda en el teléfono. */
@Serializable
data class Save(
    val game: GameState? = null,
    /** Cómo iba la última vez que la persona abrió el juego, si después ha seguido con el juego cerrado. */
    val seen: Seen? = null,
    /** Si la persona ha guardado alguna vez esta partida en un archivo. */
    val isInFile: Boolean = false,
    /** Lo siguiente es solo para RPHealth Debug: tareas a mano, datos de salud inventados y reloj adelantado. */
    val sampleMode: Boolean = false,
    val sampleTasks: List<DayTasks> = emptyList(),
    val madeUpHealth: Boolean = false,
    val clockOffset: Long = 0,
) {
    /** Con datos de salud de verdad y el reloj en hora. El motor ya sabe seguir si el reloj vuelve atrás. */
    fun withoutTools() = copy(sampleMode = false, sampleTasks = emptyList(), madeUpHealth = false, clockOffset = 0)
}

@Serializable
data class Seen(val tick: Long, val victories: Int, val defeats: Int, val stage: Int, val buildings: Int) {
    companion object {
        fun of(s: GameState) = Seen(s.lastTick, s.totals.victories, s.totals.defeats, s.bestStage, s.village.levels.values.sum())
    }
}

/** Resumen de lo ocurrido con la app cerrada. */
data class Absence(val hours: Int, val victories: Int, val defeats: Int, val stages: Int, val buildings: Int)

class GameRepository(
    private val file: File,
    private val realHealth: HealthSource,
    private val tasks: TaskSource = TaskSource { Reading.Gone },
    /** Las lecturas de la persona, o null si no hay nada nuevo que mirar. */
    private val books: suspend () -> List<BookRead>? = { null },
    firstEngine: Engine = Engine(),
    private val clock: () -> Long = System::currentTimeMillis,
    /** Sin herramientas de prueba no habría forma de quitar lo que se puso con ellas, así que no cuenta. */
    private val hasTools: Boolean = true,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    private var loaded = false

    /** Lleva los textos del juego, así que cambia con el idioma. */
    @Volatile var engine: Engine = firstEngine

    private val mutableSave = MutableStateFlow<Save?>(null)

    /** null mientras se lee el archivo por primera vez. */
    val save = mutableSave.asStateFlow()

    /** Lo que había antes de recuperar una copia. */
    private val previous = File(file.parentFile, "partida-anterior.json")
    private val mutableCanGoBack = MutableStateFlow(false)
    val canGoBack = mutableCanGoBack.asStateFlow()

    val healthError = MutableStateFlow(false)

    fun now(): Long = clock() + (mutableSave.value?.clockOffset ?: 0)
    fun today(): LocalDate = engine.dateOf(now())

    suspend fun start(heroId: String, name: String? = null, figure: Figure = Figure.HERO) = change { it.copy(game = now().let { t -> engine.advance(engine.hurry(engine.newGame(heroId, t, name = name, figure = figure), t), t) }) }

    suspend fun restart() {
        change { Save() }
        withContext(Dispatchers.IO) { previous.delete() }
        mutableCanGoBack.value = false
    }

    /** Pone una partida guardada fuera. La que había se aparta, y con [goBack] se vuelve a ella. */
    suspend fun restore(save: Save) = change { old ->
        if (old.game != null) withContext(Dispatchers.IO) { write(previous, json.encodeToString(Save.serializer(), old)) }
        mutableCanGoBack.value = old.game != null
        usable(save)
    }

    suspend fun noteFile() = change { it.copy(isInFile = true) }

    suspend fun goBack() {
        val save = withContext(Dispatchers.IO) { runCatching { read(previous) }.getOrNull() } ?: return
        restore(save)
    }

    /**
     * Lee salud y tareas, y juega el tiempo pasado. Devuelve un resumen si ha sido una ausencia larga. Con [isAway] nadie está
     * mirando, así que el resumen se deja para cuando vuelva.
     */
    suspend fun sync(isAway: Boolean = false): Absence? {
        ensureLoaded()
        val current = mutableSave.value ?: return null
        val game = current.game ?: return null
        val today = today()
        val from = maxOf(LocalDate.parse(game.startDate).minusDays(engine.content.rules.initialHistoryDays.toLong()), today.minusDays(READ_DAYS))
        val source = if (current.madeUpHealth) MadeUpHealthSource() else realHealth
        val health = try {
            source.read(from, today, game.exercise, game.sittings).also { healthError.value = false }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Sin datos no se juega el tiempo pasado: se recuperará en la próxima lectura que funcione.
            Log.w("RPHealth", "No se pudieron leer los datos de salud", e)
            healthError.value = true
            return null
        }
        val reading = tasks.read()
        var absence: Absence? = null
        change { save ->
            val before = save.game ?: return@change save
            val (ready, days) = when {
                reading is Reading.Days -> engine.connectTasks(before, Urdimbre.defaultRules, now()) to reading.days
                reading is Reading.Later -> before to emptyList()
                save.sampleMode -> before to save.sampleTasks
                // Sin tareas a la vista, el poblado no se queda parado: vuelve a crecer con la actividad.
                else -> engine.pauseTasks(before) to emptyList()
            }
            val after = engine.catchUp(ready, health, days, now())
            val seen = save.seen ?: Seen.of(before)
            if (isAway) return@change save.copy(game = after, seen = seen)
            val now = Seen.of(after)
            val hours = ((now.tick - seen.tick) / 3_600_000).toInt()
            if (hours >= ABSENCE_HOURS) absence = Absence(hours, now.victories - seen.victories, now.defeats - seen.defeats, now.stage - seen.stage, now.buildings - seen.buildings)
            save.copy(game = after, seen = null)
        }
        return absence
    }

    /** Va aparte de [sync] porque necesita internet, y la partida no tiene que esperar a la red. */
    suspend fun syncReading() {
        ensureLoaded()
        if (mutableSave.value?.game == null) return
        val list = books() ?: return
        // Las fechas de los libros son las de verdad, aunque el reloj del juego esté adelantado para probar.
        change { save -> save.copy(game = save.game?.let { engine.creditReading(it, list, now(), engine.dateOf(clock())) }) }
    }

    suspend fun manage(action: Engine.(GameState) -> GameState) = change { s -> s.copy(game = s.game?.let { engine.action(it) }) }

    /** Apunta un rato de meditación hecho aquí, con el reloj de verdad. Con el juego delante cuenta ya; si no, al abrirlo. */
    suspend fun sit(start: Long, end: Long, isOpen: Boolean) {
        change { s -> s.copy(game = s.game?.let { engine.sit(it, start + s.clockOffset, end + s.clockOffset) }) }
        if (isOpen) sync(isAway = true)
    }

    suspend fun setSampleMode(on: Boolean) = change { save ->
        val game = save.game?.let { if (on) engine.connectTasks(it, Urdimbre.defaultRules, now()) else engine.disconnectTasks(it) }
        save.copy(sampleMode = on, game = game)
    }

    /** Lo que Urdimbre puede leer, o null si aún no hay partida. */
    suspend fun stateForUrdimbre(): String? {
        ensureLoaded()
        return mutableSave.value?.game?.let { Urdimbre.writeState(engine, it) }
    }

    suspend fun setSampleTasks(day: DayTasks) = change { save ->
        val stamped = day.copy(updatedAt = now())
        val list = (save.sampleTasks.filter { it.date != day.date } + stamped).sortedBy { it.date }.takeLast(READ_DAYS.toInt())
        save.copy(sampleTasks = list, game = save.game?.let { engine.creditTasks(it, listOf(stamped), now()) })
    }

    suspend fun setMadeUpHealth(on: Boolean) = change { it.copy(madeUpHealth = on) }
    suspend fun skipHours(hours: Int) = change { it.copy(clockOffset = it.clockOffset + hours * 3_600_000L) }

    suspend fun ensureLoaded() = mutex.withLock { loadLocked() }

    private suspend fun loadLocked() {
        if (loaded) return
        mutableSave.value = withContext(Dispatchers.IO) {
            try {
                read(file)
            } catch (_: FileNotFoundException) {
                Save()
            } catch (e: IllegalArgumentException) {
                // Un guardado ilegible se aparta en vez de borrarse, por si se puede recuperar.
                Log.e("RPHealth", "Partida ilegible", e)
                file.copyTo(File(file.parentFile, "partida-ilegible-${clock()}.json"), overwrite = true)
                Save()
            }
        }
        mutableCanGoBack.value = withContext(Dispatchers.IO) { previous.exists() }
        loaded = true
    }

    private suspend fun change(block: suspend (Save) -> Save) = mutex.withLock {
        loadLocked()
        val old = mutableSave.value!!
        val next = withContext(Dispatchers.Default) { block(old) }
        if (next != old) {
            withContext(Dispatchers.IO) { write(file, json.encodeToString(Save.serializer(), next)) }
            mutableSave.value = next
        }
    }

    private fun read(from: File): Save = json.decodeFromString(Save.serializer(), AtomicFile(from).readFully().decodeToString())
        .also { save -> require(save.game == null || save.game.version == GameState.VERSION) { "Es de otra versión del juego" } }
        .let(::usable)

    private fun usable(save: Save) = if (hasTools) save else save.withoutTools()

    private fun write(to: File, text: String) {
        val atomic = AtomicFile(to)
        val out = atomic.startWrite()
        try {
            out.write(text.encodeToByteArray())
            atomic.finishWrite(out)
        } catch (e: Exception) {
            atomic.failWrite(out)
            throw e
        }
    }

    private companion object {
        const val READ_DAYS = 20L
        const val ABSENCE_HOURS = 3
    }
}
