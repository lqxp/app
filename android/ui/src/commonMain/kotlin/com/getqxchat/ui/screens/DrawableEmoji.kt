package com.getqxchat.ui.screens

import androidx.compose.runtime.staticCompositionLocalOf

/** Whether the system font can draw [emoji]: a phone older than the emoji would show an empty box. */
internal expect fun canDraw(emoji: String): Boolean

/** [canDraw], where a test says otherwise. */
val LocalDrawsEmoji = staticCompositionLocalOf<(String) -> Boolean> { ::canDraw }

/** Stands for an emoji the font lacks. */
internal const val UnknownEmoji = "❔"

/** [text] with every emoji code point [draws] refuses replaced by [UnknownEmoji]. Joined ones fall apart into their parts by themselves. */
internal fun drawable(text: String, draws: (String) -> Boolean): String {
    // Emoji newer than any phone's font are all past U+1F000, so two UTF-16 units.
    if (text.none { it.isHighSurrogate() }) return text
    val out = StringBuilder()
    var i = 0
    while (i < text.length) {
        val pair = text[i].isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()
        val one = text.substring(i, i + if (pair) 2 else 1)
        val code = if (pair) ((one[0].code - 0xD800) shl 10) + (one[1].code - 0xDC00) + 0x10000 else one[0].code
        out.append(if (code in 0x1F000..0x1FAFF && !draws(one)) UnknownEmoji else one)
        i += one.length
    }
    return out.toString()
}
