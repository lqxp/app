package com.getqxchat.ui.screens.markdown

/** An inline node of a message text. Mirrors the web parser's node kinds one to one. */
sealed interface Inline {
    data class Text(val v: String) : Inline
    data object Br : Inline
    data class Strong(val c: List<Inline>) : Inline
    data class Em(val c: List<Inline>) : Inline
    data class Del(val c: List<Inline>) : Inline
    data class Spoiler(val c: List<Inline>) : Inline
    data class Code(val v: String) : Inline
    data class MathInline(val v: String) : Inline
    data class Mention(val v: String) : Inline
    data class Link(val href: String, val c: List<Inline>) : Inline
}

enum class Align { None, Left, Center, Right }

/** A block node of a message text. */
sealed interface Block {
    data class P(val c: List<Inline>) : Block
    data class H(val level: Int, val c: List<Inline>) : Block
    data class Quote(val c: List<Block>) : Block
    data class Ul(val items: List<List<Block>>) : Block
    data class Ol(val items: List<List<Block>>) : Block
    data class Code(val lang: String, val v: String) : Block
    data class MathBlock(val v: String) : Block
    data class Diagram(val lang: String, val v: String) : Block
    data class Table(val align: List<Align>, val head: List<List<Inline>>, val rows: List<List<List<Inline>>>) : Block
}
