package com.getqxchat.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.getqxchat.ui.res.Res
import com.getqxchat.ui.theme.QxReducedMotionScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/*
 * Animated Noto emoji, the web's rules: emoji-only
 * messages (one to three emoji), reaction chips and the quick reactions
 * animate; emoji inside text and the picker stay static glyphs. Everything
 * is bundled (files/emoji/anim/<code points>.webp, Noto Emoji Animation,
 * CC BY 4.0): nothing is fetched. Each emoji on screen decodes its own file
 * when it first shows, plays only while visible, and at most [MaxPlaying]
 * play at once. Reduced motion (the app's setting or the system's) and
 * battery saver keep every emoji a static glyph.
 */

/** Up to this many emoji alone in a message are shown large and animated (as on the web). */
private const val MaxAlone = 3

/** The longest fully-qualified RGI emoji, in UTF-16 units (a kiss with two skin tones). */
private const val LongestEmoji = 15

/** The emoji of [text] when it holds only one to three emoji (spaces allowed), else null. */
fun emojiOnly(text: String, isEmoji: (String) -> Boolean): List<String>? {
    val found = ArrayList<String>()
    var i = 0
    while (i < text.length) {
        if (text[i].isWhitespace()) {
            i++
            continue
        }
        val end = (minOf(text.length, i + LongestEmoji) downTo i + 1).firstOrNull { isEmoji(text.substring(i, it)) } ?: return null
        if (found.size == MaxAlone) return null
        found += text.substring(i, end)
        i = end
    }
    return found.ifEmpty { null }
}

/** At most this many emoji animate at once; the others show their first frame until one stops. */
const val MaxPlaying = 8
private val playSlots = Semaphore(MaxPlaying)

/** Set on every animated emoji: whether it is playing now (screen tests read it). */
val EmojiPlaying = SemanticsPropertyKey<Boolean>("EmojiPlaying")

/** One emoji's animation, decoded by the platform (Android 9 and later, Skia on the desktop). */
internal interface EmojiAnimation {
    /** Plays until cancelled; the frame shown stays when it stops. */
    suspend fun play()
    fun DrawScope.draw()
    fun close()
}

/** Null when the platform cannot decode animated WebP (Android 8). */
internal expect fun decodeEmojiAnimation(bytes: ByteArray): EmojiAnimation?

/** Whether the system asks for less motion (Android: animations off or battery saver). */
@Composable
internal expect fun systemReducesMotion(): Boolean

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun emojiMotionAllowed(): Boolean = MaterialTheme.motionScheme != QxReducedMotionScheme && !systemReducesMotion()

/** The bundled file of [emoji]: its code points in lower-case hex joined by "_" (❤️ is 2764_fe0f). */
internal fun emojiFile(emoji: String): String {
    val points = ArrayList<String>()
    var i = 0
    while (i < emoji.length) {
        val c = emoji[i]
        val code = if (c.isHighSurrogate() && i + 1 < emoji.length) ((c.code - 0xD800) shl 10) + (emoji[i + 1].code - 0xDC00) + 0x10000 else c.code
        points += code.toString(16)
        i += if (code > 0xFFFF) 2 else 1
    }
    return "files/emoji/anim/${points.joinToString("_")}.webp"
}

internal suspend fun loadEmojiAnimation(emoji: String): EmojiAnimation? = withContext(Dispatchers.Default) {
    // Emoji without an animation (not in the set) have no file.
    runCatching { decodeEmojiAnimation(Res.readBytes(emojiFile(emoji))) }.getOrNull()
}

/** [emoji] as a static glyph centred in a [size] square. */
@Composable
fun EmojiGlyph(emoji: String, size: Dp, modifier: Modifier = Modifier) {
    val sp = with(LocalDensity.current) { size.toSp() }
    val shown = drawable(emoji, LocalDrawsEmoji.current)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Text(shown, Modifier.wrapContentSize(unbounded = true), style = MaterialTheme.typography.bodyLarge.copy(fontSize = sp, lineHeight = sp), textAlign = TextAlign.Center, maxLines = 1)
    }
}

/** [emoji] animated while on screen, or a static glyph (reduced motion, no animation, still loading). */
@Composable
fun AnimatedEmoji(emoji: String, size: Dp, modifier: Modifier = Modifier) {
    val moving = emojiMotionAllowed()
    // An emoji the font lacks stands still as the first picture of its animation.
    if (!moving && drawable(emoji, LocalDrawsEmoji.current) == emoji) return EmojiGlyph(emoji, size, modifier)
    val animation by produceState<EmojiAnimation?>(null, emoji) {
        val a = loadEmojiAnimation(emoji)
        value = a
        awaitDispose { a?.close() }
    }
    val a = animation ?: return EmojiGlyph(emoji, size, modifier)
    var visible by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    if (visible && moving) {
        LaunchedEffect(a) {
            playSlots.withPermit {
                playing = true
                try {
                    a.play()
                } finally {
                    playing = false
                }
            }
        }
    }
    Canvas(
        modifier.size(size)
            // Clipped to every ancestor: an emoji scrolled out of its list or under the window's edge is not visible.
            .onGloballyPositioned { visible = it.boundsInWindow().run { width > 0f && height > 0f } }
            .semantics {
                text = AnnotatedString(emoji)
                this[EmojiPlaying] = playing
            },
    ) { with(a) { draw() } }
}

const val EmojiAloneTag = "emoji-alone"

/** An emoji-only message: draws its emoji large and animated and returns true; false (drawing nothing) for any other [text]. */
@Composable
fun EmojiAlone(text: String): Boolean {
    // Every emoji holds a character from U+203C up, or © or ®; skip the data for plain text.
    if (text.none { it.code >= 0x203C || it == '©' || it == '®' }) return false
    val data = rememberEmojiData() ?: return false
    val alone = remember(text, data) { emojiOnly(text, data::isEmoji) } ?: return false
    val size = with(LocalDensity.current) { MaterialTheme.typography.displaySmall.fontSize.toDp() }
    Row(Modifier.testTag(EmojiAloneTag)) {
        alone.forEach { AnimatedEmoji(it, size) }
    }
    return true
}
