package io.github.noafs.rphealth.backup

import io.github.noafs.rphealth.core.Engine
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.data.Save
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Una partida fuera del juego: el mismo texto, cifrado por [Sealer], sirve para el archivo y para la nube. */
@Serializable
data class Backup(
    val savedAt: Long,
    val save: Save,
    /** Si no lo dice, es el primero. */
    val format: Int = 1,
) {
    fun write(): String = json.encodeToString(serializer(), this)

    companion object {
        const val FORMAT = 1
        const val MAX_BYTES = 20_000_000
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun of(save: Save, now: Long) = Backup(now, save, FORMAT)

        /** Comprueba que la copia se puede jugar antes de poner nada en su sitio. */
        fun read(text: String, engine: Engine): BackupReading {
            val backup = try {
                json.decodeFromString(serializer(), text)
            } catch (_: SerializationException) {
                return BackupReading.Odd
            } catch (_: IllegalArgumentException) {
                return BackupReading.Odd
            }
            val game = backup.save.game ?: return BackupReading.Odd
            if (backup.format > FORMAT || game.version > GameState.VERSION) return BackupReading.TooNew
            if (game.version < GameState.VERSION) return BackupReading.Odd
            // Un archivo tocado a mano puede leerse bien y no tener sentido.
            return runCatching {
                engine.winChance(game, samples = 1)
                engine.advance(game, game.lastTick + 3_600_000)
                BackupReading.Ready(backup)
            }.getOrDefault(BackupReading.Odd)
        }
    }
}

sealed interface BackupReading {
    data class Ready(val backup: Backup) : BackupReading

    /** No es una copia del juego, está rota o es de una versión que ya no se lee. */
    data object Odd : BackupReading

    /** La hizo una versión más nueva del juego. */
    data object TooNew : BackupReading
}
