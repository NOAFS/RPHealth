package io.github.noafs.andanza.backup

import io.github.noafs.andanza.core.Engine
import io.github.noafs.andanza.core.GameState
import io.github.noafs.andanza.data.Save
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Una partida fuera del juego: el mismo texto sirve para el archivo y para la nube. */
@Serializable
data class Backup(
    /** Distingue este archivo de cualquier otro JSON. */
    val andanza: Int,
    /** Cambia en cada copia. Así se sabe si la de la nube es la última que subió este teléfono o la ha dejado otro. */
    val id: String,
    val savedAt: Long,
    val save: Save,
) {
    fun write(): String = json.encodeToString(serializer(), this)

    companion object {
        const val FORMAT = 1
        const val MAX_BYTES = 20_000_000
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun of(save: Save, now: Long) = Backup(FORMAT, UUID.randomUUID().toString(), now, save)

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
            // Un archivo tocado a mano puede leerse bien y no tener sentido.
            return runCatching {
                val ready = engine.migrate(game)
                engine.winChance(ready, samples = 1)
                engine.advance(ready, ready.lastTick + 3_600_000)
                BackupReading.Ready(backup.copy(save = backup.save.copy(game = ready)))
            }.getOrDefault(BackupReading.Odd)
        }
    }
}

sealed interface BackupReading {
    data class Ready(val backup: Backup) : BackupReading

    /** No es una copia del juego, o está rota. */
    data object Odd : BackupReading

    /** La hizo una versión más nueva del juego. */
    data object TooNew : BackupReading
}
