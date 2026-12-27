package io.github.noafs.andanza

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.noafs.andanza.core.DayTasks
import io.github.noafs.andanza.core.Engine
import io.github.noafs.andanza.core.GameState
import io.github.noafs.andanza.data.Absence
import io.github.noafs.andanza.data.HealthStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class GameViewModel(app: Application) : AndroidViewModel(app) {
    private val health = (app as AndanzaApp).health
    private val repository = (app as AndanzaApp).repository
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
    }

    fun refreshSoon() = launch { refresh() }
    fun dismissAbsence() { mutableAbsence.value = null }
    fun start(heroId: String) = launch { repository.start(heroId); refresh() }
    fun restart() = launch { mutableAbsence.value = null; repository.restart() }
    fun manage(action: Engine.(GameState) -> GameState) = launch { repository.manage(action) }
    fun setSampleTasks(day: DayTasks) = launch { repository.setSampleTasks(day) }
    fun setMadeUpHealth(on: Boolean) = launch { repository.setMadeUpHealth(on); refresh() }
    fun skipHours(hours: Int) = launch { repository.skipHours(hours); refresh() }

    private fun launch(block: suspend () -> Unit) { viewModelScope.launch { block() } }
}
