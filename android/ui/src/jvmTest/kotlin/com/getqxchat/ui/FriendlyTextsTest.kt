package com.getqxchat.ui

import java.io.File
import org.junit.Test
import org.junit.Assert.assertEquals

/** The app speaks to one person: tu, tú, ты. "Vous" stays only where it means the two people of a chat. */
class FriendlyTextsTest {
    private val polite = Regex("(?iu)(?<!entre )\\b(vous|votre)\\b(?! conversation)|\\busted|(?<!\\p{L})(вы|вас|вам|ваш)(?!\\p{L})|\\p{L}+[йи]те(сь)?(?!\\p{L})")

    @Test
    fun noPageIsPolite() {
        val files = File("src/commonMain/kotlin/com/getqxchat/ui/i18n").listFiles()!!.filter { it.extension == "kt" }
        val texts = files.flatMap { f -> Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(f.readText()).map { it.groupValues[1] } }
        assertEquals(emptyList<String>(), texts.filter(polite::containsMatchIn))
    }
}
