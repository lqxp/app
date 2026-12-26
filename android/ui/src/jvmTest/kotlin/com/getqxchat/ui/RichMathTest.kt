package com.getqxchat.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.onAllNodesWithContentDescription
import com.getqxchat.core.MathFont
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.screens.markdown.MessageBody
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.richmath.DiagramLimits
import com.getqxchat.ui.screens.richmath.MathFace
import com.getqxchat.ui.screens.richmath.MathOp
import com.getqxchat.ui.screens.richmath.MathResult
import com.getqxchat.ui.screens.richmath.ParsedDiagram
import com.getqxchat.ui.screens.richmath.RichKind
import com.getqxchat.ui.screens.richmath.RichMathBlock
import com.getqxchat.ui.screens.richmath.RichRefusal
import com.getqxchat.ui.screens.richmath.layoutDiagram
import com.getqxchat.ui.screens.richmath.layoutMath
import com.getqxchat.ui.screens.richmath.parseDiagram
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Math formulas and diagrams drawn natively: the shared diagram
// vectors, the bounded RaTeX layout through the FFI, no network reachable
// from the renderer, and screenshots.
@OptIn(ExperimentalTestApi::class)
class RichMathTest {
    // A minimal JSON reader for the vectors file (the module has no JSON library).
    private class Json(private val s: String) {
        private var i = 0
        fun value(): Any? {
            ws()
            return when (s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> { i += 4; true }
                'f' -> { i += 5; false }
                'n' -> { i += 4; null }
                else -> num()
            }
        }
        private fun ws() { while (s[i].isWhitespace()) i++ }
        private fun obj(): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            i++
            ws()
            if (s[i] == '}') { i++; return m }
            while (true) {
                ws(); val k = str(); ws(); i++
                m[k] = value(); ws()
                if (s[i++] == '}') return m
            }
        }
        private fun arr(): List<Any?> {
            val l = mutableListOf<Any?>()
            i++
            ws()
            if (s[i] == ']') { i++; return l }
            while (true) {
                l += value(); ws()
                if (s[i++] == ']') return l
            }
        }
        private fun str(): String {
            val b = StringBuilder()
            i++
            while (s[i] != '"') {
                if (s[i] == '\\') {
                    i++
                    when (s[i]) {
                        'n' -> b.append('\n')
                        't' -> b.append('\t')
                        'u' -> { b.append(s.substring(i + 1, i + 5).toInt(16).toChar()); i += 4 }
                        else -> b.append(s[i])
                    }
                } else b.append(s[i])
                i++
            }
            i++
            return b.toString()
        }
        private fun num(): Double {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            return s.substring(start, i).toDouble()
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun vectors(): List<Map<String, Any?>> {
        val text = requireNotNull(javaClass.getResource("/richmath/diagram-vectors.json")).readText()
        return (Json(text).value() as Map<String, Any?>)["cases"] as List<Map<String, Any?>>
    }

    private fun expected(ok: Map<*, *>): String {
        val nodes = (ok["nodes"] as List<*>).joinToString(";") { n -> (n as Map<*, *>).let { "${it["id"]}|${it["label"]}|${it["shape"]}" } }
        val edges = (ok["edges"] as List<*>).joinToString(";") { e -> (e as Map<*, *>).let { "${it["from"]}|${it["to"]}|${it["label"]}|${it["line"]}|${it["arrow"]}" } }
        return "${ok["dir"]}#$nodes#$edges"
    }

    private fun actual(p: ParsedDiagram): String = when (p) {
        is ParsedDiagram.Refused -> "refused:" + p.why.name.replaceFirstChar { it.lowercase() }
        is ParsedDiagram.Ok -> p.diagram.let { d ->
            val nodes = d.nodes.joinToString(";") { "${it.id}|${it.label}|${it.shape.name.lowercase()}" }
            val edges = d.edges.joinToString(";") { "${it.from}|${it.to}|${it.label}|${it.line.name.lowercase()}|${it.arrow}" }
            "${d.dir}#$nodes#$edges"
        }
    }

    @Test
    fun diagramParserPassesTheSharedVectors() {
        val cases = vectors()
        assertTrue(cases.size >= 25)
        for (c in cases) {
            val src = c["src"] as String
            val want = (c["refused"] as String?)?.let { "refused:$it" } ?: expected(c["ok"] as Map<*, *>)
            assertEquals(src, want, actual(parseDiagram(src)))
        }
    }

    @Test
    fun diagramLimits() {
        val nodes = (0..DiagramLimits.MAX_NODES).joinToString("\n") { "n$it" }
        assertEquals("refused:tooBig", actual(parseDiagram("graph TD\n$nodes")))
        val edges = (0..DiagramLimits.MAX_EDGES).joinToString("\n") { "a${it % 5}-->b${it % 7}" }
        assertEquals("refused:tooBig", actual(parseDiagram("graph TD\n$edges")))
        assertEquals("refused:tooBig", actual(parseDiagram("graph TD\nA[${"x".repeat(DiagramLimits.MAX_CHARS)}]")))
        assertEquals("refused:tooBig", actual(parseDiagram("graph TD\nA[${"x".repeat(DiagramLimits.MAX_LABEL + 1)}]")))
    }

    @Test
    fun diagramLayoutKeepsNodesApartAndInside() {
        val d = (parseDiagram("graph TD\nA-->B\nA-->C\nA-->D\nD-->A") as ParsedDiagram.Ok).diagram
        val l = layoutDiagram(d) { it.length * 8f }
        for (n in l.nodes) {
            assertTrue(n.x - n.w / 2 >= 0 && n.y - n.h / 2 >= 0 && n.x + n.w / 2 <= l.width && n.y + n.h / 2 <= l.height)
        }
        val row = l.nodes.drop(1).sortedBy { it.x }
        for (i in 1 until row.size) assertTrue(row[i].x - row[i].w / 2 > row[i - 1].x + row[i - 1].w / 2)
        val big = (0 until DiagramLimits.MAX_EDGES).joinToString("\n") { "n${it % 50}-->n${(it * 7 + 3) % 50}" }
        val start = System.nanoTime()
        layoutDiagram((parseDiagram("graph TD\n$big") as ParsedDiagram.Ok).diagram) { it.length * 8f }
        assertTrue((System.nanoTime() - start) / 1_000_000 < 200)
    }

    @Test
    fun fontEnumsMatchTheLibrary() {
        assertEquals(MathFont.entries.map { it.name.replace("_", "") }, MathFace.entries.map { it.name.uppercase() })
    }

    @Test
    fun formulasLayOutThroughTheLibrary() {
        val r = layoutMath("""\frac{a}{b} + \sqrt{x}""", display = true)
        assertTrue(r is MathResult.Drawn)
        val ops = (r as MathResult.Drawn).drawing.ops
        assertTrue(ops.any { it is MathOp.Glyph && it.code == 'a'.code })
        assertTrue(ops.any { it is MathOp.Line || it is MathOp.Rect })
    }

    @Test
    fun hostileFormulasAreRefusedQuickly() {
        val cases = listOf(
            """\href{https://evil.example}{x}""" to RichRefusal.Unsupported,
            """\url{https://evil.example}""" to RichRefusal.Unsupported,
            """\includegraphics{https://evil.example/a.png}""" to RichRefusal.Unsupported,
            """\htmlClass{x}{y}""" to RichRefusal.Unsupported,
            """\htmlData{a=b}{y}""" to RichRefusal.Unsupported,
            """\def\a{\a\a}\a""" to null,
            "x+".repeat(2000) to RichRefusal.TooLong,
            "{".repeat(500) + "x" + "}".repeat(500) to null,
        )
        for ((tex, want) in cases) {
            val start = System.nanoTime()
            val r = layoutMath(tex, display = true)
            assertTrue(tex.take(40), (System.nanoTime() - start) / 1_000_000 < 1500)
            assertTrue(tex.take(40), r is MathResult.Refused)
            if (want != null) assertEquals(tex.take(40), want, (r as MathResult.Refused).why)
        }
    }

    @Suppress("UNCHECKED_CAST")
    @Test
    fun sharedHostileVectorsAreRefused() {
        val text = requireNotNull(javaClass.getResource("/richmath/math-hostile-vectors.json")).readText()
        val cases = (Json(text).value() as Map<String, Any?>)["cases"] as List<Map<String, Any?>>
        assertTrue(cases.size >= 20)
        for (c in cases) {
            val tex = c["tex"] as String
            val start = System.nanoTime()
            val r = layoutMath(tex, display = true)
            assertTrue(tex.take(40), (System.nanoTime() - start) / 1_000_000 < 1500)
            assertTrue(tex.take(40), r is MathResult.Refused)
            val want = when (c["want"]) {
                "unsupported" -> RichRefusal.Unsupported
                "tooLong" -> RichRefusal.TooLong
                "tooComplex" -> RichRefusal.TooComplex
                else -> null
            }
            if (want != null) assertEquals(tex.take(40), want, (r as MathResult.Refused).why)
        }
    }

    @Test
    fun theRendererReachesNoNetworkAndNoScriptEngine() {
        // Every source file of the renderer, common and platform.
        val root = File(System.getProperty("user.dir"), "src")
        val files = root.walkTopDown().filter { it.isFile && it.path.contains("richmath") && it.extension == "kt" && !it.path.contains("jvmTest") }.toList()
        assertTrue(files.size >= 4)
        val banned = listOf("java.net", "javax.net", "okhttp", "ktor", "android.webkit", "WebView", "javax.script", "ScriptEngine", "URL(", "URI(", "Socket", "HttpClient", "openConnection", "ProcessBuilder", "Runtime.getRuntime")
        for (f in files) {
            val text = f.readText()
            for (b in banned) assertTrue("${f.name} uses $b", b !in text)
        }
        // The Rust side: qxp-richmath and its RaTeX dependencies only (checked in its own tests too).
        val crate = File(System.getProperty("user.dir"), "../../crates/qxp-richmath/src/lib.rs").readText()
        for (b in listOf("std::net", "std::fs", "std::process", "tokio", "reqwest")) assertTrue("qxp-richmath uses $b", b !in crate)
    }

    @Test
    fun aMarkdownMessageDrawsItsMathAndCapsHowMany() = runComposeUiTest {
        // 45 distinct display formulas and one inline one: the first 40 nodes draw, the rest show their source.
        val text = "Inline \$\\alpha\$ here\n\n" + (1..45).joinToString("\n\n") { "\$\$\nx_{$it}\n\$\$" }
        val m = Message(MessageId("m"), false, text, 1L, Delivery.Received, markdown = true)
        setContent { QxTheme(dark = false, strings = English) { Surface { Column { MessageBody(m, "") } } } }
        assertEquals(40, onAllNodesWithContentDescription(English.richMath.formula, useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(6, onAllNodesWithText(English.richMath.refused(RichRefusal.TooMany), useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun sourceToggleShowsTheSourceAndBack() = runComposeUiTest {
        setContent { QxTheme(dark = false, strings = English) { Surface { RichMathBlock(RichKind.MathBlock, """a^2+b^2""") } } }
        onNodeWithContentDescription(English.richMath.formula).assertExists()
        onAllNodesWithText(English.richMath.showSource)[0].performClick()
        onAllNodesWithText("""a^2+b^2""")[0].assertExists()
        onAllNodesWithText(English.richMath.showDrawing)[0].performClick()
        onNodeWithContentDescription(English.richMath.formula).assertExists()
    }
}
