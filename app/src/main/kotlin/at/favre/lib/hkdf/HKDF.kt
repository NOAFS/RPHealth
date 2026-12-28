package at.favre.lib.hkdf

import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.params.HKDFParameters

/**
 * Ocupa el lugar de la biblioteca con este nombre, que pide kage, para no tener que fiarse de una más. No calcula nada: lo hace
 * Bouncy Castle, que kage también necesita. Está solo lo que kage usa: si una versión nueva usa más, fallan las pruebas del cifrado.
 */
class HKDF private constructor() {
    fun extract(salt: ByteArray?, inputKeyingMaterial: ByteArray): ByteArray =
        HKDFBytesGenerator(SHA256Digest()).extractPRK(salt, inputKeyingMaterial)

    fun expand(pseudoRandomKey: ByteArray, info: ByteArray?, outLengthBytes: Int): ByteArray =
        generate(HKDFParameters.skipExtractParameters(pseudoRandomKey, info), outLengthBytes)

    fun extractAndExpand(saltExtract: ByteArray?, inputKeyingMaterial: ByteArray, infoExpand: ByteArray?, outLengthByte: Int): ByteArray =
        generate(HKDFParameters(inputKeyingMaterial, saltExtract, infoExpand), outLengthByte)

    private fun generate(parameters: HKDFParameters, length: Int): ByteArray {
        val out = ByteArray(length)
        HKDFBytesGenerator(SHA256Digest()).apply { init(parameters) }.generateBytes(out, 0, length)
        return out
    }

    companion object {
        @JvmStatic fun fromHmacSha256() = HKDF()
    }
}
