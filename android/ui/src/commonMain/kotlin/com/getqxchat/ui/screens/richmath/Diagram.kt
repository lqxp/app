package com.getqxchat.ui.screens.richmath

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/*
 * Mermaid-style diagrams, the same bounded subset as the web client
 * (client src/features/richmath/diagram.ts): `graph` / `flowchart` with a
 * direction, nodes `id`, `id[rect]`, `id(round)`, `id((circle))`,
 * `id{diamond}`, labels optionally quoted, edges `-->`, `---`, `-.->`,
 * `-.-`, `==>`, `===` with an optional `|label|`, chained on one line.
 * Everything else (click, href, call, style, classDef, `:::`, subgraph,
 * `%%{init}%%`, other diagram kinds) is refused and the source shown.
 * Labels are plain text. Both parsers pass diagram-vectors.json.
 */

enum class Shape { Rect, Round, Circle, Diamond }
enum class EdgeLine { Solid, Dotted, Thick }
enum class Direction { TD, LR, BT, RL }

data class DiagramNode(val id: String, val label: String, val shape: Shape)
data class DiagramEdge(val from: String, val to: String, val label: String, val line: EdgeLine, val arrow: Boolean)
data class Diagram(val dir: Direction, val nodes: List<DiagramNode>, val edges: List<DiagramEdge>)

sealed interface ParsedDiagram {
    data class Ok(val diagram: Diagram) : ParsedDiagram
    data class Refused(val why: RichRefusal) : ParsedDiagram
}

object DiagramLimits {
    const val MAX_CHARS = 4000
    const val MAX_NODES = 50
    const val MAX_EDGES = 100
    const val MAX_LABEL = 80
    const val MAX_ID = 40
}

private class Refused(val why: RichRefusal) : Exception()

private val KEYWORDS = setOf("click", "href", "call", "callback", "style", "classDef", "class", "linkStyle", "subgraph", "end", "direction")
private val OPS = listOf(
    Triple("-.->", EdgeLine.Dotted, true),
    Triple("-.-", EdgeLine.Dotted, false),
    Triple("-->", EdgeLine.Solid, true),
    Triple("---", EdgeLine.Solid, false),
    Triple("==>", EdgeLine.Thick, true),
    Triple("===", EdgeLine.Thick, false),
)
private val OPENERS = listOf(Triple("((", "))", Shape.Circle), Triple("(", ")", Shape.Round), Triple("[", "]", Shape.Rect), Triple("{", "}", Shape.Diamond))
private val HEADER = Regex("""^(?:graph|flowchart)(?:\s+(TD|TB|LR|RL|BT))?\s*;?$""")
private fun Char.isIdChar() = this in 'A'..'Z' || this in 'a'..'z' || this in '0'..'9' || this == '_'
private fun forbiddenInLabel(s: String) = s.any { it in "[](){}|\"\n" }

fun parseDiagram(raw: String): ParsedDiagram = try {
    ParsedDiagram.Ok(parse(raw))
} catch (e: Refused) {
    ParsedDiagram.Refused(e.why)
}

private fun parse(raw: String): Diagram {
    if (raw.length > DiagramLimits.MAX_CHARS) throw Refused(RichRefusal.TooBig)
    val lines = raw.replace("\r", "").split("\n")
    var i = 0
    while (i < lines.size) {
        val t = lines[i].trim()
        if (t.startsWith("%%{")) throw Refused(RichRefusal.Unsupported)
        if (t.isNotEmpty() && !t.startsWith("%%")) break
        i++
    }
    val header = lines.getOrNull(i)?.trim().orEmpty()
    if (header.isEmpty()) throw Refused(RichRefusal.Empty)
    val m = HEADER.matchEntire(header) ?: throw Refused(RichRefusal.Unsupported)
    val dir = when (m.groupValues[1]) {
        "LR" -> Direction.LR
        "RL" -> Direction.RL
        "BT" -> Direction.BT
        else -> Direction.TD
    }
    val body = lines.drop(i + 1).joinToString("\n")
    val nodes = LinkedHashMap<String, Pair<String, Shape>>()
    val edges = mutableListOf<DiagramEdge>()
    var pos = 0
    fun at(s: String) = body.startsWith(s, pos)
    fun skipSpaces() {
        while (pos < body.length && (body[pos] == ' ' || body[pos] == '\t')) pos++
    }
    fun endOfStatement() = pos >= body.length || body[pos] == '\n' || body[pos] == ';'
    fun checkLabel(label: String): String {
        if (forbiddenInLabel(label)) throw Refused(RichRefusal.Unsupported)
        val t = label.trim()
        if (t.length > DiagramLimits.MAX_LABEL) throw Refused(RichRefusal.TooBig)
        return t
    }
    fun readId(): String {
        val start = pos
        while (pos < body.length && body[pos].isIdChar()) pos++
        val id = body.substring(start, pos)
        if (id.isEmpty()) throw Refused(RichRefusal.Unsupported)
        if (id.length > DiagramLimits.MAX_ID) throw Refused(RichRefusal.TooBig)
        return id
    }
    fun readLabel(closer: String): String {
        val label: String
        if (pos < body.length && body[pos] == '"') {
            val end = body.indexOf('"', pos + 1)
            if (end < 0) throw Refused(RichRefusal.Unsupported)
            val quoted = body.substring(pos + 1, end)
            if ('\n' in quoted) throw Refused(RichRefusal.Unsupported)
            pos = end + 1
            if (!at(closer)) throw Refused(RichRefusal.Unsupported)
            label = quoted.trim()
            if (label.length > DiagramLimits.MAX_LABEL) throw Refused(RichRefusal.TooBig)
        } else {
            val end = body.indexOf(closer, pos)
            if (end < 0) throw Refused(RichRefusal.Unsupported)
            label = checkLabel(body.substring(pos, end))
            pos = end
        }
        pos += closer.length
        return label
    }
    fun readNode(): String {
        val id = readId()
        val opener = OPENERS.firstOrNull { at(it.first) }
        if (opener != null) {
            pos += opener.first.length
            nodes[id] = readLabel(opener.second) to opener.third
        } else if (id !in nodes) {
            nodes[id] = id to Shape.Rect
        }
        if (nodes.size > DiagramLimits.MAX_NODES) throw Refused(RichRefusal.TooBig)
        return id
    }
    while (pos < body.length) {
        skipSpaces()
        if (endOfStatement()) {
            pos++
            continue
        }
        if (at("%%")) {
            if (at("%%{")) throw Refused(RichRefusal.Unsupported)
            val nl = body.indexOf('\n', pos)
            pos = if (nl < 0) body.length else nl
            continue
        }
        var w = pos
        while (w < body.length && w - pos <= DiagramLimits.MAX_ID && body[w].isIdChar()) w++
        if (body.substring(pos, w) in KEYWORDS) throw Refused(RichRefusal.Unsupported)
        var from = readNode()
        while (true) {
            skipSpaces()
            if (endOfStatement()) break
            val op = OPS.firstOrNull { at(it.first) } ?: throw Refused(RichRefusal.Unsupported)
            pos += op.first.length
            var label = ""
            if (pos < body.length && body[pos] == '|') {
                val end = body.indexOf('|', pos + 1)
                if (end < 0) throw Refused(RichRefusal.Unsupported)
                label = checkLabel(body.substring(pos + 1, end))
                pos = end + 1
            }
            skipSpaces()
            val to = readNode()
            edges += DiagramEdge(from, to, label, op.second, op.third)
            if (edges.size > DiagramLimits.MAX_EDGES) throw Refused(RichRefusal.TooBig)
            from = to
        }
    }
    if (nodes.isEmpty()) throw Refused(RichRefusal.Empty)
    return Diagram(dir, nodes.map { (id, v) -> DiagramNode(id, v.first, v.second) }, edges)
}

data class PlacedNode(val node: DiagramNode, val x: Float, val y: Float, val w: Float, val h: Float)
data class PlacedEdge(val edge: DiagramEdge, val x1: Float, val y1: Float, val x2: Float, val y2: Float)
data class DiagramLayout(val nodes: List<PlacedNode>, val edges: List<PlacedEdge>, val width: Float, val height: Float)

private const val PAD_X = 14f
private const val NODE_H = 34f
private const val MAIN_GAP = 44f
private const val CROSS_GAP = 20f
private const val MARGIN = 6f

/**
 * Layered layout, as on the web: ranks by longest path (edges closing a
 * cycle reversed for ranking), one barycentre pass per rank, straight edges
 * clipped to the outlines. Units are those of [measure] (the label width).
 */
fun layoutDiagram(d: Diagram, measure: (String) -> Float): DiagramLayout {
    val n = d.nodes.size
    val index = d.nodes.withIndex().associate { (i, node) -> node.id to i }
    val out = List(n) { mutableListOf<Int>() }
    for (e in d.edges) {
        val a = index.getValue(e.from)
        val b = index.getValue(e.to)
        if (a != b) out[a] += b
    }
    val state = IntArray(n)
    val dag = List(n) { mutableListOf<Int>() }
    for (s in 0 until n) {
        if (state[s] != 0) continue
        val stack = ArrayDeque<IntArray>().apply { addLast(intArrayOf(s, 0)) }
        state[s] = 1
        while (stack.isNotEmpty()) {
            val top = stack.last()
            val v = top[0]
            val next = out[v].getOrNull(top[1])
            if (next == null) {
                state[v] = 2
                stack.removeLast()
                continue
            }
            top[1]++
            if (state[next] == 1) {
                dag[next] += v
            } else {
                dag[v] += next
                if (state[next] == 0) {
                    state[next] = 1
                    stack.addLast(intArrayOf(next, 0))
                }
            }
        }
    }
    val indeg = IntArray(n)
    for (t in dag) for (v in t) indeg[v]++
    val rank = IntArray(n)
    val queue = (0 until n).filter { indeg[it] == 0 }.toMutableList()
    var q = 0
    while (q < queue.size) {
        val v = queue[q++]
        for (t in dag[v]) {
            rank[t] = max(rank[t], rank[v] + 1)
            if (--indeg[t] == 0) queue += t
        }
    }
    val ranks = mutableListOf<MutableList<Int>>()
    for (v in 0 until n) {
        while (ranks.size <= rank[v]) ranks += mutableListOf<Int>()
        ranks[rank[v]] += v
    }
    val order = IntArray(n)
    val preds = List(n) { mutableListOf<Int>() }
    for (v in 0 until n) for (t in dag[v]) preds[t] += v
    ranks.forEachIndexed { r, row ->
        if (r > 0) {
            val bary = row.associateWith { v -> preds[v].let { p -> if (p.isEmpty()) 0.0 else p.sumOf { order[it] }.toDouble() / p.size } }
            row.sortBy { bary.getValue(it) }
        }
        row.forEachIndexed { i, v -> order[v] = i }
    }
    val size = d.nodes.map { node ->
        val w = max(40f, measure(node.label) + 2 * PAD_X)
        when (node.shape) {
            Shape.Diamond -> w * 1.5f to NODE_H * 1.6f
            Shape.Circle -> max(w, NODE_H).let { it to it }
            else -> w to NODE_H
        }
    }
    val horizontal = d.dir == Direction.LR || d.dir == Direction.RL
    fun mainSize(v: Int) = if (horizontal) size[v].first else size[v].second
    fun crossSize(v: Int) = if (horizontal) size[v].second else size[v].first
    val rankMain = ranks.map { row -> row.maxOf { mainSize(it) } }
    val rowCross = ranks.map { row -> row.sumOf { crossSize(it).toDouble() }.toFloat() + CROSS_GAP * (row.size - 1) }
    val totalCross = rowCross.max()
    val totalMain = rankMain.sum() + MAIN_GAP * (ranks.size - 1)
    val main = FloatArray(n)
    val cross = FloatArray(n)
    var m = 0f
    ranks.forEachIndexed { r, row ->
        var c = (totalCross - rowCross[r]) / 2
        for (v in row) {
            main[v] = m + rankMain[r] / 2
            cross[v] = c + crossSize(v) / 2
            c += crossSize(v) + CROSS_GAP
        }
        m += rankMain[r] + MAIN_GAP
    }
    val reversed = d.dir == Direction.BT || d.dir == Direction.RL
    val nodes = d.nodes.mapIndexed { v, node ->
        val mm = if (reversed) totalMain - main[v] else main[v]
        val cc = cross[v]
        PlacedNode(node, MARGIN + if (horizontal) mm else cc, MARGIN + if (horizontal) cc else mm, size[v].first, size[v].second)
    }
    val edges = d.edges.map { e ->
        val a = nodes[index.getValue(e.from)]
        val b = nodes[index.getValue(e.to)]
        if (a === b) {
            PlacedEdge(e, a.x + a.w / 2, a.y, a.x, a.y - a.h / 2)
        } else {
            val (x1, y1) = clip(a, b.x, b.y)
            val (x2, y2) = clip(b, a.x, a.y)
            PlacedEdge(e, x1, y1, x2, y2)
        }
    }
    return DiagramLayout(
        nodes,
        edges,
        2 * MARGIN + if (horizontal) totalMain else totalCross,
        2 * MARGIN + if (horizontal) totalCross else totalMain,
    )
}

private fun clip(n: PlacedNode, tx: Float, ty: Float): Pair<Float, Float> {
    val dx = tx - n.x
    val dy = ty - n.y
    if (dx == 0f && dy == 0f) return n.x to n.y
    val hw = n.w / 2
    val hh = n.h / 2
    val t = when (n.node.shape) {
        Shape.Diamond -> 1 / (abs(dx) / hw + abs(dy) / hh)
        Shape.Circle -> hw / hypot(dx, dy)
        else -> minOf(if (dx == 0f) Float.MAX_VALUE else hw / abs(dx), if (dy == 0f) Float.MAX_VALUE else hh / abs(dy))
    }
    return n.x + dx * t to n.y + dy * t
}
