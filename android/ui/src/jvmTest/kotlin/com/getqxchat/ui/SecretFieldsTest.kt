package com.getqxchat.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every secret field gives a service that reads the screen dots, never what is typed (see `onlyDots`). */
class SecretFieldsTest {
    @Test
    fun everySecretFieldGivesOnlyDots() {
        val calls = File("src").walk().filter { it.extension == "kt" && "Main" in it.path }.flatMap { file ->
            val lines = file.readLines()
            lines.indices.filter { Regex("""SecureTextField\(""").containsMatchIn(lines[it]) }
                .map { "${file.name}:${it + 1}" to lines.subList(it, minOf(it + 3, lines.size)).joinToString("\n") }
        }.toList()
        assertTrue("found ${calls.size} secret fields", calls.size >= 7)
        assertEquals(emptyList<String>(), calls.filterNot { ".onlyDots(" in it.second }.map { it.first })
    }
}
