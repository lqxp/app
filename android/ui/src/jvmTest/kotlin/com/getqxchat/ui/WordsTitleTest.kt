package com.getqxchat.ui

import com.getqxchat.ui.i18n.Strings
import org.junit.Assert.assertTrue
import org.junit.Test

/** The recovery words are English in every language (BIP39): the page's title says so. */
class WordsTitleTest {
    @Test
    fun theTitleSaysTheWordsAreEnglish() {
        for ((language, english) in listOf("fr" to "anglais", "es" to "inglés", "ru" to "английск", "pl" to "angielsk")) {
            val title = Strings.forLanguage(language).arrival.wordsTitle
            assertTrue(title, english in title)
        }
    }
}
