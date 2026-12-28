package io.github.noafs.andanza

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.noafs.andanza.backup.Backup
import io.github.noafs.andanza.backup.BackupReading
import io.github.noafs.andanza.backup.readLimited
import io.github.noafs.andanza.core.DayTasks
import io.github.noafs.andanza.core.Engine
import io.github.noafs.andanza.core.Exercise
import io.github.noafs.andanza.core.GameState
import io.github.noafs.andanza.core.Language
import io.github.noafs.andanza.data.Absence
import io.github.noafs.andanza.data.HealthStatus
import io.github.noafs.andanza.link.LinkState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface FileNews {
    data object Saved : FileNews
    data object NotSaved : FileNews
    data class Found(val backup: Backup) : FileNews
    data object Odd : FileNews
    data object TooNew : FileNews
}

class GameViewModel(app: Application) : AndroidViewModel(app) {
    private val health = (app as AndanzaApp).health
    private val repository = (app as AndanzaApp).repository
    private val urdimbre = (app as AndanzaApp).link
    private val hardcover = (app as AndanzaApp).hardcover
    private val nube = (app as AndanzaApp).cloud
    val cloud = nube.state
    val canGoBack = repository.canGoBack
    val diary = getApplication<AndanzaApp>().diary
    val link = urdimbre.state
    val reading = hardcover.state
    val canSignInToHardcover get() = hardcover.canSignIn
    val engine: Engine get() = repository.engine
    val save = repository.save
    val healthError = repository.healthError.asStateFlow()

    private val mutableStatus = MutableStateFlow<HealthStatus?>(null)
    val healthStatus = mutableStatus.asStateFlow()

    private val mutableAbsence = MutableStateFlow<Absence?>(null)
    val absence = mutableAbsence.asStateFlow()

    /** El último combate que ya se ha visto entero, para no repetirlo al cambiar de pestaña. */
    var seenFight = 0L

    fun now() = repository.now()
    fun today() = repository.today().toString()

    suspend fun refresh() {
        repository.ensureLoaded()
        mutableStatus.value = runCatching { health.status() }.getOrDefault(HealthStatus.UNAVAILABLE)
        repository.sync()?.let { mutableAbsence.value = it }
        launch { hardcover.open(); repository.syncReading() }
        launch { nube.open(); nube.awaitPermission(); nube.sync() }
    }

    fun refreshSoon() = launch { refresh() }
    fun dismissAbsence() { mutableAbsence.value = null }
    fun speak(language: Language) = getApplication<AndanzaApp>().speak(language)
    fun show(look: Look) = getApplication<AndanzaApp>().show(look)
    fun start(heroId: String, name: String) = launch { repository.start(heroId, name); refresh() }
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
    fun dismissFile() { mutableFile.value = null }

    fun saveTo(target: Uri) = launch {
        val save = repository.save.value ?: return@launch
        mutableFile.value = withContext(Dispatchers.IO) {
            try {
                // «wt»: si se guarda encima de una copia más larga, no debe quedar nada de la vieja.
                getApplication<Application>().contentResolver.openOutputStream(target, "wt")!!.use { it.write(Backup.of(save, System.currentTimeMillis()).write().encodeToByteArray()) }
                FileNews.Saved
            } catch (e: Exception) {
                Log.w("Andanza", "No se pudo guardar el archivo: ${e.javaClass.simpleName}")
                FileNews.NotSaved
            }
        }
    }

    fun openFrom(source: Uri) = launch {
        mutableFile.value = withContext(Dispatchers.IO) {
            try {
                when (val r = Backup.read(getApplication<Application>().contentResolver.openInputStream(source)!!.use(::readLimited), engine)) {
                    is BackupReading.Ready -> FileNews.Found(r.backup)
                    BackupReading.Odd -> FileNews.Odd
                    BackupReading.TooNew -> FileNews.TooNew
                }
            } catch (e: Exception) {
                Log.w("Andanza", "No se pudo abrir el archivo: ${e.javaClass.simpleName}")
                FileNews.Odd
            }
        }
    }

    fun restoreFile(backup: Backup) = launch {
        mutableFile.value = null
        mutableAbsence.value = null
        repository.restore(backup.save)
        nube.forgetCopy()
        refresh()
    }

    fun goBack() = launch { mutableAbsence.value = null; repository.goBack(); nube.forgetCopy(); refresh() }

    fun connectCloud(address: String, user: String, password: String) = launch { nube.connect(address, user, password) }
    fun askNextcloud(address: String, folder: String) = launch { nube.askNextcloud(address, folder); nube.awaitPermission() }
    fun moveCloud(folder: String): Unit = launch { nube.moveTo(folder) }
    fun cancelNextcloud() = launch { nube.cancelPermission() }
    fun saveToCloud() = launch { nube.sync(force = true) }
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
