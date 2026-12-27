package io.github.noafs.andanza

import android.app.Application
import io.github.noafs.andanza.data.GameRepository
import io.github.noafs.andanza.data.HealthConnectSource
import io.github.noafs.andanza.link.KeystoreVault
import io.github.noafs.andanza.link.UrdimbreLink
import io.github.noafs.andanza.link.Vault
import java.io.File

open class AndanzaApp : Application() {
    val health by lazy { HealthConnectSource(this) }
    val link by lazy { UrdimbreLink(this, vault()) }
    val repository by lazy { GameRepository(File(filesDir, "partida.json"), health, tasks = { link.readDays() }) }

    protected open fun vault(): Vault = KeystoreVault(File(noBackupFilesDir, "urdimbre"))
}
