package com.getqxchat.ui.screens.markdown

/**
 * Markdown subset of QxChat messages: text in, a bounded node tree out.
 * A rule-by-rule port of the web parser (`client/src/features/markdown/parser.ts`); both are
 * tested against the same vectors (`qxp-vectors/data/markdown.json`). Keep them in step: a
 * rule changed there changes a vector, then this file.
 *
 * Whitespace here means space, tab, line feed and carriage return only (no Unicode spaces).
 */

/** Longer input is shown as plain text, unparsed. */
const val MAX_INPUT = 4096
/** Nesting of quotes and of inline marks; deeper text stays literal. */
const val MAX_DEPTH = 6
private const val MAX_LIST_LEVEL = 5
private const val MAX_COLUMNS = 20
private const val MAX_ROWS = 100
private const val MAX_URL = 2048
private const val MAX_LANG = 20

private const val ESCAPABLE = "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~"

// JS `.` does not match these four line terminators; Java's does not match a few more, so spell it out.
private const val DOT = "[^\\n\\r\\u2028\\u2029]"
private val LIST_RE = Regex("^( *)([-*+]|\\d{1,9}[.)])[ \\t]+([^ \\t]$DOT*)")
private val FENCE_RE = Regex("^ {0,3}```([^`]*)")
private val FENCE_END_RE = Regex("^ {0,3}```[ \\t]*")
private val HEADING_RE = Regex("^ {0,3}(#{1,4})[ \\t]+($DOT*)")
private val QUOTE_RE = Regex("^ {0,3}>")
private val QUOTE_REST_RE = Regex("^ {0,3}>>>[ ]?")
private val QUOTE_STRIP_RE = Regex("^ {0,3}>[ ]?")
private val ONE_MATH_RE = Regex("^[ \\t]*\\$\\$($DOT+)\\$\\$[ \\t]*")
private val LANG_RE = Regex("^[A-Za-z0-9_+#.-]+")
private val ALIGN_RE = Regex("^:?-+:?")

private fun isWs(c: Char?): Boolean = c == ' ' || c == '\t' || c == '\n' || c == '\r'
private fun isAlnum(c: Char?): Boolean = c != null && c.isLetterOrDigit()
private fun isWordChar(c: Char?): Boolean = c != null && (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '_' || c == '.')
private fun isBlank(s: String): Boolean = trimWs(s).isEmpty()

/** The `\s` of JavaScript regular expressions. */
private fun isJsSpace(c: Char): Boolean = when (c) {
    ' ', '\t', '\n', '\u000B', '\u000C', '\r', ' ', ' ', ' ', ' ', ' ', ' ', '　', '﻿' -> true
    else -> c in ' '..' '
}

private fun trimWs(s: String): String {
    var a = 0
    var b = s.length
    while (a < b && isWs(s[a])) a++
    while (b > a && isWs(s[b - 1])) b--
    return s.substring(a, b)
}

private fun String.at(i: Int): Char? = getOrNull(i)

/** Case-insensitive for ASCII letters only, as a JavaScript `/i` regular expression without `u`. */
private fun startsWithAscii(s: String, prefix: String): Boolean {
    if (s.length < prefix.length) return false
    for (n in prefix.indices) {
        val a = s[n]
        val b = if (a in 'A'..'Z') a + 32 else a
        if (b != prefix[n]) return false
    }
    return true
}

/** Only http, https and mailto, no space or control character, a host or a mailbox. */
fun safeHref(url: String): Boolean {
    if (url.isEmpty() || url.length > MAX_URL) return false
    // Controls, spaces (also no-break) and invisible format characters, as in parser.ts.
    for (c in url) {
        val k = c.code
        if (k <= 0x20 || k in 0x7f..0xa0 || k in 0x200b..0x200f || k in 0x2028..0x202f || k in 0x2060..0x206f || k == 0xfeff) return false
    }
    fun host(prefix: String): Boolean {
        if (!startsWithAscii(url, prefix)) return false
        val c = url.at(prefix.length)
        return c != null && c != '/' && c != '?' && c != '#'
    }
    if (host("https://") || host("http://")) return true
    return startsWithAscii(url, "mailto:") && url.at(7)?.let { !isJsSpace(it) } == true
}

private fun plainInline(s: String): List<Inline> {
    val out = ArrayList<Inline>()
    s.split("\n").forEachIndexed { i, line ->
        if (i > 0) out.add(Inline.Br)
        if (line.isNotEmpty()) out.add(Inline.Text(line))
    }
    return out
}

// ---------------------------------------------------------------- inline

/** The end of a closer of [delim] (a run of one mark) at or after [from], or -1. */
private fun findCloser(s: String, delim: String, from: Int): Int {
    val mark = delim[0]
    var j = from
    while (true) {
        val idx = s.indexOf(delim, j)
        if (idx < 0) return -1
        var run = 0
        while (s.at(idx + run) == mark) run++
        val escaped = s.at(idx - 1) == '\\'
        val wsBefore = isWs(s.at(idx - 1))
        if (delim.length == 1) {
            if (run == 1 && !escaped && !wsBefore && !(mark == '_' && isAlnum(s.at(idx + 1)))) return idx
            j = idx + run
        } else {
            val at = idx + run - delim.length
            if (!escaped && !wsBefore && !(mark == '_' && isAlnum(s.at(at + delim.length)))) return at
            j = idx + run
        }
    }
}

private class LinkAt(val label: String, val href: String, val end: Int)

/** `[label](url)` at [i]: label without a line break, url without space, balanced brackets of parentheses. */
private fun tryLink(s: String, i: Int): LinkAt? {
    var k = i + 1
    while (k < s.length && s[k] != ']') {
        if (s[k] == '\n') return null
        k += if (s[k] == '\\') 2 else 1
    }
    if (k >= s.length || s.at(k + 1) != '(') return null
    var m = k + 2
    var open = 1
    while (m < s.length) {
        val ch = s[m]
        if (ch == '(') open++ else if (ch == ')' && --open == 0) break
        m++
    }
    if (m >= s.length) return null
    val label = s.substring(i + 1, k)
    val href = s.substring(k + 2, m)
    if (isBlank(label) || !safeHref(href)) return null
    return LinkAt(label, href, m + 1)
}

private fun parseInline(s: String, depth: Int, inLink: Boolean = false): List<Inline> {
    if (depth > MAX_DEPTH) return plainInline(s)
    val out = ArrayList<Inline>()
    val buf = StringBuilder()
    fun flush() {
        if (buf.isNotEmpty()) out.add(Inline.Text(buf.toString()))
        buf.setLength(0)
    }
    var i = 0
    while (i < s.length) {
        val c = s[i]
        if (c == '\\') {
            val next = s.at(i + 1)
            if (next != null && ESCAPABLE.indexOf(next) >= 0) {
                buf.append(next)
                i += 2
            } else {
                buf.append(c)
                i++
            }
        } else if (c == '\n') {
            flush()
            out.add(Inline.Br)
            i++
        } else if (c == '`') {
            var k = 0
            while (s.at(i + k) == '`') k++
            var j = i + k
            var end = -1
            while (j < s.length) {
                val at = s.indexOf('`', j)
                if (at < 0) break
                var r = 0
                while (s.at(at + r) == '`') r++
                if (r == k) {
                    end = at
                    break
                }
                j = at + r
            }
            if (end < 0) {
                repeat(k) { buf.append('`') }
                i += k
            } else {
                var code = s.substring(i + k, end)
                if (code.length >= 2 && code.startsWith(" ") && code.endsWith(" ") && !isBlank(code)) code = code.substring(1, code.length - 1)
                flush()
                out.add(Inline.Code(code))
                i = end + k
            }
        } else if (c == '$') {
            if (s.at(i + 1) == '$') {
                buf.append("$$")
                i += 2
                continue
            }
            var j = i + 1
            while (j < s.length && s[j] != '$') j += if (s[j] == '\\') 2 else 1
            val body = s.substring(i + 1, minOf(j, s.length))
            val digit = s.at(j + 1)?.let { it in '0'..'9' } == true
            if (j < s.length && body.isNotEmpty() && !isWs(body.first()) && !isWs(body.last()) && '\n' !in body && !digit) {
                flush()
                out.add(Inline.MathInline(body))
                i = j + 1
            } else {
                buf.append('$')
                i++
            }
        } else if (c == '|' && s.at(i + 1) == '|') {
            val j = s.indexOf("||", i + 2)
            val body = if (j < 0) "" else s.substring(i + 2, j)
            if (j > 0 && !isBlank(body)) {
                flush()
                out.add(Inline.Spoiler(parseInline(body, depth + 1, inLink)))
                i = j + 2
            } else {
                buf.append('|')
                i++
            }
        } else if (c == '[' && !inLink) {
            val link = tryLink(s, i)
            if (link != null) {
                flush()
                out.add(Inline.Link(link.href, parseInline(link.label, depth + 1, true)))
                i = link.end
            } else {
                buf.append(c)
                i++
            }
        } else if (c == '*' || c == '_' || c == '~') {
            val delim = if (s.startsWith("$c$c", i)) "$c$c" else "$c"
            val double = delim.length == 2
            val kind = if (c == '~') (if (double) 'd' else null) else if (double) 's' else 'e'
            val after = s.at(i + delim.length)
            val opens = kind != null && after != null && !isWs(after) && !(c == '_' && isAlnum(s.at(i - 1)))
            val close = if (opens) findCloser(s, delim, i + delim.length + 1) else -1
            if (kind != null && close > 0) {
                flush()
                val inner = parseInline(s.substring(i + delim.length, close), depth + 1, inLink)
                out.add(when (kind) { 'd' -> Inline.Del(inner); 's' -> Inline.Strong(inner); else -> Inline.Em(inner) })
                i = close + delim.length
            } else {
                buf.append(c)
                i++
            }
        } else if (c == '@' && !isWordChar(s.at(i - 1) ?: ' ')) {
            var e = i + 1
            while (e < s.length && e - i - 1 < 32 && isWordChar(s[e])) e++
            val got = s.substring(i + 1, e)
            val name = got.trimEnd('.')
            val next = s.at(e)
            if (got.length >= 2 && name.length >= 2 && !(next != null && isWordChar(next))) {
                flush()
                out.add(Inline.Mention(name))
                i += 1 + name.length
            } else {
                buf.append(c)
                i++
            }
        } else {
            buf.append(c)
            i++
        }
    }
    flush()
    return out
}

// ----------------------------------------------------------------- block

private fun splitRow(line: String): List<String>? {
    var t = trimWs(line)
    if ('|' !in t) return null
    if (t.startsWith("|")) t = t.substring(1)
    if (t.endsWith("|") && !t.endsWith("\\|")) t = t.substring(0, t.length - 1)
    val cells = ArrayList<String>()
    val cur = StringBuilder()
    for (i in t.indices) {
        val ch = t[i]
        if (ch == '|' && t.at(i - 1) != '\\') {
            cells.add(cur.toString())
            cur.setLength(0)
        } else {
            cur.append(ch)
        }
    }
    cells.add(cur.toString())
    return cells.map(::trimWs)
}

private fun alignOf(cell: String): Align? {
    if (!ALIGN_RE.matches(cell)) return null
    val left = cell.startsWith(":")
    val right = cell.endsWith(":")
    return if (left && right) Align.Center else if (left) Align.Left else if (right) Align.Right else Align.None
}

/** The delimiter row under a header at [i], as column alignments. */
private fun tableAt(lines: List<String>, i: Int): List<Align>? {
    val head = splitRow(lines.getOrElse(i) { "" })
    val rule = splitRow(lines.getOrElse(i + 1) { "" })
    if (head == null || rule == null || head.size != rule.size || head.size > MAX_COLUMNS) return null
    val align = rule.map(::alignOf)
    return if (align.all { it != null }) align.map { it!! } else null
}

private fun startsBlock(lines: List<String>, i: Int): Boolean {
    val line = lines[i]
    return FENCE_RE.matches(line) || HEADING_RE.matches(line) || QUOTE_RE.containsMatchIn(line) || LIST_RE.matches(line) || isBlank(line) ||
        trimWs(line) == "$$" || tableAt(lines, i) != null
}

private fun parseList(lines: List<String>): List<Block> {
    val rows = lines.map { LIST_RE.matchEntire(it)!!.groupValues }
    val levels = ArrayList<Int>()
    rows.forEachIndexed { n, r ->
        val raw = r[1].length / 2
        levels.add(minOf(raw, (levels.getOrNull(n - 1) ?: -1) + 1, MAX_LIST_LEVEL))
    }
    var at = 0
    fun build(level: Int): Block {
        val ordered = rows[at][2][0].isDigit()
        val items = ArrayList<List<Block>>()
        while (at < rows.size && levels[at] >= level) {
            val item = arrayListOf<Block>(Block.P(parseInline(trimWs(rows[at][3]), 0)))
            at++
            if (at < rows.size && levels[at] > level) item.add(build(level + 1))
            items.add(item)
        }
        return if (ordered) Block.Ol(items) else Block.Ul(items)
    }
    val out = ArrayList<Block>()
    while (at < rows.size) out.add(build(0))
    return out
}

private fun parseBlocks(lines: List<String>, depth: Int): List<Block> {
    if (depth > MAX_DEPTH) return listOf(Block.P(plainInline(lines.joinToString("\n"))))
    val out = ArrayList<Block>()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        if (isBlank(line)) {
            i++
            continue
        }
        val fence = FENCE_RE.matchEntire(line)
        if (fence != null) {
            var j = i + 1
            while (j < lines.size && !FENCE_END_RE.matches(lines[j])) j++
            val info = trimWs(fence.groupValues[1])
            val first = info.takeWhile { it != ' ' && it != '\t' }
            val lang = if (first.length <= MAX_LANG && LANG_RE.matches(first)) first.lowercase() else ""
            val v = lines.subList(i + 1, minOf(j, lines.size)).joinToString("\n")
            out.add(if (lang == "mermaid") Block.Diagram(lang, v) else Block.Code(lang, v))
            i = j + 1
            continue
        }
        val one = ONE_MATH_RE.matchEntire(line)
        if (one != null && "$$" !in one.groupValues[1] && !isBlank(one.groupValues[1])) {
            out.add(Block.MathBlock(trimWs(one.groupValues[1])))
            i++
            continue
        }
        if (trimWs(line) == "$$") {
            var j = i + 1
            while (j < lines.size && trimWs(lines[j]) != "$$") j++
            if (j < lines.size) {
                out.add(Block.MathBlock(lines.subList(i + 1, j).joinToString("\n")))
                i = j + 1
                continue
            }
        }
        val heading = HEADING_RE.matchEntire(line)
        if (heading != null && !isBlank(heading.groupValues[2])) {
            out.add(Block.H(heading.groupValues[1].length, parseInline(trimWs(heading.groupValues[2]), 0)))
            i++
            continue
        }
        if (QUOTE_REST_RE.containsMatchIn(line)) {
            val rest = ArrayList<String>()
            rest.add(QUOTE_REST_RE.replaceFirst(line, ""))
            rest.addAll(lines.subList(i + 1, lines.size))
            out.add(Block.Quote(parseBlocks(rest, depth + 1)))
            break
        }
        if (QUOTE_RE.containsMatchIn(line)) {
            val body = ArrayList<String>()
            while (i < lines.size && QUOTE_RE.containsMatchIn(lines[i])) {
                body.add(QUOTE_STRIP_RE.replaceFirst(lines[i], ""))
                i++
            }
            out.add(Block.Quote(parseBlocks(body, depth + 1)))
            continue
        }
        if (LIST_RE.matches(line)) {
            var j = i
            while (j < lines.size && LIST_RE.matches(lines[j])) j++
            out.addAll(parseList(lines.subList(i, j)))
            i = j
            continue
        }
        val align = tableAt(lines, i)
        if (align != null) {
            val head = (splitRow(line) ?: emptyList()).map { parseInline(it, 0) }
            val rows = ArrayList<List<List<Inline>>>()
            var j = i + 2
            while (j < lines.size && rows.size < MAX_ROWS && !isBlank(lines[j])) {
                val cells = splitRow(lines[j]) ?: break
                rows.add(align.indices.map { n -> parseInline(cells.getOrElse(n) { "" }, 0) })
                j++
            }
            out.add(Block.Table(align, head, rows))
            i = j
            continue
        }
        var j = i + 1
        while (j < lines.size && !startsBlock(lines, j)) j++
        out.add(Block.P(parseInline(lines.subList(i, j).joinToString("\n") { trimWs(it) }, 0)))
        i = j
    }
    return out
}

/** The node tree of a message text. */
fun parseMarkdown(input: String): List<Block> {
    if (input.length > MAX_INPUT) return listOf(Block.P(if (input.isEmpty()) emptyList() else listOf(Inline.Text(input))))
    return parseBlocks(input.replace("\r\n", "\n").replace('\r', '\n').split("\n"), 0)
}

/** Whether the tree holds anything beyond plain text, so a send is worth marking as Markdown. */
fun usesMarkdown(blocks: List<Block>): Boolean =
    blocks.any { b -> b !is Block.P || b.c.any { it !is Inline.Text && it !is Inline.Br && it !is Inline.Mention } }
