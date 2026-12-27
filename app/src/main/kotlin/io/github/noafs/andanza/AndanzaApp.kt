package io.github.noafs.andanza

import android.app.Application
import io.github.noafs.andanza.core.Content
import io.github.noafs.andanza.core.Engine
import io.github.noafs.andanza.core.Language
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
    private val settings by lazy { getSharedPreferences("ajustes", MODE_PRIVATE) }

    val health by lazy { HealthConnectSource(this) }
    val link by lazy { UrdimbreLink(this, vault()) }
    val hardcover by lazy { Hardcover(readingVault(), web()) }
    val repository by lazy { GameRepository(File(filesDir, "partida.json"), health, tasks = { link.readDays() }, books = { hardcover.read() }, firstEngine = Engine(Content.of(language))) }

    override fun onCreate() {
        super.onCreate()
        chosenLanguage.value = Language.of(settings.getString(LANGUAGE, null))
    }

    fun speak(l: Language) {
        settings.edit().putString(LANGUAGE, l.code).apply()
        // Primero el motor: al cambiar el idioma se redibuja todo con él.
        repository.engine = Engine(Content.of(l))
        chosenLanguage.value = l
    }

    protected open fun vault(): Vault = KeystoreVault(File(noBackupFilesDir, "urdimbre"))
    protected open fun readingVault(): Vault = KeystoreVault(File(noBackupFilesDir, "hardcover"), "hardcover")
    protected open fun web(): Web = RealWeb

    private companion object {
        const val LANGUAGE = "idioma"
    }
}
