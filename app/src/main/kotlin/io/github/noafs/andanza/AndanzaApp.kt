package io.github.noafs.andanza

import android.app.Application
import io.github.noafs.andanza.data.GameRepository
import io.github.noafs.andanza.data.HealthConnectSource
import io.github.noafs.andanza.link.KeystoreVault
import io.github.noafs.andanza.link.UrdimbreLink
import io.github.noafs.andanza.link.Vault
import io.github.noafs.andanza.reading.Hardcover
import io.github.noafs.andanza.reading.RealWeb
import io.github.noafs.andanza.reading.Web
import java.io.File

open class AndanzaApp : Application() {
    val health by lazy { HealthConnectSource(this) }
    val link by lazy { UrdimbreLink(this, vault()) }
    val hardcover by lazy { Hardcover(readingVault(), web()) }
    val repository by lazy { GameRepository(File(filesDir, "partida.json"), health, tasks = { link.readDays() }, books = { hardcover.read() }) }

    protected open fun vault(): Vault = KeystoreVault(File(noBackupFilesDir, "urdimbre"))
    protected open fun readingVault(): Vault = KeystoreVault(File(noBackupFilesDir, "hardcover"), "hardcover")
    protected open fun web(): Web = RealWeb
}
