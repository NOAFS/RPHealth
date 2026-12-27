package io.github.noafs.andanza

import android.app.Application
import io.github.noafs.andanza.data.GameRepository
import io.github.noafs.andanza.data.HealthConnectSource
import java.io.File

class AndanzaApp : Application() {
    val health by lazy { HealthConnectSource(this) }
    val repository by lazy { GameRepository(File(filesDir, "partida.json"), health) }
}
