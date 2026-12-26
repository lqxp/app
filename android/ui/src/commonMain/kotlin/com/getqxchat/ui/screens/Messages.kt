@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import com.getqxchat.ui.screens.search.LocalFoundWords
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AttachmentShown
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.FileKind
import com.getqxchat.ui.core.Lost
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.core.Quote
import com.getqxchat.ui.core.Reaction
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.i18n.sharedMedia
import com.getqxchat.ui.i18n.talk
import com.getqxchat.ui.screens.markdown.LastLine
import com.getqxchat.ui.screens.markdown.LocalLastLine
import com.getqxchat.ui.screens.markdown.MessageBody
import com.getqxchat.ui.screens.messageactions.ForwardedMark
import com.getqxchat.ui.screens.receipts.LostLine
import com.getqxchat.ui.screens.receipts.NotSentLine
import com.getqxchat.ui.screens.receipts.notSentAgeMs
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.decodeWallpaper
import com.getqxchat.ui.theme.tabular
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the messages of one chat share: who wrote, how it looks, and what they can ask for. */
@Immutable
internal class Talk(
    val group: Boolean,
    /** The other person of a chat of two. */
    val peer: String,
    val picture: Picture?,
    val names: (MemberId?) -> String,
    val state: com.getqxchat.ui.state.Conversation,
    val actions: ConversationActions,
    val nowMs: Long,
    val mine: Sheet,
    val other: Sheet,
    val lines: Boolean,
    val round: Dp,
    /** Opens a message's menu. */
    val open: (MessageId) -> Unit,
    val reply: (Message) -> Unit,
    val jump: (MessageId) -> Unit,
    val lit: () -> MessageId?,
    val photo: (MessageId) -> Unit,
    val closePoll: (MessageId) -> Unit,
    /** A thread shows its messages only. */
    val quiet: Boolean = false,
) {
    /** The same chat with a thread's messages only, which open no menu. */
    fun copy(thread: com.getqxchat.ui.state.Conversation, nav: MessageNav) =
        Talk(group, peer, picture, names, thread, actions, nowMs, mine, other, lines, round, open, reply, nav::jumpTo, { nav.highlighted }, photo, closePoll, quiet = true)

    fun author(m: Message, you: String): String = if (m.fromMe) you else if (group) names(m.sender) else peer
}

/** How wide the run came out, for what goes to its end: written while it is measured, read when its parts are placed. */
@Stable
private class RunWidth { var px by mutableIntStateOf(0) }

private val LocalRunWidth = compositionLocalOf<RunWidth?> { null }

/** Behind the content, across the whole run. */
@Composable
private fun Modifier.acrossRun(colour: () -> Color, round: Dp = Hollow, bleed: Dp = 0.dp): Modifier {
    val run = LocalRunWidth.current
    return drawBehind {
        val w = maxOf(size.width, run?.px?.toFloat() ?: 0f) + 2 * bleed.toPx()
        val x = if (layoutDirection == LayoutDirection.Ltr) -bleed.toPx() else size.width - w + bleed.toPx()
        val c = colour()
        if (c.alpha > 0f) drawRoundRect(c, Offset(x, 0f), Size(w, size.height), CornerRadius(round.toPx()))
    }
}

/** One author's messages as one surface, held by the edge of the page: ours at its end, the others' at its start. */
@Composable
internal fun RunView(run: FeedItem.Run, talk: Talk, page: Dp, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val messages = run.messages
    val first = messages.first()
    val mine = first.fromMe
    val sheet = if (mine) talk.mine else talk.other
    (first.kind as? MessageKind.Poll)?.let {
        talk.state.polls[first.id]?.let { poll -> return PollRow(first, poll, talk, page, modifier) }
    }
    val width = remember { RunWidth() }
    val scale = LocalDensity.current.fontScale
    val wide = messages.any { m -> (m.kind as? MessageKind.Attachment)?.let { it.file != FileKind.Voice } == true || m.markdown && m.text?.contains("```") == true }
    val pieces = remember(messages) { piecesOf(messages) }
    val edge = 16.dp
    var over by remember { mutableStateOf<MessageId?>(null) }
    val tops = remember { mutableMapOf<MessageId, Int>() }
    Box(
        modifier.fillMaxWidth().pointerInput(Unit) {
            awaitPointerEventScope { while (true) if (awaitPointerEvent().type == PointerEventType.Exit) over = null }
        },
        contentAlignment = if (mine && !talk.lines) Alignment.TopEnd else Alignment.TopStart,
    ) {
        CompositionLocalProvider(LocalContentColor provides sheet.ink, LocalSheet provides sheet, LocalRunWidth provides width) {
            Column(
                Modifier.then(if (talk.lines) Modifier.fillMaxWidth() else Modifier.widthIn(max = runWidth(page, scale, wide)).heldByEdge(sheet.colour, talk.round, mine))
                    .padding(horizontal = edge, vertical = 11.dp)
                    .layout { measurable, constraints ->
                        val p = measurable.measure(constraints)
                        width.px = p.width
                        layout(p.width, p.height) { p.placeRelative(0, 0) }
                    },
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                pieces.forEachIndexed { i, piece ->
                    val m = piece.last()
                    Piece(
                        piece, talk, named = i == 0 && (talk.lines || talk.group && !mine), timed = i == pieces.lastIndex || mine && m.status() != messages.last().status(),
                        Modifier.onPlaced { tops[m.id] = it.positionInParent().y.roundToInt() }
                            .pointerInput(m.id) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); if (e.type == PointerEventType.Enter && e.changes.any { it.type == PointerType.Mouse }) over = m.id } } },
                    )
                }
            }
        }
        val shown = over?.let { id -> messages.firstOrNull { it.id == id } }
        if (shown != null && !talk.quiet) {
            HoverBar(
                shown, talk, s,
                Modifier.offset {
                    // Inside the page, even where the message leaves no room beside it.
                    val gap = minOf(width.px + (edge * 2).roundToPx() + 8.dp.roundToPx(), (page - 124.dp).roundToPx())
                    IntOffset(if (talk.lines) 0 else if (mine) -gap else gap, tops[shown.id] ?: 0)
                }.then(if (talk.lines) Modifier.align(Alignment.TopEnd) else Modifier),
            )
        }
    }
}

/** With a mouse: react, reply and the rest, beside the message. */
@Composable
private fun HoverBar(m: Message, talk: Talk, s: Strings, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.clip(RoundedCornerShape(22.dp)).background(scheme.surfaceContainerHighest)) {
        val parts = listOfNotNull<Triple<ImageVector, String, () -> Unit>>(
            Triple(QxIcons.AddReaction, s.talk.moreReactions) { talk.open(m.id) }.takeIf { m.kind != MessageKind.Deleted },
            Triple(QxIcons.Reply, s.chat.reply) { talk.reply(m) }.takeIf { m.kind != MessageKind.Deleted },
            Triple(QxIcons.MoreHoriz, s.chat.more) { talk.open(m.id) },
        )
        for ((icon, label, run) in parts) {
            Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClick = run).then(if (icon == QxIcons.MoreHoriz) Modifier.testTag(Tags.MessageActions) else Modifier), contentAlignment = Alignment.Center) {
                Icon(icon, label, Modifier.size(20.dp), tint = scheme.onSurface)
            }
        }
    }
}

/** A long press, the second mouse button, Enter on the focused message, or the reader's own gesture open its menu. */
@Composable
internal fun Modifier.opensMenu(label: String, said: String, open: () -> Unit): Modifier {
    val haptic = LocalHapticFeedback.current
    val ink = LocalContentColor.current
    val opens by rememberUpdatedState(open)
    var focused by remember { mutableStateOf(false) }
    return this
        .onFocusChanged { focused = it.isFocused }
        .onKeyEvent { e -> focused && (e.key == Key.Enter || e.key == Key.Menu) && e.type == KeyEventType.KeyUp && run { open(); true } }
        .focusable()
        .drawWithContent { drawContent(); if (focused) focusRing(ink, 6.dp) }
        .pointerInput(Unit) {
            // Seen before the parts of the message that answer to a touch: a photo, a file or a link held down opens the menu too.
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        val c = e.changes.firstOrNull { it.id == down.id }
                        if (c == null || !c.pressed || e.changes.size > 1 || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                    }
                }
                if (ended == null) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    opens()
                    do {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        e.changes.forEach { it.consume() }
                    } while (e.changes.any { it.pressed })
                }
            }
        }
        .onRightClick(open)
        .semantics(mergeDescendants = true) {
            stateDescription = said
            onLongClick(label) { open(); true }
        }
}

/** One message of a run, or the photos that go together. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Piece(piece: List<Message>, talk: Talk, named: Boolean, timed: Boolean, modifier: Modifier) {
    val s = LocalStrings.current
    val m = piece.last()
    val sheet = sheetHere()
    val author = talk.author(m, s.chat.you)
    val lit = piece.any { talk.lit() == it.id }
    val words = talk.actions.marked?.takeIf { hit -> piece.any { it.id == hit.first } }?.second
    val sight = remember { BringIntoViewRequester() }
    LaunchedEffect(lit) { if (lit) sight.bringIntoView() }
    val glow by animateFloatAsState(if (lit) 0.18f else 0f, MaterialTheme.motionScheme.slowEffectsSpec())
    val waiting = notSentAgeMs(m, talk.nowMs)
    val status = m.status()?.takeIf { m.fromMe && (m.lost == null || m.lost == Lost.Edit) }
    val meta = timed || m.edited || m.threadReplies > 0 || m.pinned || m.saved || m.lost != null || status == MessageStatus.Sending
    val said = listOfNotNull(author, timeOfDay(m.sentAtMs).takeIf { !meta }, status?.takeIf { !meta }?.let { statusLabel(s, it) }).joinToString(", ")
    val deleted = m.kind == MessageKind.Deleted
    Column(
        modifier.bringIntoViewRequester(sight).acrossRun({ sheet.ink.copy(alpha = glow) }, 8.dp, 6.dp)
            .then(if (talk.quiet) Modifier.semantics(mergeDescendants = true) { stateDescription = said } else Modifier.opensMenu(s.talk.actions, said) { talk.open(m.id) }).testTag(Tags.Bubble),
    ) {
        if (named) {
            Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Our own face is the one we have everywhere else, not the initials of "You".
                Face(talk.actions.myName.takeIf { m.fromMe } ?: author, if (m.fromMe) talk.actions.myPicture else talk.picture.takeUnless { talk.group }, 26.dp)
                Text(author, style = familyType(14, 700), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (m.forwarded) ForwardedMark(Modifier.padding(bottom = 4.dp))
        m.replyTo?.let { q -> QuoteBlock(s, q, if (talk.group) s.groups.someone else talk.peer, talk.jump) }
        val end: (@Composable () -> Unit)? = if (meta) ({ Meta(s, m, status, talk) }) else null
        val attachment = m.kind as? MessageKind.Attachment
        when {
            piece.size > 1 -> BodyAndMeta(remember { LastLine() }, end) { Album(s, piece, talk) }
            attachment != null -> BodyAndMeta(remember { LastLine() }, end) {
                val shown = talk.state.attachments[m.id]
                AttachmentBody(s, m.id, attachment, shown, open = { talk.photo(m.id) }.takeIf { shown is AttachmentShown.Image }) { talk.actions.fetch(m.id) }
            }
            else -> {
                // Another text, another last line.
                val line = remember(m.text, m.kind) { LastLine() }
                BodyAndMeta(line, end) {
                    CompositionLocalProvider(LocalLastLine provides line, LocalFoundWords provides words) {
                        if (deleted) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(QxIcons.Delete, null, Modifier.size(18.dp), tint = sheet.quiet)
                                Text(s.groups.deleted, style = familyType(16, 467, 1.375f), color = sheet.quiet)
                            }
                        } else {
                            MessageBody(m, placeholder(s, m))
                        }
                    }
                }
            }
        }
        if (m.reactions.isNotEmpty() && !deleted) Reactions(s, m.reactions, { if (!talk.quiet) talk.actions.react(m.id, it) }, Modifier.padding(top = 6.dp))
        waiting?.let { NotSentLine(it, Modifier.padding(top = 6.dp).acrossRun({ sheet.hollow }, bleed = 8.dp), talk.actions.retryNow) }
        m.lost?.let { LostLine(it, { talk.actions.sendLostAgain(m.id) }.takeIf { m.canSendAgain }, Modifier.padding(top = 6.dp)) }
    }
}

/** The text a message shows when it has none of its own. */
internal fun placeholder(s: Strings, m: Message): String = when (val k = m.kind) {
    MessageKind.Deleted -> s.groups.deleted
    is MessageKind.Poll -> k.question
    is MessageKind.Attachment -> k.name ?: when (k.file) {
        FileKind.Voice, FileKind.Audio -> s.unsentVoice
        FileKind.File -> s.unsentFile
        else -> s.ui.photoOrVideo
    }
    MessageKind.ExpiryChange -> s.talk.timerChanged
    else -> s.unsupportedMessage
}

/** The time stands beside the last line when there is room for it, else under it; always at the run's end. */
@Composable
private fun BodyAndMeta(last: LastLine, meta: (@Composable () -> Unit)?, body: @Composable () -> Unit) {
    if (meta == null) return body()
    val run = LocalRunWidth.current
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
    Layout({ Box { body() }; Box { meta() } }) { (b, e), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val content = b.measure(loose)
        val end = e.measure(loose)
        val t = last.layout
        val right = if (ltr && t != null && t.lineCount > 0 && t.getParagraphDirection((t.layoutInput.text.length - 1).coerceAtLeast(0)) == ResolvedTextDirection.Ltr) {
            ceil(t.getLineRight(t.lineCount - 1)).toInt() + 14.dp.roundToPx()
        } else {
            Int.MAX_VALUE - end.width
        }
        val beside = right + end.width <= constraints.maxWidth
        val w = if (beside) maxOf(content.width, right + end.width) else maxOf(content.width, end.width)
        val h = if (beside) maxOf(content.height, end.height) else content.height + end.height + 2.dp.roundToPx()
        layout(w, h) {
            content.placeRelative(0, 0)
            end.placeRelative(maxOf(run?.px ?: 0, w) - end.width, h - end.height)
        }
    }
}

/** "modifié · Lu · 14:24" with its marks. */
@Composable
private fun Meta(s: Strings, m: Message, status: MessageStatus?, talk: Talk) {
    val quiet = sheetHere().quiet
    val type = familyType(12, 550, 1.65f).tabular()
    // One line, or more where large letters need them.
    FlowRow(horizontalArrangement = Arrangement.End, itemVerticalAlignment = Alignment.CenterVertically) {
        val seen = m.seenBy?.size ?: 0
        if (m.edited) {
            Text(s.chat.edited, style = type, color = quiet, maxLines = 1)
            Text(" · ", Modifier.clearAndSetSemantics {}, style = type, color = quiet)
        }
        if (m.threadReplies > 0) {
            Text(
                s.chat.threadReplies(m.threadReplies), Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button) { talk.actions.openThread(m.id) }.testTag(Tags.ThreadReplies),
                style = familyType(12, 700, 1.65f), color = sheetHere().ink, maxLines = 1,
            )
            Text(" · ", style = type, color = quiet)
        }
        // The mark says it too, to a screen reader.
        val read = if (seen > 0) s.ui.seenBy(seen) else s.ui.read.takeIf { status == MessageStatus.Read }
        read?.let { Text("$it · ", if (seen > 0) Modifier else Modifier.clearAndSetSemantics {}, style = type, color = quiet, maxLines = 1) }
        Text(timeOfDay(m.sentAtMs), style = type, color = quiet, maxLines = 1)
        status?.let {
            Icon(
                when (it) {
                    MessageStatus.Sending -> QxIcons.Pending
                    MessageStatus.Sent -> QxIcons.Sent
                    MessageStatus.Delivered, MessageStatus.Read, is MessageStatus.SeenBy -> QxIcons.Confirmed
                },
                statusLabel(s, it), Modifier.padding(start = 5.dp).size(16.dp).testTag(Tags.Delivery), tint = quiet,
            )
        }
        if (m.pinned) Icon(QxIcons.Keep, s.chatList.pinned, Modifier.padding(start = 5.dp).size(16.dp), tint = quiet)
        if (m.saved) Icon(QxIcons.Star, s.saved.title, Modifier.padding(start = 5.dp).size(16.dp), tint = quiet)
    }
}

@Composable
private fun QuoteBlock(s: Strings, q: Quote, peer: String, onOpen: (MessageId) -> Unit) {
    val sheet = sheetHere()
    val (fromMe, target) = when (q) {
        is Quote.Text -> q.fromMe to q.target
        is Quote.Unsupported -> q.fromMe to q.target
        Quote.Unavailable -> null to null
    }
    Column(
        Modifier.padding(bottom = 8.dp).acrossRun({ sheet.hollow }).clip(RoundedCornerShape(Hollow))
            .then(if (target != null) Modifier.clickable(onClickLabel = s.unread.openOriginal) { onOpen(target) } else Modifier)
            .testTag(Tags.ReplyQuote).padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        fromMe?.let { Text(if (it) s.chat.you else peer, style = familyType(13, 700), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        val text = when (q) {
            is Quote.Text -> if (q.truncated) q.snippet + "…" else q.snippet
            is Quote.Unsupported -> s.unsupportedMessage
            Quote.Unavailable -> s.chat.quoteUnavailable
        }
        Text(text, style = familyType(14, 467), color = sheet.quiet, maxLines = if (LocalDensity.current.fontScale > 1.3f) 2 else 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun Reactions(s: Strings, reactions: List<Reaction>, react: (String) -> Unit, modifier: Modifier) {
    val sheet = sheetHere()
    val emoji = LocalEmojiRenderer.current
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        reactions.forEach { r ->
            Row(
                Modifier.clip(RoundedCornerShape(14.dp)).background(if (r.mine) sheet.ink else sheet.hollow).clickable(role = Role.Button) { react(r.emoji) }
                    .semantics { contentDescription = s.chat.reacted(r.emoji, r.count) }.testTag(Tags.Reaction)
                    .heightIn(min = 28.dp).padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                emoji.Draw(r.emoji, 18.dp, Modifier)
                Text(r.count.toString(), style = familyType(13, 631).tabular(), color = if (r.mine) sheet.colour else sheet.ink)
            }
        }
    }
}

/** Where a sent message stands, as its mark shows it. */
sealed interface MessageStatus {
    data object Sending : MessageStatus
    data object Sent : MessageStatus
    data object Delivered : MessageStatus
    data object Read : MessageStatus
    data class SeenBy(val members: List<String>) : MessageStatus
}

fun Message.status(): MessageStatus? = when (tick) {
    com.getqxchat.ui.core.Tick.Sending -> MessageStatus.Sending
    com.getqxchat.ui.core.Tick.Sent -> MessageStatus.Sent
    com.getqxchat.ui.core.Tick.Delivered -> MessageStatus.Delivered
    com.getqxchat.ui.core.Tick.Read -> MessageStatus.Read
    // where the core does not say, the proof of delivery tells (never "read").
    null -> when (delivery) {
        Delivery.Sending -> MessageStatus.Sending
        Delivery.Sent -> MessageStatus.Sent
        Delivery.Confirmed -> MessageStatus.Delivered
        Delivery.Received -> null
    }
}

fun statusLabel(s: Strings, status: MessageStatus): String = when (status) {
    MessageStatus.Sending -> s.sending
    MessageStatus.Sent -> s.sent
    MessageStatus.Delivered -> s.acts.delivered
    MessageStatus.Read -> s.ui.read
    is MessageStatus.SeenBy -> s.ui.seenBy(status.members.size)
}

/** The photos already decoded for the chat on screen; gone with it. */
@Stable
internal class Photos {
    private val kept = mutableMapOf<AttachmentShown.Image, ImageBitmap>()

    fun ready(image: AttachmentShown.Image): ImageBitmap? = kept[image]

    /** Decodes away from the screen's thread, no larger than [side] pixels; null when it is no picture. */
    suspend fun read(image: AttachmentShown.Image, side: Int): ImageBitmap? =
        kept[image] ?: withContext(Dispatchers.Default) { decodeWallpaper(image.bytes)?.let { fitted(it, side) } }?.also {
            // the last 40 photos; a cache by bytes if pictures ever get larger than the screen.
            if (kept.size >= 40) kept.remove(kept.keys.first())
            kept[image] = it
        }
}

internal val LocalPhotos = compositionLocalOf<Photos?> { null }

private fun fitted(image: ImageBitmap, side: Int): ImageBitmap {
    val part = side.toFloat() / minOf(image.width, image.height)
    if (part >= 1f) return image
    val size = IntSize((image.width * part).roundToInt().coerceAtLeast(1), (image.height * part).roundToInt().coerceAtLeast(1))
    return ImageBitmap(size.width, size.height).also { small ->
        Canvas(small).drawImageRect(image, dstSize = size, paint = Paint().apply { filterQuality = FilterQuality.Medium })
    }
}

/** A photo in the room it always takes, filled once it is decoded; a touch opens it whole. */
@Composable
private fun Photo(s: Strings, image: AttachmentShown.Image, open: (() -> Unit)?, modifier: Modifier) {
    val photos = LocalPhotos.current ?: remember { Photos() }
    val hollow = sheetHere().hollow
    val side = with(LocalDensity.current) { 408.dp.roundToPx() }
    val shown by produceState(photos.ready(image), image) { value = photos.read(image, side) }
    Box(
        modifier.clip(RoundedCornerShape(Hollow)).background(hollow)
            .then(if (open != null) Modifier.clickable(onClickLabel = s.talk.openPhoto, onClick = open) else Modifier)
            .semantics { contentDescription = s.ui.photoOrVideo }.testTag(Tags.AttachmentImage),
    ) { shown?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
}

private const val PHOTO_RATIO = 1 / 0.68f

/** The first large, the others two by two under it; two alone lie side by side. */
@Composable
private fun Album(s: Strings, photos: List<Message>, talk: Talk) {
    @Composable
    fun One(m: Message, modifier: Modifier) {
        val shown = talk.state.attachments[m.id]
        if (shown is AttachmentShown.Image) {
            Photo(s, shown, { talk.photo(m.id) }, modifier)
        } else {
            Box(modifier.clip(RoundedCornerShape(Hollow)).background(sheetHere().hollow), contentAlignment = Alignment.Center) { PhotoWait(s, shown) { talk.actions.fetch(m.id) } }
        }
    }
    Column(Modifier.widthIn(max = 408.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val head = photos.size % 2
        if (head == 1) One(photos[0], Modifier.fillMaxWidth().aspectRatio(PHOTO_RATIO))
        for (two in photos.drop(head).chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { for (m in two) One(m, Modifier.weight(1f).aspectRatio(if (photos.size == 2) 1f else PHOTO_RATIO)) }
        }
    }
}

/** A photo of an album not here yet. */
@Composable
private fun PhotoWait(s: Strings, shown: AttachmentShown?, fetch: () -> Unit) {
    val sheet = sheetHere()
    when (shown) {
        AttachmentShown.Remote -> Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = fetch).testTag(Tags.FetchAttachment), contentAlignment = Alignment.Center,
        ) { Icon(QxIcons.Download, s.account.download, Modifier.size(24.dp), tint = sheet.ink) }
        AttachmentShown.Gone -> Text(s.sharedMedia.gone, Modifier.padding(12.dp), style = familyType(13, 550), color = sheet.quiet)
        else -> Icon(QxIcons.Image, s.ui.photoOrVideo, Modifier.size(24.dp), tint = sheet.quiet)
    }
}

/** A picture once the core checked it, else what the transfer is doing; a tap fetches a received one. */
@Composable
internal fun AttachmentBody(s: Strings, id: MessageId, a: MessageKind.Attachment, shown: AttachmentShown?, open: (() -> Unit)? = null, fetch: () -> Unit) {
    if (shown is AttachmentShown.Voice) return VoiceBody(id, shown, a.waveform)
    if (shown is AttachmentShown.Image) return Photo(s, shown, open, Modifier.widthIn(max = 408.dp).fillMaxWidth().aspectRatio(PHOTO_RATIO))
    val sheet = sheetHere()
    val remote = shown == AttachmentShown.Remote
    val done = when (shown) {
        is AttachmentShown.Sending -> shown.done.toFloat() / shown.total.coerceAtLeast(1)
        is AttachmentShown.Fetching -> shown.done.toFloat() / shown.total.coerceAtLeast(1)
        else -> null
    }
    Column(Modifier.clip(RoundedCornerShape(Hollow)).then(if (remote) Modifier.clickable(onClickLabel = s.account.download, role = Role.Button, onClick = fetch).testTag(Tags.FetchAttachment) else Modifier)) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(Hollow)).background(sheet.hollow), contentAlignment = Alignment.Center) {
                val icon = when (a.file) {
                    FileKind.Image, FileKind.Avatar -> QxIcons.Image
                    FileKind.Video -> QxIcons.Videocam
                    FileKind.Voice, FileKind.Audio -> QxIcons.Mic
                    FileKind.File -> QxIcons.File
                }
                Icon(icon, null, Modifier.size(24.dp), tint = sheet.ink)
            }
            Column(Modifier.weight(1f, fill = false)) {
                Text(a.name ?: if (a.file == FileKind.File) s.unsentFile else if (a.file == FileKind.Voice) s.unsentVoice else s.ui.photoOrVideo, style = familyType(15, 631), maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                val size = s.ui.megabytes(((a.size + 999_999) / 1_000_000).toInt())
                Text(
                    if (shown == AttachmentShown.Gone) s.sharedMedia.gone else if (done != null) "$size · ${s.talk.percent((done * 100).toInt())}" else size,
                    style = familyType(13, 550).tabular(), color = sheet.quiet,
                )
            }
            if (remote) Icon(QxIcons.Download, null, Modifier.size(24.dp), tint = sheet.ink)
        }
        if (done != null) {
            Box(Modifier.padding(top = 6.dp).size(width = 200.dp, height = 4.dp).clip(CircleShape).background(sheet.hollow).drawBehind {
                drawRoundRect(sheet.ink, size = Size(size.width * done, size.height), cornerRadius = CornerRadius(size.height / 2))
            })
        }
    }
}
