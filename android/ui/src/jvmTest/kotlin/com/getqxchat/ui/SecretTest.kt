package com.getqxchat.ui

import com.getqxchat.ui.core.Secret
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SecretTest {
    private fun Secret.bytes(): ByteArray = withBytes { it.copyOf() }

    @Test
    fun encodesUtf8WithoutAString() {
        // ASCII, two-byte, three-byte and a surrogate pair.
        for (text in listOf("correct horse", "été", "日本語", "clé 🔑 ok")) {
            assertArrayEquals(text, text.encodeToByteArray(), Secret.of(StringBuilder(text)).bytes())
        }
        // A lone surrogate becomes U+FFFD as in the web client's
        // TextEncoder, so a passphrase gives the same bytes there; the JVM's
        // own encoder would write '?' instead.
        val fffd = byteArrayOf(0xEF.toByte(), 0xBF.toByte(), 0xBD.toByte())
        assertArrayEquals(byteArrayOf('a'.code.toByte()) + fffd + 'b'.code.toByte(), Secret.of("a\uD800b").bytes())
        assertArrayEquals(fffd, Secret.of("\uDC00").bytes())
    }

    @Test
    fun recoveryWordsAreLoweredAndSpacedOnce() {
        val words = Secret.words("  Abandon\tABILITY \n able  ")
        assertEquals("abandon ability able", words.bytes().decodeToString())
        assertEquals(listOf("abandon", "ability", "able"), words.words())
        assertTrue(Secret.words(" \t ").isEmpty())
    }

    @Test
    fun closingZeroesTheBytes() {
        val secret = Secret.of("correct horse")
        val inside = secret.withBytes { it }
        secret.close()
        assertTrue(secret.closed)
        assertTrue(inside.all { it == 0.toByte() })
        assertEquals(emptyList<String>(), secret.words())
        try {
            secret.withBytes { it.size }
            fail("a closed secret was read")
        } catch (_: IllegalStateException) {
            // expected
        }
    }

    @Test
    fun joiningClosesTheParts() {
        val parts = listOf(Secret.words("Zoo"), Secret.words("abandon"))
        val joined = Secret.join(parts)
        assertEquals("zoo abandon", joined.bytes().decodeToString())
        assertTrue(parts.all { it.closed })
    }
}
