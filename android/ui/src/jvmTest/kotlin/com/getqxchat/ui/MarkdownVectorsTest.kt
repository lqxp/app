package com.getqxchat.ui

import com.getqxchat.ui.screens.markdown.Align
import com.getqxchat.ui.screens.markdown.Block
import com.getqxchat.ui.screens.markdown.Inline
import com.getqxchat.ui.screens.markdown.MAX_DEPTH
import com.getqxchat.ui.screens.markdown.MAX_INPUT
import com.getqxchat.ui.screens.markdown.parseMarkdown
import com.getqxchat.ui.screens.markdown.safeHref
import com.getqxchat.ui.screens.markdown.usesMarkdown
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A small JSON reader: objects become maps, arrays lists, integers Long, strings String. */
internal class MiniJson(private val s: String) {
    private var i = 0
    fun read(): Any? = value().also { ws(); check(i == s.length) { "trailing JSON at $i" } }
    private fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
    private fun value(): Any? {
        ws()
        return when (val c = s[i]) {
            '{' -> {
                i++; val m = LinkedHashMap<String, Any?>(); ws()
                if (s[i] == '}') { i++; return m }
                while (true) {
                    ws(); val k = str(); ws(); check(s[i++] == ':'); m[k] = value(); ws()
                    if (s[i] == ',') i++ else { check(s[i++] == '}'); return m }
                }
                @Suppress("UNREACHABLE_CODE") m
            }
            '[' -> {
                i++; val l = ArrayList<Any?>(); ws()
                if (s[i] == ']') { i++; return l }
                while (true) {
                    l.add(value()); ws()
                    if (s[i] == ',') i++ else { check(s[i++] == ']'); return l }
                }
                @Suppress("UNREACHABLE_CODE") l
            }
            '"' -> str()
            't' -> { i += 4; true }
            'f' -> { i += 5; false }
            'n' -> { i += 4; null }
            else -> { check(c == '-' || c.isDigit()); val a = i; i++; while (i < s.length && (s[i].isDigit() || s[i] in ".eE+-")) i++; s.substring(a, i).toLong() }
        }
    }
    private fun str(): String {
        check(s[i++] == '"'); val b = StringBuilder()
        while (true) {
            val c = s[i++]
            when (c) {
                '"' -> return b.toString()
                '\\' -> when (val e = s[i++]) {
                    'n' -> b.append('\n'); 't' -> b.append('\t'); 'r' -> b.append('\r'); 'b' -> b.append('\b'); 'f' -> b.append('\u000C')
                    'u' -> { b.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                    else -> b.append(e)
                }
                else -> b.append(c)
            }
        }
    }
}

private fun inl(n: Inline): Map<String, Any?> = when (n) {
    is Inline.Text -> mapOf("t" to "text", "v" to n.v)
    Inline.Br -> mapOf("t" to "br")
    is Inline.Strong -> mapOf("t" to "strong", "c" to n.c.map(::inl))
    is Inline.Em -> mapOf("t" to "em", "c" to n.c.map(::inl))
    is Inline.Del -> mapOf("t" to "del", "c" to n.c.map(::inl))
    is Inline.Spoiler -> mapOf("t" to "spoiler", "c" to n.c.map(::inl))
    is Inline.Code -> mapOf("t" to "code", "v" to n.v)
    is Inline.MathInline -> mapOf("t" to "math-inline", "v" to n.v)
    is Inline.Mention -> mapOf("t" to "mention", "v" to n.v)
    is Inline.Link -> mapOf("t" to "link", "href" to n.href, "c" to n.c.map(::inl))
}

private fun blk(b: Block): Map<String, Any?> = when (b) {
    is Block.P -> mapOf("t" to "p", "c" to b.c.map(::inl))
    is Block.H -> mapOf("t" to "h", "level" to b.level.toLong(), "c" to b.c.map(::inl))
    is Block.Quote -> mapOf("t" to "quote", "c" to b.c.map(::blk))
    is Block.Ul -> mapOf("t" to "ul", "items" to b.items.map { it.map(::blk) })
    is Block.Ol -> mapOf("t" to "ol", "items" to b.items.map { it.map(::blk) })
    is Block.Code -> mapOf("t" to "code", "lang" to b.lang, "v" to b.v)
    is Block.MathBlock -> mapOf("t" to "math-block", "v" to b.v)
    is Block.Diagram -> mapOf("t" to "diagram", "lang" to b.lang, "v" to b.v)
    is Block.Table -> mapOf(
        "t" to "table",
        "align" to b.align.map { it.name.lowercase() },
        "head" to b.head.map { c -> c.map(::inl) },
        "rows" to b.rows.map { r -> r.map { c -> c.map(::inl) } },
    )
}

internal fun treeJson(blocks: List<Block>): List<Map<String, Any?>> = blocks.map(::blk)

private fun vectorsFile(): File {
    var dir: File? = File(System.getProperty("user.dir")).absoluteFile
    while (dir != null) {
        for (rel in listOf("lqxp", "../lqxp")) {
            val f = File(dir, "$rel/crates/qxp-vectors/data/markdown.json")
            if (f.isFile) return f
        }
        dir = dir.parentFile
    }
    error("markdown.json (the shared vectors) not found above ${System.getProperty("user.dir")}")
}

/** The parser against the vectors shared with the web parser, and against hostile input. */
class MarkdownVectorsTest {
    @Suppress("UNCHECKED_CAST")
    private val vectors = MiniJson(vectorsFile().readText()).read() as List<Map<String, Any?>>

    @Test
    fun theFileIsNotEmptyAndNamesAreUnique() {
        assertTrue(vectors.size > 80)
        assertEquals(vectors.size, vectors.map { it["name"] }.toSet().size)
    }

    @Test
    fun everyVectorAgrees() {
        val bad = vectors.mapNotNull { v ->
            val got = treeJson(parseMarkdown(v["in"] as String))
            if (got == v["out"]) null else "${v["name"]}\n  in : ${v["in"]}\n  got: $got\n  out: ${v["out"]}"
        }
        assertEquals("${bad.size} of ${vectors.size} vectors disagree:\n" + bad.take(15).joinToString("\n"), 0, bad.size)
    }

    private fun json(t: List<Block>) = treeJson(t).toString()

    private fun depth(blocks: List<Block>): Int {
        var max = 0
        fun inl(nodes: List<Inline>, d: Int) {
            for (n in nodes) {
                max = maxOf(max, d)
                when (n) {
                    is Inline.Strong -> inl(n.c, d + 1)
                    is Inline.Em -> inl(n.c, d + 1)
                    is Inline.Del -> inl(n.c, d + 1)
                    is Inline.Spoiler -> inl(n.c, d + 1)
                    is Inline.Link -> { assertTrue(safeHref(n.href)); inl(n.c, d + 1) }
                    else -> {}
                }
            }
        }
        fun blocks(list: List<Block>, d: Int) {
            for (b in list) {
                max = maxOf(max, d)
                when (b) {
                    is Block.P -> inl(b.c, 0)
                    is Block.H -> inl(b.c, 0)
                    is Block.Quote -> blocks(b.c, d + 1)
                    is Block.Ul -> b.items.forEach { blocks(it, d + 1) }
                    is Block.Ol -> b.items.forEach { blocks(it, d + 1) }
                    is Block.Table -> { b.head.forEach { inl(it, 0) }; b.rows.forEach { r -> r.forEach { inl(it, 0) } } }
                    else -> {}
                }
            }
        }
        blocks(blocks, 0)
        return max
    }

    @Test
    fun htmlAndScriptStayText() {
        val text = "<img src=x onerror=alert(1)><script>alert(2)</script> <a href=\"javascript:x\">y</a>"
        assertEquals(listOf(Block.P(listOf(Inline.Text(text)))), parseMarkdown(text))
    }

    @Test
    fun onlyHttpHttpsAndMailtoBecomeLinks() {
        for (url in listOf("javascript:alert(1)", "JaVaScRiPt:alert(1)", "data:text/html,x", "vbscript:x", "file:///etc/passwd", "//evil.org", "/relative", "https://", "http:///x", "java\nscript:x", "https://a.org/\u0000", "https://a.org/ b", "https://a.org/​", "httpſ://a.org", "mailto: x")) {
            assertFalse(url, json(parseMarkdown("[x]($url)")).contains("link"))
        }
        for (url in listOf("https://a.org", "http://a.org/x?y=1#z", "mailto:a@b.org", "HTTPS://A.ORG")) assertTrue(url, json(parseMarkdown("[x]($url)")).contains("link"))
    }

    @Test
    fun aLinkTargetIsKeptWholeSoThePageCanShowIt() {
        val got = parseMarkdown("[https://good.org](https://evil.org/x)")
        assertEquals(listOf(Block.P(listOf(Inline.Link("https://evil.org/x", listOf(Inline.Text("https://good.org")))))), got)
    }

    @Test
    fun quoteEmphasisAndListNestingStopAtTheBound() {
        assertTrue(depth(parseMarkdown("> ".repeat(500) + "deep")) <= MAX_DEPTH + 1)
        assertTrue(depth(parseMarkdown(">>> ".repeat(500) + "deep")) <= MAX_DEPTH + 1)
        val marks = "**_~~||".repeat(60) + "x" + "||~~_**".repeat(60)
        assertTrue(depth(parseMarkdown(marks)) <= MAX_DEPTH + 2)
        val list = (0 until 100).joinToString("\n") { "  ".repeat(it) + "- x" }
        assertTrue(depth(parseMarkdown(list)) <= MAX_DEPTH + 1)
    }

    @Test
    fun inputOverTheBoundIsOnePlainParagraph() {
        val big = "**x** " + "a".repeat(MAX_INPUT)
        assertEquals(listOf(Block.P(listOf(Inline.Text(big)))), parseMarkdown(big))
        val t0 = System.nanoTime()
        assertEquals(1, parseMarkdown("*a ".repeat(2_000_000)).size)
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 200)
    }

    @Test
    fun theWorstInputsAtTheBoundFinishQuickly() {
        parseMarkdown("warm **up** [a](https://a.org)\n- x")
        for (unit in listOf("*a ", "**", "[", "`", "||", "\$a ", "_a", "| a |\n", "- ", "> ", "[a](", "@ab ")) {
            val text = unit.repeat(MAX_INPUT / unit.length)
            val t0 = System.nanoTime()
            val tree = parseMarkdown(text)
            val ms = (System.nanoTime() - t0) / 1_000_000
            assertTrue("'$unit' took $ms ms", ms < 300)
            depth(tree)
        }
    }

    @Test
    fun tableSizeIsBounded() {
        val wide = "|a".repeat(40) + "|\n" + "|-".repeat(40) + "|\n"
        assertFalse(json(parseMarkdown(wide)).contains("table"))
        val table = parseMarkdown("| a |\n|---|\n" + "| x |\n".repeat(300)).first() as Block.Table
        assertEquals(100, table.rows.size)
        assertEquals(listOf(Align.None), table.align)
    }

    @Test
    fun aLoneSurrogateOrControlCharactersDoNotBreakIt() {
        assertTrue(parseMarkdown("\ud800 **a\u0000b** ‮\n\u0007").isNotEmpty())
    }

    @Test
    fun usesMarkdownIgnoresPlainTextAndMentions() {
        assertFalse(usesMarkdown(parseMarkdown("hello\nthere @bob")))
        assertFalse(usesMarkdown(parseMarkdown("5 * 3 * 2, snake_case")))
        for (t in listOf("**a**", "_a_", "`a`", "||a||", "[a](https://a.org)", "# a", "> a", "- a", "```\na\n```", "\$x\$", "| a |\n|---|")) assertTrue(t, usesMarkdown(parseMarkdown(t)))
    }
}
