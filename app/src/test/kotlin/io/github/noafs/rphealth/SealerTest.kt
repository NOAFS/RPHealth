package io.github.noafs.rphealth

import io.github.noafs.rphealth.backup.DamagedCopy
import io.github.noafs.rphealth.backup.Passwords
import io.github.noafs.rphealth.backup.Sealer
import io.github.noafs.rphealth.core.Language
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SealerTest {
    private val sealer = Sealer(workFactor = 4)
    private val text = "{\"héroe\":\"Íñigo\"}".repeat(9_000)

    @Test
    fun `la copia se abre solo con su contrasena`() {
        val lock = sealer.lock("Año nuevo 2027")
        for (copy in listOf(sealer.seal(lock, text), sealer.seal("Año nuevo 2027", text))) {
            assertTrue(Sealer.looksRight(copy))
            assertEquals(text, sealer.open(" Año nuevo 2027 ", copy)!!.text)
            assertEquals("la misma, con la tilde suelta", text, sealer.open("An\u0303o nuevo 2027", copy)!!.text)
            assertNull(sealer.open("año nuevo 2027", copy))
            assertFalse("no se lee nada sin abrirla", "roe\":\"" in copy.toString(Charsets.ISO_8859_1))
        }
        assertEquals(lock, sealer.open("Año nuevo 2027", sealer.seal(lock, text))!!.lock)
        assertNotEquals("cada vez es distinta", sealer.seal(lock, text).toList(), sealer.seal(lock, text).toList())
    }

    @Test
    fun `una copia tocada o cortada no se abre`() {
        for (copy in listOf(sealer.seal(sealer.lock("contraseña"), text), sealer.seal("contraseña", text))) {
            val touched = copy.copyOf().also { it[it.size * 2 / 3] = (it[it.size * 2 / 3] + 1).toByte() }
            for (bad in listOf(touched, copy.copyOf(copy.size / 2))) assertThrows(DamagedCopy::class.java) { sealer.open("contraseña", bad) }
        }
        for (other in listOf("", "PK", "<html>", "{}")) assertFalse(other, Sealer.looksRight(other.encodeToByteArray()))
    }

    @Test
    fun `lleva dentro lo que hace falta para abrirla sin el juego`() {
        val names = ZipInputStream(ByteArrayInputStream(sealer.seal(sealer.lock("contraseña"), text))).use { zip -> generateSequence { zip.nextEntry }.map { it.name }.toList() }
        assertEquals(listOf("key.age", "copy.age"), names)
    }

    @Test
    fun `con el coste de verdad tambien se abre`() {
        val real = Sealer()
        assertEquals(text, real.open("contraseña", real.seal("contraseña", text))!!.text)
    }

    @Test
    fun `propone seis palabras y no acepta una corta`() {
        for (l in Language.entries) {
            val words = Passwords.suggest(l)
            assertEquals(6, words.split(' ').size)
            assertTrue(Passwords.isAcceptable(words))
            assertNotEquals(words, Passwords.suggest(l))
        }
        for (bad in listOf("", "corta", "aaaaaaaaaaaaaaaa", "   once letra   ")) assertFalse(bad, Passwords.isAcceptable(bad))
        assertTrue(Passwords.isAcceptable("Mi gato Lolo"))
    }
}
