package io.github.noafs.rphealth.link

import java.math.BigInteger
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import java.security.spec.ECFieldFp
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Una clave para cada sentido, solo para esta conexión. */
class LinkKeys(val toGame: ByteArray, val toUrdimbre: ByteArray)

/** El lado del juego del acuerdo de claves y del cifrado, paso a paso como dice docs/game.md de Urdimbre. */
object LinkCrypto {
    const val NONCE_BYTES = 16
    private const val PROTOCOL = "urdimbre game 1"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private val random = SecureRandom()

    fun nonce() = ByteArray(NONCE_BYTES).also(random::nextBytes)

    /** Primero se envía solo [commitment]: así nadie puede buscar después una clave que dé el mismo código. */
    class Handshake {
        private val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val key: ByteArray = pair.public.encoded
        val nonce = nonce()
        val commitment = sha256(text("commitment"), key, nonce)

        /** Las claves y el código que compara la persona. */
        fun finish(theirKey: ByteArray, theirNonce: ByteArray): Pair<LinkKeys, String> {
            if (theirNonce.size != NONCE_BYTES) throw GeneralSecurityException("Tamaño inesperado")
            val shared = KeyAgreement.getInstance("ECDH").run {
                init(pair.private)
                doPhase(checkedKey(theirKey), true)
                generateSecret()
            }
            val transcript = sha256(commitment, key, nonce, theirKey, theirNonce)
            val secret = hmac(transcript, shared)
            val code = BigInteger(1, sha256(text("code"), transcript).copyOf(8)).mod(BigInteger.valueOf(1_000_000))
            return LinkKeys(hmac(secret, text("to game") + 1), hmac(secret, text("to urdimbre") + 1)) to code.toString().padStart(6, '0')
        }

        /** Un punto fuera de la curva podría revelar la clave privada. */
        private fun checkedKey(encoded: ByteArray): ECPublicKey {
            val theirs = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(encoded)) as ECPublicKey
            val curve = (pair.public as ECPublicKey).params.curve
            val p = (curve.field as ECFieldFp).p
            val x = theirs.w.affineX
            val y = theirs.w.affineY
            val valid = theirs.params.curve == curve && x.signum() >= 0 && y.signum() >= 0 && x < p && y < p &&
                (y * y - x * x * x - curve.a * x - curve.b).mod(p).signum() == 0
            if (!valid) throw GeneralSecurityException("La clave no es de la curva")
            return theirs
        }
    }

    /** [method] y [request] van en el sello: una respuesta solo sirve para la pregunta que la pidió. */
    fun seal(key: ByteArray, method: String, request: ByteArray, message: String): ByteArray {
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        return iv + cipher(Cipher.ENCRYPT_MODE, key, iv, method, request).doFinal(message.encodeToByteArray())
    }

    fun open(key: ByteArray, method: String, request: ByteArray, data: ByteArray): String {
        if (data.size <= IV_BYTES) throw GeneralSecurityException("Demasiado corto")
        val iv = data.copyOf(IV_BYTES)
        return cipher(Cipher.DECRYPT_MODE, key, iv, method, request).doFinal(data, IV_BYTES, data.size - IV_BYTES).decodeToString()
    }

    private fun cipher(mode: Int, key: ByteArray, iv: ByteArray, method: String, request: ByteArray) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        updateAAD(text(method) + request)
    }

    private fun text(what: String) = "$PROTOCOL $what".encodeToByteArray()

    private fun sha256(vararg parts: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").run { parts.forEach(::update); digest() }

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); doFinal(data) }
}
