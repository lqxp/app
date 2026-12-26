package com.getqxchat.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.chatSheet
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.surfaceSheet

// What the conversation page is made of: the colour it lies on, and the feed cut into surfaces.

/** The colour of a chat's page and of its open row: red while its key is not confirmed, neutral once blocked. */
@Composable
internal fun pageSheet(contact: Contact, picture: Picture?, chosen: Int?): Sheet {
    val dark = MaterialTheme.isDark
    val scheme = MaterialTheme.colorScheme
    return remember(contact, picture, chosen, dark, scheme) {
        when {
            contact.blocked -> surfaceSheet(scheme.surfaceContainerHighest, scheme.onSurface, dark)
            contact.group == null && (contact.keyChanged || contact.checkFailed) -> alarmSheet(dark)
            else -> chatSheet(contact.displayName, picture, chosen, dark)
        }
    }
}

/** Red, for a key that changed and a message that is lost. */
internal fun alarmSheet(dark: Boolean): Sheet =
    if (dark) surfaceSheet(Color(0xff8c1d18), Color.White, true) else surfaceSheet(Color(0xffffb4ab), Color.Black, false)

/** The surface the content lies on, for what is set into it; null: the theme's own. */
internal val LocalSheet = compositionLocalOf<Sheet?> { null }

@Composable
internal fun sheetHere(): Sheet {
    LocalSheet.current?.let { return it }
    val scheme = MaterialTheme.colorScheme
    val dark = MaterialTheme.isDark
    return remember(scheme, dark) { surfaceSheet(scheme.surfaceContainerHigh, scheme.onSurface, dark) }
}

/** One surface held by the page's edge: hollow where it leaves the edge, [round] where it is free. */
internal fun Modifier.heldByEdge(colour: Color, round: Dp, atEnd: Boolean): Modifier = drawWithCache {
    val path = Path().apply {
        val r = minOf(round.toPx(), size.height / 2, size.width / 2)
        runsIntoPage(0f, 0f, size.width, size.height, r, Hollow.toPx())
    }
    val right = atEnd == (layoutDirection == LayoutDirection.Ltr)
    onDrawBehind { if (right) drawPath(path, colour) else scale(-1f, 1f, Offset(size.width / 2, size.height / 2)) { drawPath(path, colour) } }
}

/** What the list of messages shows, one lazy item each. */
internal sealed interface FeedItem {
    val key: String

    data class Day(val atMs: Long, override val key: String) : FeedItem
    data object New : FeedItem { override val key = "new" }
    data object Imported : FeedItem { override val key = "imported" }
    data class Timer(val message: Message) : FeedItem { override val key get() = message.id.raw }

    /** Messages of one author that follow each other: one surface. */
    data class Run(val messages: List<Message>) : FeedItem { override val key get() = messages.first().id.raw }
}

/** Longer than this between two messages, the second starts a surface of its own. */
private const val RUN_GAP_MS = 3 * 60_000L

// a surface is composed whole, so a burst is cut there and the list stays lazy.
internal const val RUN_MAX = 12

/** The messages cut into runs, with the days, the "new" line before [divider] and the imported line before index [importedAt]. */
internal fun feedOf(messages: List<Message>, divider: MessageId?, importedAt: Int?, day: (Long) -> Any): List<FeedItem> {
    val out = mutableListOf<FeedItem>()
    var run = mutableListOf<Message>()
    fun close() {
        if (run.isNotEmpty()) out += FeedItem.Run(run)
        run = mutableListOf()
    }
    var before: Message? = null
    messages.forEachIndexed { i, m ->
        if (i == importedAt) { close(); out += FeedItem.Imported }
        if (before?.let { day(it.sentAtMs) } != day(m.sentAtMs)) { close(); out += FeedItem.Day(m.sentAtMs, "day-${m.id.raw}") }
        if (m.id == divider) { close(); out += FeedItem.New }
        val last = run.lastOrNull()
        if (last != null && (last.fromMe != m.fromMe || last.sender != m.sender || m.sentAtMs - last.sentAtMs > RUN_GAP_MS || run.size == RUN_MAX || last.kind is MessageKind.Poll || m.kind is MessageKind.Poll)) close()
        if (m.kind == MessageKind.ExpiryChange) { close(); out += FeedItem.Timer(m) } else run += m
        before = m
    }
    close()
    if (importedAt == messages.size) out += FeedItem.Imported
    return out
}

/** Photos sent one after the other with nothing written on them lie side by side. */
internal fun piecesOf(run: List<Message>): List<List<Message>> {
    val out = mutableListOf<MutableList<Message>>()
    fun bare(m: Message) = (m.kind as? MessageKind.Attachment)?.file == com.getqxchat.ui.core.FileKind.Image && m.replyTo == null && m.reactions.isEmpty() && !m.forwarded &&
        m.lost == null && m.threadReplies == 0 && !m.pinned && !m.saved
    for (m in run) {
        val with = out.lastOrNull()
        if (with != null && bare(m) && bare(with.last())) with += m else out += mutableListOf(m)
    }
    return out
}

/** Widest a run grows on a page [page] wide, with the text at [scale]. */
internal fun runWidth(page: Dp, scale: Float, wide: Boolean): Dp {
    val rem = 16.dp * scale
    return minOf(page * 0.92f, maxOf(page * if (wide) 0.86f else 0.74f, rem * 14.8f), rem * 27.5f)
}
