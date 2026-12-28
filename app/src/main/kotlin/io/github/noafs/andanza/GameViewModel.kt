package io.github.noafs.andanza

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.noafs.andanza.core.DayTasks
import io.github.noafs.andanza.core.Engine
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

class GameViewModel(app: Application) : AndroidViewModel(app) {
    private val health = (app as AndanzaApp).health
    private val repository = (app as AndanzaApp).repository
    private val urdimbre = (app as AndanzaApp).link
    private val hardcover = (app as AndanzaApp).hardcover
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

    fun now() = repository.now()
    fun today() = repository.today().toString()

    suspend fun refresh() {
        repository.ensureLoaded()
        mutableStatus.value = runCatching { health.status() }.getOrDefault(HealthStatus.UNAVAILABLE)
        repository.sync()?.let { mutableAbsence.value = it }
        launch { hardcover.open(); repository.syncReading() }
    }

    fun refreshSoon() = launch { refresh() }
    fun dismissAbsence() { mutableAbsence.value = null }
    fun speak(language: Language) = getApplication<AndanzaApp>().speak(language)
    fun start(heroId: String, name: String) = launch { repository.start(heroId, name); refresh() }
    fun restart() = launch { mutableAbsence.value = null; repository.restart() }
    fun manage(action: Engine.(GameState) -> GameState) = launch { repository.manage(action) }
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

    fun setSampleMode(on: Boolean) = launch { repository.setSampleMode(on); refresh() }
    fun setMadeUpHealth(on: Boolean) = launch { repository.setMadeUpHealth(on); refresh() }
    fun skipHours(hours: Int) = launch { repository.skipHours(hours); refresh() }

    private fun launch(block: suspend () -> Unit) { viewModelScope.launch { block() } }

    private companion object {
        const val PAIRING_MILLIS = 2_000L
    }
}
