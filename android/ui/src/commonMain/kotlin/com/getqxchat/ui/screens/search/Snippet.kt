package com.getqxchat.ui.screens.search

/**
 * The part of a hit shown in the results list, with the words searched for marked. A port of the
 * web client's snippet.ts: the core matches words by their start, ignoring case and accents (and
 * look-alike letters), and the same fold is used here to find where.
 */
data class Piece(val text: String, val hit: Boolean)

private fun isSpace(c: Char): Boolean = when (c) {
    ' ', '\t', '\n', '\u000B', '\u000C', '\r', ' ', ' ', ' ', ' ', ' ', ' ', '　', '﻿' -> true
    else -> c in ' '..' '
}

private fun isWord(c: Char): Boolean = c.isLetterOrDigit() || c.category == CharCategory.LETTER_NUMBER || c.category == CharCategory.OTHER_NUMBER

private fun fold(s: String): String = String(CharArray(s.length) { foldUnit(s[it]) })

/** Whitespace runs as one space, no space at either end. */
private fun flatten(s: String): String {
    val b = StringBuilder()
    for (c in s) if (!isSpace(c)) b.append(c) else if (b.isNotEmpty() && b.last() != ' ') b.append(' ')
    if (b.isNotEmpty() && b.last() == ' ') b.setLength(b.length - 1)
    return b.toString()
}

/** The words of a query the core searches: one letter alone is ignored. */
fun searchable(query: String): Boolean = query.split(' ', '\t', '\n', '\r', '\u000B', '\u000C').any { it.length >= 2 }

/** Where the words of [query] stand in [text], as the core finds them: at a word's start. */
internal fun foundRanges(text: String, query: String): List<IntRange> {
    val folded = fold(text)
    val found = ArrayList<IntRange>()
    for (word in flatten(query).split(' ').map(::fold).filter { it.length >= 2 }) {
        var at = folded.indexOf(word)
        while (at >= 0) {
            if (!(at > 0 && isWord(text[at - 1]))) found.add(at until at + word.length)
            at = folded.indexOf(word, at + 1)
        }
    }
    return found
}

/** [text] cut to about [width] units around the first hit, in pieces; words shorter than 2 are not searched, as in the core. */
fun snippet(text: String, query: String, width: Int = 140): List<Piece> {
    val flat = flatten(text)
    val folded = fold(flat)
    val words = flatten(query).split(' ').map(::fold).filter { it.length >= 2 }
    val marked = BooleanArray(flat.length)
    for (word in words) {
        var at = folded.indexOf(word)
        while (at >= 0) {
            if (!(at > 0 && isWord(flat[at - 1]))) for (k in at until minOf(at + word.length, marked.size)) marked[k] = true
            at = folded.indexOf(word, at + 1)
        }
    }
    val first = marked.indexOf(true)
    val from = if (first > 24) first - 24 else 0
    val to = minOf(flat.length, from + width)
    val pieces = ArrayList<Piece>()
    if (from > 0) pieces.add(Piece("…", false))
    val run = StringBuilder()
    var on = false
    for (i in from until to) {
        val m = marked[i]
        if (m != on && run.isNotEmpty()) {
            pieces.add(Piece(run.toString(), on))
            run.setLength(0)
        }
        on = m
        run.append(flat[i])
    }
    if (run.isNotEmpty()) pieces.add(Piece(run.toString(), on))
    if (to < flat.length) pieces.add(Piece("…", false))
    return pieces
}
