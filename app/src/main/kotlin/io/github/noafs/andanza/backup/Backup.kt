package io.github.noafs.andanza.backup

import io.github.noafs.andanza.core.Engine
import io.github.noafs.andanza.core.GameState
import io.github.noafs.andanza.data.Save
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Una partida fuera del juego: el mismo texto, cifrado por [Sealer], sirve para el archivo y para la nube. */
@Serializable
data class Backup(
    /** Distingue este archivo de cualquier otro JSON. */
    val andanza: Int,
    val savedAt: Long,
    val save: Save,
) {
    fun write(): String = json.encodeToString(serializer(), this)

    companion object {
        const val FORMAT = 1
        const val MAX_BYTES = 20_000_000
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun of(save: Save, now: Long) = Backup(FORMAT, now, save)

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
            if (backup.andanza > FORMAT || game.version > GameState.VERSION) return BackupReading.TooNew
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
