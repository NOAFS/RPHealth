package io.github.noafs.rphealth.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.text.Normalizer
import java.util.Base64
import java.util.zip.CRC32
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kage.Age
import kage.Identity
import kage.Recipient
import kage.crypto.mlkem.MlKem768X25519Identity
import kage.crypto.mlkem.MlKem768X25519Recipient
import kage.crypto.scrypt.ScryptIdentity
import kage.crypto.scrypt.ScryptRecipient
import kage.errors.ScryptIdentityException
import kotlinx.serialization.Serializable

/** El archivo está cortado, tocado o no es una copia. */
class DamagedCopy(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Lo que hace falta para hacer copias sin saber la contraseña: la mitad pública, que no abre nada, y la clave cifrada con ella. */
@Serializable
data class CopyLock(val publicHalf: String, val lockedKey: String)

/** [lock] es null si la copia se cifró directamente con la contraseña. */
class OpenedCopy(val text: String, val lock: CopyLock?)

/**
 * Cifra las copias en el formato age (https://age-encryption.org/v1), igual que Urdimbre, para que se puedan abrir también sin el
 * juego. Hay dos clases:
 *
 * - La que se hace a mano, cifrada con la contraseña: `age -d copia.rphealth | gunzip`.
 * - La que se hace sola, un zip con `key.age`, la clave cifrada con la contraseña, y `copy.age`, la partida cifrada con esa clave:
 *   `age -d -o key.txt key.age` y `age -d -i key.txt copy.age | gunzip`.
 */
class Sealer(
    /** Lo que cuesta probar una contraseña: 64 MB de memoria. Los 256 MB habituales no caben en muchos teléfonos. */
    private val workFactor: Int = 16,
) {
    /** Lento a propósito. */
    fun lock(password: String): CopyLock {
        val key = MlKem768X25519Identity.new()
        val locked = encrypt(ScryptRecipient(bytesOf(password), workFactor), "${key.encodeToString()}\n".encodeToByteArray())
        return CopyLock(key.recipient().encodeToString(), Base64.getEncoder().encodeToString(locked))
    }

    fun seal(lock: CopyLock, text: String): ByteArray {
        val data = encrypt(MlKem768X25519Recipient.decode(lock.publicHalf), compress(text))
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, bytes) in listOf(KEY to Base64.getDecoder().decode(lock.lockedKey), DATA to data)) {
                // Lo cifrado no se puede comprimir.
                zip.putNextEntry(ZipEntry(name).apply { method = ZipEntry.STORED; size = bytes.size.toLong(); crc = CRC32().apply { update(bytes) }.value })
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    fun seal(password: String, text: String): ByteArray = encrypt(ScryptRecipient(bytesOf(password), workFactor), compress(text))

    /** Null si la contraseña no es esa. Lanza [DamagedCopy]. */
    fun open(password: String, copy: ByteArray): OpenedCopy? {
        if (!isZip(copy)) return decrypt(password, copy)?.let { OpenedCopy(decompress(it), null) }
        val (locked, data) = unpack(copy)
        val key = try {
            MlKem768X25519Identity.decode((decrypt(password, locked) ?: return null).decodeToString().trim())
        } catch (e: DamagedCopy) {
            throw e
        } catch (_: Exception) {
            // Sin la causa, porque su mensaje podría llevar la clave.
            throw DamagedCopy("No es una clave")
        }
        return OpenedCopy(decompress(decrypt(key, data)), CopyLock(key.recipient().encodeToString(), Base64.getEncoder().encodeToString(locked)))
    }

    private fun encrypt(recipient: Recipient, plain: ByteArray): ByteArray =
        ByteArrayOutputStream().also { Age.encryptStream(listOf(recipient), ByteArrayInputStream(plain), it) }.toByteArray()

    /** Se comprueba todo antes de devolver nada. */
    private fun decrypt(identity: Identity, sealed: ByteArray): ByteArray = try {
        ByteArrayOutputStream().also { Age.decryptStream(listOf(identity), ByteArrayInputStream(sealed), it) }.toByteArray()
    } catch (e: Exception) {
        // Además de las suyas, kage deja pasar otras excepciones si el principio del archivo no tiene sentido.
        throw DamagedCopy("No se puede descifrar", e)
    }

    private fun decrypt(password: String, sealed: ByteArray): ByteArray? = try {
        decrypt(ScryptIdentity(bytesOf(password)), sealed)
    } catch (e: DamagedCopy) {
        // Si lleva causa, lo que no cuadra es el cifrado y no la forma del archivo.
        if ((e.cause as? ScryptIdentityException)?.cause != null) null else throw e
    } catch (e: OutOfMemoryError) {
        throw DamagedCopy("Pide más memoria de la que da el teléfono", e)
    }

    private fun compress(text: String): ByteArray = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.encodeToByteArray()) } }.toByteArray()

    private fun decompress(bytes: ByteArray): String = try {
        GZIPInputStream(ByteArrayInputStream(bytes)).use(::readLimited).decodeToString()
    } catch (e: IOException) {
        throw DamagedCopy("No se puede descomprimir", e)
    }

    /** La misma contraseña escrita en dos teclados puede llegar de dos formas, como pasa con las tildes. */
    private fun bytesOf(password: String) = Normalizer.normalize(password.trim(), Normalizer.Form.NFC).encodeToByteArray()

    companion object {
        private const val KEY = "key.age"
        private const val DATA = "copy.age"

        /** Si [bytes] puede ser una copia, sin abrirla. */
        fun looksRight(bytes: ByteArray): Boolean = isZip(bytes) && runCatching { unpack(bytes) }.isSuccess || startsWith(bytes, "age-encryption.org/v1\n")

        private fun isZip(bytes: ByteArray) = startsWith(bytes, "PK\u0003\u0004")
        private fun startsWith(bytes: ByteArray, text: String) = bytes.size > text.length && text.indices.all { bytes[it] == text[it].code.toByte() }

        private fun unpack(bytes: ByteArray): Pair<ByteArray, ByteArray> {
            val parts = HashMap<String, ByteArray>()
            try {
                ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                    for (entry in generateSequence { zip.nextEntry }) {
                        if (entry.name != KEY && entry.name != DATA) continue
                        // Si la hubiera hecho otro, al descomprimirla podría llenar la memoria.
                        if (entry.method != ZipEntry.STORED) throw DamagedCopy("Está comprimida")
                        parts[entry.name] = zip.readBytes()
                    }
                }
            } catch (e: IOException) {
                throw DamagedCopy("El zip está roto", e)
            }
            return (parts[KEY] ?: throw DamagedCopy("Falta la clave")) to (parts[DATA] ?: throw DamagedCopy("Falta la partida"))
        }
    }
}
