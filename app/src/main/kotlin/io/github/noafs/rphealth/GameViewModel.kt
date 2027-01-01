package io.github.noafs.rphealth

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.noafs.rphealth.backup.Backup
import io.github.noafs.rphealth.backup.BackupReading
import io.github.noafs.rphealth.backup.DamagedCopy
import io.github.noafs.rphealth.backup.Sealer
import io.github.noafs.rphealth.backup.readLimited
import io.github.noafs.rphealth.core.DayTasks
import io.github.noafs.rphealth.core.Engine
import io.github.noafs.rphealth.core.Exercise
import io.github.noafs.rphealth.core.Figure
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.Language
import io.github.noafs.rphealth.data.Absence
import io.github.noafs.rphealth.data.OptionalAccess
import io.github.noafs.rphealth.data.HealthStatus
import io.github.noafs.rphealth.link.LinkState
import io.github.noafs.rphealth.sound.Volume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

sealed interface FileNews {
    data object Saved : FileNews
    data object NotSaved : FileNews
    data object Working : FileNews

    /** Falta la contraseña de la copia. */
    data class Locked(val wrong: Boolean = false) : FileNews
    data class Found(val backup: Backup) : FileNews
    data object Odd : FileNews
    data object TooNew : FileNews
}

class GameViewModel(app: Application) : AndroidViewModel(app) {
    private val health = (app as RPHealthApp).health
    private val repository = (app as RPHealthApp).repository
    private val urdimbre = (app as RPHealthApp).link
    private val hardcover = (app as RPHealthApp).hardcover
    private val nube = (app as RPHealthApp).cloud
    val cloud = nube.state
    val browsing = nube.browsing
    val canGoBack = repository.canGoBack
    val diary = getApplication<RPHealthApp>().diary
    val link = urdimbre.state
    val reading = hardcover.state
    val engine: Engine get() = repository.engine
    val save = repository.save
    val healthError = repository.healthError.asStateFlow()

    private val mutableStatus = MutableStateFlow<HealthStatus?>(null)
    val healthStatus = mutableStatus.asStateFlow()
    private val mutableCalm = MutableStateFlow(OptionalAccess.UNAVAILABLE)
    val calm = mutableCalm.asStateFlow()
    private val mutableSaving = MutableStateFlow(OptionalAccess.UNAVAILABLE)
    val saving = mutableSaving.asStateFlow()
    val meditation = getApplication<RPHealthApp>().meditation
    fun meditate(planned: Int, isGuided: Boolean, buzzes: Boolean) = getApplication<RPHealthApp>().meditate(planned, isGuided, buzzes)
    private val mutableBackground = MutableStateFlow(OptionalAccess.UNAVAILABLE)
    val background = mutableBackground.asStateFlow()

    private val mutableAbsence = MutableStateFlow<Absence?>(null)
    val absence = mutableAbsence.asStateFlow()

    /** El último combate que ya se ha visto entero, para no repetirlo al cambiar de pestaña. */
    var seenFight = 0L

    /** La partida ya está al día. Hasta entonces, el último combate guardado puede no ser el último. */
    val isReady = MutableStateFlow(false)

    /** Si ahora mismo se está viendo un combate. */
    val isWatching = MutableStateFlow(false)

    fun now() = repository.now()
    fun today() = repository.today().toString()

    suspend fun refresh() {
        repository.ensureLoaded()
        mutableStatus.value = runCatching { health.status() }.getOrDefault(HealthStatus.UNAVAILABLE)
        mutableCalm.value = runCatching { health.calm() }.getOrDefault(OptionalAccess.UNAVAILABLE)
        mutableSaving.value = runCatching { health.saving() }.getOrDefault(OptionalAccess.UNAVAILABLE)
        mutableBackground.value = runCatching { health.background() }.getOrDefault(OptionalAccess.UNAVAILABLE)
        try { repository.sync()?.let { mutableAbsence.value = it } } finally { isReady.value = true }
        launch { hardcover.open(); repository.syncReading() }
        launch { nube.open(); nube.awaitPermission(); nube.sync() }
    }

    fun refreshSoon() = launch { refresh() }
    fun dismissAbsence() { mutableAbsence.value = null }
    fun speak(language: Language) = getApplication<RPHealthApp>().speak(language)
    fun show(look: Look) = getApplication<RPHealthApp>().show(look)
    val sound = getApplication<RPHealthApp>().sound
    fun tune(v: Volume) = getApplication<RPHealthApp>().tune(v)
    fun start(heroId: String, name: String, figure: Figure = Figure.HERO) = launch { repository.start(heroId, name, figure); refresh() }
    fun restart() = launch { mutableAbsence.value = null; repository.restart(); nube.forgetCopy() }
    fun manage(action: Engine.(GameState) -> GameState) = launch { repository.manage(action) }

    /** Al cambiar qué cuenta como ejercicio se vuelven a leer los últimos días. */
    fun toggleExercise(e: Exercise) = launch {
        repository.manage { it.copy(exercise = if (e in it.exercise) it.exercise - e else it.exercise + e) }
        refresh()
    }
    fun setSampleTasks(day: DayTasks) = launch { repository.setSampleTasks(day) }
    /** Pide conectar con Urdimbre y espera a que la persona acepte el código en las dos apps. */
    fun pair() = launch {
        urdimbre.pair()
        while (urdimbre.state.value is LinkState.Comparing) {
            delay(PAIRING_MILLIS)
            if (urdimbre.checkPairing()) refresh()
        }
    }
    fun acceptCode(code: String) = urdimbre.accept(code)
    fun cancelPairing() = urdimbre.cancelPairing()
    fun disconnect() = launch {
        withContext(Dispatchers.IO) { urdimbre.disconnect() }
        repository.manage { disconnectTasks(it) }
        refresh()
    }

    fun connectHardcover() = launch { if (hardcover.signIn()) startReading() }
    fun useHardcoverKey(key: String) = launch { if (hardcover.useKey(key)) startReading() }
    fun cancelHardcover() = hardcover.cancel()
    fun disconnectHardcover() = launch {
        hardcover.disconnect()
        repository.manage { disconnectReading(it) }
    }

    /** Con otra cuenta, o al volver a entrar, se toma nota otra vez de por dónde va cada libro. */
    private suspend fun startReading() {
        repository.manage { disconnectReading(it) }
        repository.syncReading()
    }

    private val mutableFile = MutableStateFlow<FileNews?>(null)

    /** Lo último que ha pasado al guardar o abrir un archivo. */
    val file = mutableFile.asStateFlow()
    private val sealer = Sealer()

    /** Solo mientras se elige dónde guardar. */
    private var filePassword: String? = null

    /** La copia elegida, mientras se pide su contraseña. */
    private var lockedFile: ByteArray? = null

    fun dismissFile() { mutableFile.value = null; lockedFile = null }
    fun useForFile(password: String) { filePassword = password }

    /** Con la contraseña de [useForFile]. Si Android ha cerrado el juego mientras se elegía el sitio, ya no está. */
    fun saveTo(target: Uri) = launch {
        val save = repository.save.value ?: return@launch
        val password = filePassword
        filePassword = null
        mutableFile.value = FileNews.Working
        mutableFile.value = withContext(Dispatchers.IO) {
            try {
                val sealed = sealer.seal(password!!, Backup.of(save, System.currentTimeMillis()).write())
                // «wt»: si se guarda encima de una copia más larga, no debe quedar nada de la vieja.
                getApplication<Application>().contentResolver.openOutputStream(target, "wt")!!.use { it.write(sealed) }
                FileNews.Saved
            } catch (e: Exception) {
                Log.w("RPHealth", "No se pudo guardar el archivo: ${e.javaClass.simpleName}")
                FileNews.NotSaved
            }
        }
        if (mutableFile.value == FileNews.Saved) repository.noteFile()
    }

    fun openFrom(source: Uri) = launch {
        mutableFile.value = withContext(Dispatchers.IO) {
            try {
                val bytes = getApplication<Application>().contentResolver.openInputStream(source)!!.use(::readLimited)
                if (Sealer.looksRight(bytes)) { lockedFile = bytes; FileNews.Locked() } else FileNews.Odd
            } catch (e: Exception) {
                Log.w("RPHealth", "No se pudo abrir el archivo: ${e.javaClass.simpleName}")
                FileNews.Odd
            }
        }
    }

    fun unlockFile(password: String) = launch {
        val bytes = lockedFile ?: return@launch
        mutableFile.value = FileNews.Working
        val news = withContext(Dispatchers.Default) {
            try {
                when (val r = sealer.open(password, bytes)?.let { Backup.read(it.text, engine) }) {
                    null -> FileNews.Locked(wrong = true)
                    is BackupReading.Ready -> FileNews.Found(r.backup)
                    BackupReading.Odd -> FileNews.Odd
                    BackupReading.TooNew -> FileNews.TooNew
                }
            } catch (_: DamagedCopy) {
                FileNews.Odd
            }
        }
        if (news !is FileNews.Locked) lockedFile = null
        mutableFile.value = news
    }

    fun restoreFile(backup: Backup) = launch {
        mutableFile.value = null
        mutableAbsence.value = null
        repository.restore(backup.save.copy(isInFile = true))
        nube.forgetCopy()
        refresh()
    }

    fun goBack() = launch { mutableAbsence.value = null; repository.goBack(); nube.forgetCopy(); refresh() }

    fun connectCloud(address: String, user: String, password: String) = launch { nube.connect(address, user, password) }
    fun askNextcloud(address: String) = launch { nube.askNextcloud(address); nube.awaitPermission() }
    fun browseCloud(folder: String) = launch { nube.browse(folder) }
    fun createCloudFolder(name: String) = launch { nube.createFolder(name) }
    fun placeCloud(folder: String, name: String) = launch { nube.place(folder, name) }
    fun moveCloud(folder: String, name: String) = launch { nube.moveTo(folder, name) }
    fun cancelNextcloud() = launch { nube.cancelPermission() }
    fun saveToCloud() = launch { nube.sync(force = true) }
    fun setCloudPassword(password: String) = launch { nube.setPassword(password) }
    fun unlockCloud(password: String) = launch { nube.unlock(password) }
    fun lookBack() = launch { nube.lookBack() }
    fun pickCloudDay(day: LocalDate) = launch { nube.pick(day) }
    fun leaveCloudDays() = launch { nube.leave() }
    fun keepMine() = launch { nube.keepMine() }
    fun takeCloud(found: Backup) = launch { mutableAbsence.value = null; repository.restore(found.save); nube.took(found); refresh() }
    fun disconnectCloud() = launch { nube.disconnect() }

    fun setSampleMode(on: Boolean) = launch { repository.setSampleMode(on); refresh() }
    fun setMadeUpHealth(on: Boolean) = launch { repository.setMadeUpHealth(on); refresh() }
    fun skipHours(hours: Int) = launch { repository.skipHours(hours); refresh() }

    private fun launch(block: suspend () -> Unit) { viewModelScope.launch { block() } }

    private companion object {
        const val PAIRING_MILLIS = 2_000L
    }
}
