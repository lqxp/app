package com.getqxchat.ui

import com.getqxchat.ui.screens.search.snippet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun hits(text: String, query: String) = snippet(text, query).filter { it.hit }.map { it.text }

/** The cases of the web client's snippet.test.ts. */
class SearchSnippetTest {
    @Test
    fun marksWordsByTheirStartIgnoringCaseAndAccents() {
        assertEquals(listOf("Café", "gar"), hits("Le Café de la gare est fermé", "cafe gar"))
        assertEquals(listOf("Привет"), hits("Привет, Мир", "привет"))
    }

    @Test
    fun doesNotMarkTheMiddleOfAWordOrOneLetterWords() {
        assertEquals(emptyList<String>(), hits("a bcafe cafe", "afe"))
        assertEquals(emptyList<String>(), hits("a b c", "a"))
    }

    @Test
    fun piecesJoinToTheTextShortenedAroundTheFirstHit() {
        val text = "lorem ipsum ".repeat(30) + "needle " + "dolor ".repeat(40)
        val pieces = snippet(text, "needle")
        assertEquals("…", pieces.first().text)
        assertEquals("…", pieces.last().text)
        assertEquals(listOf("needle"), pieces.filter { it.hit }.map { it.text })
        assertTrue(pieces.joinToString("") { it.text }.length < 160)
    }

    @Test
    fun noQueryMarksNothingAndTextStaysText() {
        val pieces = snippet("<b>x</b>", "")
        assertEquals(1, pieces.size)
        assertEquals("<b>x</b>", pieces[0].text)
        assertEquals(false, pieces[0].hit)
    }

    @Test
    fun aLongQueryOrOddCharactersDoNotBreakIt() {
        snippet("İstanbul 😀 ́", "i̇stanbul ".repeat(50))
        // An astral character before the hit keeps the marks on the right letters.
        assertEquals(listOf("needle"), hits("😀😀 needle", "needle"))
    }
}
