@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import com.getqxchat.ui.theme.Sheet
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.QxReducedMotionScheme
import com.getqxchat.ui.theme.SpaceTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object NavTags {
    const val Divider = "new-divider"
    const val Pill = "jump-pill"
}

/**
 * Where the "new messages" divider goes: before the first message the reader had not read when
 * the conversation opened. [unread] counts other people's messages only.
 * TODO(core): use the first unread message itself when the core exposes the read marker.
 */
fun firstUnreadId(messages: List<Message>, unread: Int): MessageId? {
    var first: MessageId? = null
    var left = unread
    for (i in messages.indices.reversed()) {
        if (left <= 0) break
        if (!messages[i].fromMe) {
            first = messages[i].id
            left--
        }
    }
    return first
}

/** What the list needs to open at the divider, follow new messages, jump and light the original of a reply. */
@Stable
class MessageNav internal constructor(
    private val list: LazyListState,
    private val scope: kotlinx.coroutines.CoroutineScope,
    private val reduced: Boolean,
) {
    /** The feed on screen, set at every composition: the nav outlives the first (empty) one. */
    internal var feed by mutableStateOf<List<FeedItem>>(emptyList())
    var dividerId by mutableStateOf<MessageId?>(null)
        internal set
    var highlighted by mutableStateOf<MessageId?>(null)
        internal set

    /** Messages of others below the last surface in view; null while the list is at its end. */
    val below: Int? by derivedStateOf {
        if (!list.canScrollForward) return@derivedStateOf null
        val last = list.layoutInfo.visibleItemsInfo.lastOrNull() ?: return@derivedStateOf null
        // of the surface cut by the edge, the messages are counted as if all were as high.
        val seen = ((list.layoutInfo.viewportEndOffset - last.offset).toFloat() / last.size.coerceAtLeast(1)).coerceIn(0f, 1f)
        val cut = (feed.getOrNull(last.index - LEAD) as? FeedItem.Run)?.messages?.let { m -> m.drop(kotlin.math.ceil(m.size * seen).toInt()).count { !it.fromMe } } ?: 0
        cut + feed.drop(last.index + 1 - LEAD).sumOf { item -> (item as? FeedItem.Run)?.messages?.count { !it.fromMe } ?: 0 }
    }

    fun toLatest() {
        scope.launch { goTo(list.layoutInfo.totalItemsCount - 1) }
    }

    /** To the end of the feed, and all the way: what arrives meanwhile does not stop it. */
    internal fun toEnd() {
        scope.launch { goTo(feed.size + LEAD) }
    }

    internal suspend fun goTo(item: Int, offset: Int = 0) {
        if (item < 0) return
        if (reduced) list.scrollToItem(item, offset) else list.animateScrollToItem(item, offset)
    }

    /** Shows the message, lit for a moment (lit without fading under reduced motion). */
    fun jumpTo(id: MessageId) {
        val at = feed.indexOfFirst { item -> item is FeedItem.Run && item.messages.any { it.id == id } }
        if (at < 0) return
        scope.launch {
            goTo(at + LEAD)
            // Its surface is there: the message scrolls itself into view.
            highlighted = id
            delay(1_200)
            if (highlighted == id) highlighted = null
        }
    }

}

/** One item comes before the feed (who can read), one after it (the room at its end). */
internal const val LEAD = 1

/** Opens at the divider (else at the latest message) and follows new messages while the reader is at the end. */
@Composable
internal fun rememberMessageNav(state: Conversation, list: LazyListState): MessageNav {
    val scope = rememberCoroutineScope()
    val reduced = MaterialTheme.motionScheme === QxReducedMotionScheme
    return remember(state.contact.id) { MessageNav(list, scope, reduced).apply { dividerId = firstUnreadId(state.messages, state.unreadAtOpen) } }
}

@Composable
internal fun FollowMessages(nav: MessageNav, state: Conversation, list: LazyListState) {
    var opened by remember(nav) { mutableStateOf(false) }
    var shown by remember(nav) { mutableIntStateOf(0) }
    val messages = state.messages
    // The newest thing we sent; never lowered, so a deletion moves nothing.
    var sent by remember(nav) { mutableLongStateOf(0L) }
    val above = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.roundToPx() }
    // The last id too: a history at its cap keeps its size.
    LaunchedEffect(nav, messages.size, messages.lastOrNull()?.id) {
        if (messages.isEmpty()) return@LaunchedEffect
        val wasAtEnd = !list.canScrollForward
        val grew = messages.size > shown
        shown = messages.size
        // Ours may come together with a friend's answer, and then is not the last.
        val newest = messages.maxOf { if (it.fromMe) it.sentAtMs else 0L }
        val ours = newest > sent
        if (ours) sent = newest
        if (!opened) {
            opened = true
            val at = nav.feed.indexOf(FeedItem.New)
            // Not suspending: a suspended scroll resumed off the composition thread under ImageComposeScene (desktop screenshots).
            // At the divider, the end of what was read stays in sight above it.
            if (at >= 0) { list.requestScrollToItem(at + LEAD); withFrameNanos {}; list.dispatchRawDelta(-above.toFloat()) } else list.requestScrollToItem(nav.feed.size + LEAD)
        } else if (ours) {
            nav.toEnd()
        } else if (grew && wasAtEnd) {
            nav.goTo(nav.feed.size + LEAD)
        }
    }
    // A warning, the keyboard or a longer draft takes room from the list: at its end, it stays there.
    LaunchedEffect(list) {
        var height = 0
        var atEnd = false
        snapshotFlow { list.layoutInfo.viewportSize.height to list.canScrollForward }.collect { (now, more) ->
            val follow = atEnd && now < height
            if (follow) {
                // The change may be told in the middle of a layout, where nothing may scroll.
                withFrameNanos {}
                list.dispatchRawDelta((height - now).toFloat())
            }
            atEnd = follow || !more
            height = now
        }
    }
}

/** A line of the feed that nobody wrote. */
@Composable
internal fun FeedLine(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, modifier: Modifier = Modifier) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier.fillMaxWidth().padding(top = 14.dp).padding(horizontal = 33.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(17.dp), tint = quiet)
        Text(text, Modifier.weight(1f, fill = false), style = familyType(13, 550), color = quiet)
    }
}

/** A band of the page's colour across the feed, before the first message not read. */
@Composable
internal fun NewDivider(count: Int, s: Strings, page: Sheet) {
    Text(
        s.unread.newMessages(count), style = familyType(13, 700), color = page.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier.padding(top = 14.dp).fillMaxWidth().background(page.colour).testTag(NavTags.Divider).padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

/** Back to the latest message, with the count of the ones below. */
@Composable
fun JumpPill(count: Int, s: Strings, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.clip(RoundedCornerShape(27.dp)).background(scheme.surface).padding(3.dp).clip(RoundedCornerShape(24.dp)).background(scheme.surfaceContainerHighest)
            .clickable(role = Role.Button, onClick = onClick).testTag(NavTags.Pill).heightIn(min = 48.dp).widthIn(min = 48.dp).padding(horizontal = if (count > 0) 16.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(QxIcons.ArrowDown, if (count > 0) null else s.unread.latest, Modifier.size(22.dp), tint = scheme.onSurface)
        if (count > 0) Text(s.unread.newMessages(count), style = familyType(14, 631), color = scheme.onSurface)
    }
}
