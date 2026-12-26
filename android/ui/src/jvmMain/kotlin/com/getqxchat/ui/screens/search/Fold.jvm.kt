package com.getqxchat.ui.screens.search

import java.text.Normalizer

private val MARKS = Regex("\\p{M}")

internal actual fun foldUnit(c: Char): Char {
    val base = Normalizer.normalize(c.toString(), Normalizer.Form.NFD).replace(MARKS, "").lowercase()
    return if (base.isEmpty()) c else base[0]
}
