@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Lost
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.Poll
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.talk
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.chatSheet
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.tabular
import kotlin.math.abs
import kotlin.math.roundToInt

/** The coloured spine down the start of a poll, which holds the marks and widens into each answer's share. */
private val PollSpine = 56.dp
private val PollWidth = 640.dp
private const val SHOWN_VOTERS = 3

/** A poll in the feed, from edge to edge: who asks and when above it, reactions and replies below. */
@Composable
internal fun PollRow(m: Message, poll: Poll, talk: Talk, width: Dp, modifier: Modifier) {
    val s = LocalStrings.current
    val names: (MemberId) -> String = { v -> talk.state.members.firstOrNull { it.id == v }?.let { if (it.me) s.chat.you else it.name } ?: s.groups.someone }
    Column(modifier.fillMaxWidth()) {
        PollCard(
            poll, names, { talk.actions.vote(m.id, it) }, { talk.closePoll(m.id) },
            Modifier.testTag(Tags.PollCard).opensMenu(s.talk.actions, "${talk.author(m, s.chat.you)}, ${timeOfDay(m.sentAtMs)}") { talk.open(m.id) },
            // Our own chip has our face, not the initials of the word for us.
            face = { v -> talk.actions.myName?.takeIf { talk.state.members.firstOrNull { it.id == v }?.me == true }?.let { it to talk.actions.myPicture } },
            mine = m.fromMe, author = (talk.actions.myName.takeIf { m.fromMe } ?: talk.author(m, s.chat.you)).takeIf { talk.group }, picture = talk.actions.myPicture.takeIf { m.fromMe }, time = timeOfDay(m.sentAtMs), page = talk.mine, own = talk.other, free = width > PollWidth,
        ) {
            val status = m.status()?.takeIf { m.fromMe && (m.lost == null || m.lost == Lost.Edit) }
            if (status == MessageStatus.Sending) Text(statusLabel(s, status), Modifier.testTag(Tags.Delivery), style = familyType(13, 631), color = talk.other.quiet)
            if (m.threadReplies > 0) {
                Text(
                    s.chat.threadReplies(m.threadReplies), Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button) { talk.actions.openThread(m.id) }.testTag(Tags.ThreadReplies),
                    style = familyType(13, 700),
                )
            }
            if (m.reactions.isNotEmpty()) Reactions(s, m.reactions, { talk.actions.react(m.id, it) }, Modifier)
        }
    }
}

/**
 * A poll: one band, with a spine of the chat's colour that holds the marks and runs into the share of
 * each answer; the joints are the family's. The shares show once we voted, to its author, and on a
 * closed poll. Votes are not anonymous: the faces of who voted stand before the share.
 */
@Composable
fun PollCard(
    poll: Poll, names: (MemberId) -> String, vote: (Int) -> Unit, close: () -> Unit, modifier: Modifier = Modifier, mine: Boolean = false,
    face: (MemberId) -> Pair<String, Picture?>? = { null }, author: String? = null, picture: Picture? = null, time: String? = null, page: Sheet = chatSheet(poll.question, null, null, MaterialTheme.isDark), own: Sheet = sheetHere(),
    /** The page is wider than the poll: like a message, it is held by the page's start edge and its other side is round. */
    free: Boolean = false, more: @Composable () -> Unit = {},
) {
    val s = LocalStrings.current
    val g = s.groups
    val voters = poll.voters
    val results = poll.ownChoices != 0 || poll.closed || mine
    val most = poll.options.maxOfOrNull { it.voters.size } ?: 0
    val shares = poll.options.map { if (voters == 0 || !results) 0f else it.voters.size.toFloat() / voters }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val shown = shares.map { animateFloatAsState(it, spec) }
    CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides own.ink, LocalSheet provides own) {
        Column(modifier.widthIn(max = PollWidth).fillMaxWidth().then(if (free) Modifier.heldByEdge(own.colour, Round, false) else Modifier.heldByEdge(own.colour, 0.dp, false).heldByEdge(own.colour, 0.dp, true)).padding(top = 14.dp, bottom = 12.dp)) {
            if (author != null || time != null) {
                Row(Modifier.fillMaxWidth().padding(end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(PollSpine + 14.dp), contentAlignment = Alignment.CenterStart) { author?.let { Face(it, picture, 26.dp, Modifier.padding(start = (PollSpine - 26.dp) / 2)) } }
                    Text(author.orEmpty(), Modifier.weight(1f), style = familyType(14, 700), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    time?.let { Text(it, style = familyType(12, 550).tabular(), color = own.quiet) }
                }
            }
            Text(poll.question, Modifier.padding(start = PollSpine + 14.dp, end = 16.dp, bottom = 10.dp).semantics { heading() }, style = familyType(19, 700))
            poll.options.forEachIndexed { i, o ->
                val chosen = poll.ownChoices and (1 shl i) != 0
                val next = if (poll.multi) poll.ownChoices xor (1 shl i) else if (chosen) 0 else 1 shl i
                // Once closed only the winner keeps the whole colour.
                val fill = if (poll.closed && (o.voters.size < most || most == 0)) lerp(own.colour, page.colour, 0.45f) else page.colour
                Box(
                    Modifier.fillMaxWidth()
                        .drawBehind {
                            fun end(k: Int) = shown.getOrNull(k)?.value?.let { PollSpine.toPx() + (size.width - PollSpine.toPx()) * it.coerceIn(0f, 1f) }
                            val path = Path().apply { share(end(i)!!, size.height, end(i - 1), end(i + 1), Round.toPx(), Hollow.toPx()) }
                            if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Ltr) drawPath(path, fill)
                            else scale(-1f, 1f) { drawPath(path, fill) }
                        }
                        .selectable(selected = chosen, enabled = !poll.closed, role = if (poll.multi) Role.Checkbox else Role.RadioButton, onClick = { vote(next) })
                        .testTag(Tags.pollOption(i)),
                ) {
                    if (results) {
                        // As wide as the colour of this answer.
                        Box(Modifier.matchParentSize()) {
                            Box(Modifier.layout { m, c -> val p = m.measure(Constraints.fixed((PollSpine.toPx() + (c.maxWidth - PollSpine.toPx()) * shares[i]).roundToInt(), c.maxHeight)); layout(p.width, p.height) { p.place(0, 0) } }.testTag(Tags.pollBar(i)))
                        }
                    }
                    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(PollSpine + 14.dp), contentAlignment = Alignment.CenterStart) {
                            if (!poll.closed || chosen) {
                                val icon = if (poll.multi) (if (chosen) QxIcons.CheckBoxFill else QxIcons.CheckBoxBlank) else if (chosen) QxIcons.CheckCircleFill else QxIcons.Circle
                                Icon(icon, null, Modifier.padding(start = (PollSpine - 24.dp) / 2).size(24.dp), tint = page.ink)
                            }
                        }
                        BesideOrUnder(Modifier.weight(1f).padding(vertical = 6.dp), { Text(o.text, style = familyType(16, if (chosen) 700 else 550)) }) {
                            if (results) Row(verticalAlignment = Alignment.CenterVertically) {
                                Voters(o.voters.map { names(it) to (face(it) ?: (names(it) to null)) }, fill)
                                Text(s.talk.percent((shares[i] * 100).roundToInt()), Modifier.padding(start = 8.dp), style = familyType(15, 700).tabular())
                            }
                        }
                    }
                }
            }
            BesideOrUnder(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = PollSpine + 14.dp, end = 16.dp, top = 8.dp), {
                Column {
                    val foot = familyType(13, 631)
                    if (poll.closed) {
                        Text(g.pollClosed, style = foot, color = own.quiet)
                        Text("${g.voters(voters)} · ${g.finalResults}", style = foot, color = own.quiet)
                    } else {
                        Text("${if (poll.multi) g.chooseMany else g.chooseOne} · ${g.publicVotes}", style = foot, color = own.quiet)
                        Text(g.voters(voters) + if (results) "" else " · ${g.voteToSee}", style = foot, color = own.quiet)
                    }
                    more()
                }
            }) {
                if (poll.canClose && !poll.closed) {
                    Text(
                        g.closePoll, Modifier.clip(RoundedCornerShape(24.dp)).background(own.hollow).clickable(role = Role.Button, onClick = close)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        style = familyType(14, 631),
                    )
                }
            }
        }
    }
}

/** One answer's part of the colour, [end] wide: round where it sticks out past its neighbours, hollow where one sticks out past it. */
private fun Path.share(end: Float, height: Float, above: Float?, below: Float?, round: Float, hollow: Float) {
    fun corner(next: Float?, free: Float): Float = if (next == null) free else minOf(abs(end - next) / 2, height / 2)
    // Up: the top end corner, then the bottom one.
    val top = minOf(round, corner(above, round))
    val bottom = minOf(round, corner(below, round))
    moveTo(0f, 0f)
    if (above == null || above < end) { lineTo(end - top, 0f); quadraticTo(end, 0f, end, top) }
    else { val h = minOf(hollow, top); lineTo(end + h, 0f); quadraticTo(end, 0f, end, h) }
    if (below == null || below < end) { lineTo(end, height - bottom); quadraticTo(end, height, end - bottom, height) }
    else { val h = minOf(hollow, bottom); lineTo(end, height - h); quadraticTo(end, height, end + h, height) }
    lineTo(0f, height)
    close()
}

/** [end] beside [main] where [main] keeps its lines, else on a line of its own underneath. */
@Composable
private fun BesideOrUnder(modifier: Modifier, main: @Composable () -> Unit, end: @Composable () -> Unit) {
    Layout({ Box { main() }; Box { end() } }, modifier) { (m, e), c ->
        val second = e.measure(c.copy(minWidth = 0, minHeight = 0))
        val taken = if (second.width == 0) 0 else second.width + 12.dp.roundToPx()
        val beside = m.maxIntrinsicWidth(Constraints.Infinity) + taken <= c.maxWidth
        val first = m.measure(Constraints(maxWidth = if (beside) c.maxWidth - taken else c.maxWidth))
        val h = maxOf(c.minHeight, if (beside) maxOf(first.height, second.height) else first.height + 4.dp.roundToPx() + second.height)
        layout(c.maxWidth, h) {
            first.placeRelative(0, if (beside) (h - first.height) / 2 else 0)
            second.placeRelative(c.maxWidth - second.width, if (beside) (h - second.height) / 2 else h - second.height)
        }
    }
}

/** Up to three faces, one over the next, then "+n"; a face of the [ground]'s own colour takes a lighter tone of it. */
@Composable
private fun Voters(who: List<Pair<String, Pair<String, Picture?>>>, ground: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        who.take(SHOWN_VOTERS).forEachIndexed { i, (label, shown) ->
            val (name, picture) = shown
            Face(name, picture, 26.dp, Modifier.offset(x = (-8 * i).dp).semantics { contentDescription = label }, ground = if (chatSheet(name, null, null, MaterialTheme.isDark).colour == ground) ground else Color.Unspecified)
        }
        if (who.size > SHOWN_VOTERS) Text("+${who.size - SHOWN_VOTERS}", Modifier.offset(x = (-8 * (SHOWN_VOTERS - 1)).dp).padding(start = 4.dp), style = familyType(13, 631))
    }
}
