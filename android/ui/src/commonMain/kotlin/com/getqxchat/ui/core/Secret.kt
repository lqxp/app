package com.getqxchat.ui.core

/**
 * A password, passphrase or recovery phrase as UTF-8 bytes that [close]
 * overwrites. A `String` cannot be cleared and stays on the heap until the
 * collector reuses its memory, so secrets never become one in the model:
 * text fields are copied character by character into a [Secret], and the
 * bindings get the bytes, which Rust zeroes on its side.
 */
class Secret private constructor(private val bytes: ByteArray) {
    var closed: Boolean = false
        private set

    fun isEmpty(): Boolean = bytes.isEmpty()

    /** Runs [block] on the bytes themselves (no copy); they must not escape it. */
    inline fun <T> withBytes(block: (ByteArray) -> T): T = block(unsafeBytes())

    @PublishedApi
    internal fun unsafeBytes(): ByteArray {
        check(!closed) { "secret already closed" }
        return bytes
    }

    /** Words separated by single spaces, decoded for display; empty once closed. */
    fun words(): List<String> = if (closed || bytes.isEmpty()) emptyList() else bytes.decodeToString().split(' ')

    fun contentEquals(other: Secret): Boolean = bytes.contentEquals(other.bytes)

    fun close() {
        bytes.fill(0)
        closed = true
    }

    companion object {
        /** UTF-8 of [text] as typed. */
        fun of(text: CharSequence): Secret = Secret(utf8(text, lowerWords = false))

        /**
         * UTF-8 of recovery words: ASCII letters lowered, runs of
         * whitespace turned into one space, none at the ends.
         */
        fun words(text: CharSequence): Secret = Secret(utf8(text, lowerWords = true))

        /** Bytes the core returned; the caller drops its reference. */
        fun adopt(bytes: ByteArray): Secret = Secret(bytes)

        /** [parts] joined by single spaces; each part is closed. */
        fun join(parts: List<Secret>): Secret {
            val size = parts.sumOf { it.bytes.size } + (parts.size - 1).coerceAtLeast(0)
            val out = ByteArray(size)
            var at = 0
            parts.forEachIndexed { i, part ->
                if (i > 0) out[at++] = ' '.code.toByte()
                part.bytes.copyInto(out, at)
                at += part.bytes.size
                part.close()
            }
            return Secret(out)
        }
    }
}

// Encodes without building a String. The buffer is sized for the worst
// case (3 bytes per UTF-16 unit) and the spare copy is zeroed.
private fun utf8(text: CharSequence, lowerWords: Boolean): ByteArray {
    val buf = ByteArray(text.length * 3)
    var n = 0
    var space = false
    var i = 0
    while (i < text.length) {
        var c = text[i]
        if (lowerWords && c.isWhitespace()) {
            space = n > 0
            i++
            continue
        }
        if (space) {
            buf[n++] = ' '.code.toByte()
            space = false
        }
        if (lowerWords && c in 'A'..'Z') c = c + ('a' - 'A')
        val code = c.code
        when {
            code < 0x80 -> buf[n++] = code.toByte()
            code < 0x800 -> {
                buf[n++] = (0xC0 or (code shr 6)).toByte()
                buf[n++] = (0x80 or (code and 0x3F)).toByte()
            }
            c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate() -> {
                val cp = 0x10000 + ((code - 0xD800) shl 10) + (text[i + 1].code - 0xDC00)
                buf[n++] = (0xF0 or (cp shr 18)).toByte()
                buf[n++] = (0x80 or ((cp shr 12) and 0x3F)).toByte()
                buf[n++] = (0x80 or ((cp shr 6) and 0x3F)).toByte()
                buf[n++] = (0x80 or (cp and 0x3F)).toByte()
                i++
            }
            else -> {
                // A lone surrogate becomes U+FFFD, as the web's TextEncoder does.
                val cp = if (c.isSurrogate()) 0xFFFD else code
                buf[n++] = (0xE0 or (cp shr 12)).toByte()
                buf[n++] = (0x80 or ((cp shr 6) and 0x3F)).toByte()
                buf[n++] = (0x80 or (cp and 0x3F)).toByte()
            }
        }
        i++
    }
    val out = buf.copyOf(n)
    buf.fill(0)
    return out
}
