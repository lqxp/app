package com.getqxchat.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * No modal dialog in any source of the apps: every transient
 * surface goes through QxSheet. The system file chooser (AWT FileDialog)
 * is the platform's own window, not one of ours.
 */
class NoModalDialogsTest {
    @Test
    fun noSourceOpensADialog() {
        val roots = listOf("src", "../app/src/main", "../../desktop/src/jvmMain").map(::File).filter(File::isDirectory)
        assertEquals("source roots found from ${File(".").absolutePath}", 3, roots.size)
        val call = Regex("""\b(AlertDialog|BasicAlertDialog|DatePickerDialog|TimePickerDialog|DialogWindow|Dialog)\s*\(""")
        val found = roots.flatMap { root -> root.walk().filter { it.extension == "kt" && "jvmTest" !in it.path }.toList() }
            .flatMap { f -> f.readLines().withIndex().filter { (_, l) -> call.containsMatchIn(l) && "FileDialog" !in l }.map { (i, l) -> "${f.path}:${i + 1}: ${l.trim()}" } }
        assertEquals(emptyList<String>(), found)
    }
}
