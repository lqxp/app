package com.getqxchat.ui

import com.getqxchat.ui.screens.markdown.Token
import com.getqxchat.ui.screens.markdown.TokenKind
import com.getqxchat.ui.screens.markdown.highlight
import org.junit.Assert.assertEquals
import org.junit.Test

/** The colour tokenizer, mirroring the web parser tests. */
class MarkdownHighlightTest {
    @Test
    fun tokensJoinBackToTheCode() {
        val code = "fn main() {\n  let s = \"a\\\"b\"; // note\n  let n = 0x1F + 2.5;\n}"
        val tokens = highlight("rust", code)
        assertEquals(code, tokens.joinToString("") { it.text })
        val kinds = tokens.associate { it.text.trim() to it.kind }
        assertEquals(TokenKind.Keyword, kinds["fn"])
        assertEquals(TokenKind.String, kinds["\"a\\\"b\""])
        assertEquals(TokenKind.Comment, kinds["// note"])
        assertEquals(TokenKind.Number, kinds["0x1F"])
    }

    @Test
    fun unknownLanguageAndBigCodeStayUncoloured() {
        assertEquals(listOf(Token(TokenKind.Plain, "x = 1")), highlight("klingon", "x = 1"))
        assertEquals(1, highlight("js", "a".repeat(9000)).size)
    }

    @Test
    fun unterminatedStringsAndCommentsEndAtTheCodesEnd() {
        for (code in listOf("\"abc", "/* abc", "'a\nb", "`a\nb")) assertEquals(code, highlight("js", code).joinToString("") { it.text })
    }

    @Test
    fun pythonAndShellComments() {
        assertEquals(Token(TokenKind.Comment, "# c"), highlight("py", "x = 1 # c").last())
        assertEquals(Token(TokenKind.Comment, "# c"), highlight("sh", "echo hi # c").last())
    }
}
