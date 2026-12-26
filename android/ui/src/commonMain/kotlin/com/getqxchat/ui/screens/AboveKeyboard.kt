package com.getqxchat.ui.screens

import androidx.compose.animation.core.animate
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest

/** One thing of a page that is looked for above the keyboard. */
internal class Seen(private val sight: Sight?) {
    var at: LayoutCoordinates? = null
        set(value) {
            field = value
            sight?.run { moved++ }
        }
}

/** Where the title, the field being filled and the main button of a page are, so that the keyboard hides none of them. */
internal class Sight {
    var moved by mutableIntStateOf(0)
    /** The sheet, and how far below the start of what scrolls it is once it has arrived. */
    val sheet = Seen(this)
    var above = 0
    val title = Seen(this)
    val button = Seen(this)
    var field by mutableStateOf<Seen?>(null)
    /** The title is an error. */
    var wrong by mutableStateOf(false)

    /** What to show in [room]: all if it fits; else the field with what is wrong, or with its button; else the field. Null: larger than the room. */
    fun span(room: Int, air: Int): IntRange? {
        moved
        fun Seen?.rows(): IntRange? {
            val on = sheet.at?.takeIf { it.isAttached } ?: return null
            val part = this?.at?.takeIf { it.isAttached } ?: return null
            val top = above + on.localPositionOf(part, Offset.Zero).y.toInt()
            return top..top + part.size.height
        }
        val one = field.rows() ?: return null
        val said = title.rows()?.let { minOf(it.first, one.first)..one.last } ?: one
        val sent = button.rows()?.let { one.first..maxOf(it.last + air, one.last) } ?: one
        return listOf(said.first..sent.last, if (wrong) said else sent, sent, one).firstOrNull { it.last - it.first <= room }
    }
}

internal val LocalSight = compositionLocalOf<Sight?> { null }

internal fun Modifier.seenBy(seen: Seen?): Modifier = if (seen == null) this else onGloballyPositioned { seen.at = it }

/** While the keyboard is up, keeps what [sight] says in view, under the [top] that the system covers. The finger still scrolls. */
@Composable
internal fun KeepInSight(sight: Sight, scroll: ScrollState, top: Dp = 0.dp) {
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime
    val still = reducedMotion()
    LaunchedEffect(sight, scroll, keyboard, density, top, still) {
        val hidden = with(density) { top.roundToPx() }
        var before = 0
        snapshotFlow {
            val high = scroll.viewportSize
            high to if (keyboard.getBottom(density) > 0) sight.span(high - hidden, with(density) { 8.dp.roundToPx() }) else null
        }.collectLatest { (high, span) ->
            // The keyboard is followed as it rises; from a field to the next one the page glides.
            val follows = high != before
            before = high
            if (span == null) return@collectLatest
            val by = when {
                scroll.value + hidden > span.first -> span.first - hidden - scroll.value
                scroll.value + high < span.last -> span.last - high - scroll.value
                else -> return@collectLatest
            }
            // Before the text field's own scrolling, that knows the caret only.
            scroll.scroll(MutatePriority.PreventUserInput) {
                if (follows || still) scrollBy(by.toFloat()) else {
                    var done = 0f
                    animate(0f, by.toFloat()) { value, _ -> done += scrollBy(value - done) }
                }
            }
        }
    }
}
