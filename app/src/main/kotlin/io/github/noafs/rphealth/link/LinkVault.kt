package io.github.noafs.rphealth.link

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.KeyStoreException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Guarda un texto secreto. [load] devuelve null si no hay nada y lanza [GeneralSecurityException] si no se puede leer ahora. */
interface Vault {
    fun load(): String?
    fun save(secret: String)
    fun clear()
}

/** Cifrado con una clave de Android Keystore que no sale del teléfono. El archivo tiene que estar fuera de las copias de seguridad. */
class KeystoreVault(private val file: File, private val alias: String = "urdimbre") : Vault {
    override fun load(): String? {
        val data = try { AtomicFile(file).readFully() } catch (_: FileNotFoundException) { return null }
        if (data.size <= IV_BYTES) throw GeneralSecurityException("Archivo incompleto")
        val cipher = Cipher.getInstance(MODE)
        cipher.init(Cipher.DECRYPT_MODE, key(create = false), GCMParameterSpec(128, data.copyOf(IV_BYTES)))
        return cipher.doFinal(data, IV_BYTES, data.size - IV_BYTES).decodeToString()
    }

    override fun save(secret: String) {
        val cipher = Cipher.getInstance(MODE).apply { init(Cipher.ENCRYPT_MODE, key(create = true)) }
        val sealed = cipher.iv + cipher.doFinal(secret.encodeToByteArray())
        val atomic = AtomicFile(file)
        val out = atomic.startWrite()
        try { out.write(sealed); atomic.finishWrite(out) } catch (e: Exception) { atomic.failWrite(out); throw e }
    }

    override fun clear() {
        AtomicFile(file).delete()
        try { store().deleteEntry(alias) } catch (_: GeneralSecurityException) { }
    }

    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun key(create: Boolean): SecretKey {
        (store().getKey(alias, null) as SecretKey?)?.let { return it }
        if (!create) throw KeyStoreException("Falta la clave")
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build(),
            )
            generateKey()
        }
    }

    private companion object {
        const val MODE = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}
