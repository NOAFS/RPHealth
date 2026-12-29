package io.github.noafs.andanza

import android.app.Application
import android.content.res.Configuration
import io.github.noafs.andanza.backup.Backup
import io.github.noafs.andanza.backup.Cloud
import io.github.noafs.andanza.backup.Dav
import io.github.noafs.andanza.backup.RealDav
import io.github.noafs.andanza.core.Content
import io.github.noafs.andanza.core.Engine
import io.github.noafs.andanza.core.Language
import io.github.noafs.andanza.data.GameRepository
import io.github.noafs.andanza.data.HealthConnectSource
import io.github.noafs.andanza.link.KeystoreVault
import io.github.noafs.andanza.link.UrdimbreLink
import io.github.noafs.andanza.link.Vault
import io.github.noafs.andanza.net.Diary
import io.github.noafs.andanza.reading.Hardcover
import io.github.noafs.andanza.reading.RealWeb
import io.github.noafs.andanza.reading.Web
import io.github.noafs.andanza.sound.PhoneSpeaker
import io.github.noafs.andanza.sound.Sound
import io.github.noafs.andanza.sound.Speaker
import io.github.noafs.andanza.sound.Volume
import io.github.noafs.andanza.sound.chosenVolume
import io.github.noafs.andanza.widget.drawWidgets
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

open class AndanzaApp : Application() {
    private val settings by lazy { getSharedPreferences("ajustes", MODE_PRIVATE) }

    /** Si la persona lo tiene delante. */
    @Volatile var isOpen = false

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val health by lazy { HealthConnectSource(this) }
    val link by lazy { UrdimbreLink(this, vault()) }
    val hardcover by lazy { Hardcover(readingVault(), web()) }
    val repository by lazy { GameRepository(File(filesDir, "partida.json"), health, tasks = { link.readDays() }, books = { hardcover.read() }, firstEngine = Engine(Content.of(language))) }

    val sound by lazy { Sound(speaker()).also { it.tune(chosenVolume.value) } }

    /** Solo en las versiones de prueba. */
    val diary by lazy { Diary(if (BuildConfig.DEBUG) File(filesDir, "diagnostico.txt") else null) }
    val cloud by lazy { Cloud(cloudVault(), dav(), web(), current = { repository.ensureLoaded(); repository.save.value }, read = { Backup.read(it, repository.engine) }, note = diary::note) }

    override fun onCreate() {
        super.onCreate()
        chosenLanguage.value = Language.of(settings.getString(LANGUAGE, null))
        chosenLook.value = Look(Theme.entries.firstOrNull { it.code == settings.getString(THEME, null) } ?: Theme.DARK, settings.getBoolean(ANIMATIONS, true), settings.getBoolean(QUIET_WIDGETS, false))
        Volume().let { chosenVolume.value = Volume(settings.getInt(MUSIC, it.music), settings.getInt(EFFECTS, it.effects)) }
        // Cualquier cambio en la partida, el aspecto o el idioma se ve también en la pantalla de inicio.
        scope.launch { combine(repository.save, chosenLook, chosenLanguage) { save, _, _ -> save }.filterNotNull().conflate().collect { drawWidgets(this@AndanzaApp) } }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Con «Seguir al sistema», los widgets cambian con él.
        scope.launch { drawWidgets(this@AndanzaApp) }
    }

    fun show(look: Look) {
        settings.edit().putString(THEME, look.theme.code).putBoolean(ANIMATIONS, look.animations).putBoolean(QUIET_WIDGETS, look.quietWidgets).apply()
        chosenLook.value = look
    }

    fun tune(v: Volume) {
        settings.edit().putInt(MUSIC, v.music).putInt(EFFECTS, v.effects).apply()
        chosenVolume.value = v
        sound.tune(v, byHand = true)
    }

    fun speak(l: Language) {
        settings.edit().putString(LANGUAGE, l.code).apply()
        // Primero el motor: al cambiar el idioma se redibuja todo con él.
        repository.engine = Engine(Content.of(l))
        chosenLanguage.value = l
    }

    protected open fun vault(): Vault = KeystoreVault(File(noBackupFilesDir, "urdimbre"))
    protected open fun readingVault(): Vault = KeystoreVault(File(noBackupFilesDir, "hardcover"), "hardcover")
    protected open fun cloudVault(): Vault = KeystoreVault(File(noBackupFilesDir, "nube"), "nube")
    protected open fun dav(): Dav = RealDav
    protected open fun speaker(): Speaker = PhoneSpeaker(this)
    protected open fun web(): Web = RealWeb

    private companion object {
        const val LANGUAGE = "idioma"
        const val THEME = "tema"
        const val ANIMATIONS = "animaciones"
        const val QUIET_WIDGETS = "widgets-sin-cifras"
        const val MUSIC = "musica"
        const val EFFECTS = "efectos"
    }
}
