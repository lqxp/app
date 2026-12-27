@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import com.getqxchat.ui.state.PollDraft
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.focus.focusProperties
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AttachmentShown
import com.getqxchat.ui.core.ChatTheme
import com.getqxchat.ui.core.ChatWallpaper
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.core.MessageLayout
import com.getqxchat.ui.core.RecordedVoice
import com.getqxchat.ui.core.WallpaperPattern
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.i18n.talk
import com.getqxchat.ui.screens.forward.ForwardSheetContent
import com.getqxchat.ui.screens.markdown.LocalKnownMentions
import com.getqxchat.ui.screens.messageactions.ActsTags
import com.getqxchat.ui.screens.messageactions.UNDO_MS
import com.getqxchat.ui.screens.messageactions.canDeleteLocal
import com.getqxchat.ui.screens.pin.PinnedBar
import com.getqxchat.ui.screens.receipts.MessageInfoContent
import com.getqxchat.ui.screens.receipts.notSentAgeMs
import com.getqxchat.ui.state.CallKind
import com.getqxchat.ui.state.ChatWork
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.ThreadView
import com.getqxchat.ui.state.Unsent
import com.getqxchat.ui.theme.Accent
import com.getqxchat.ui.theme.LocalChatStyle
import com.getqxchat.ui.theme.LocalDensityStep
import com.getqxchat.ui.theme.LocalMessageStyle
import com.getqxchat.ui.theme.MotionTokens
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.decodeWallpaper
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.surfaceSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class ConversationActions(
    val back: (() -> Unit)?,
    val send: (String) -> Unit,
    val verify: () -> Unit,
    val dismissWithheld: () -> Unit,
    /** Adds or removes this account's reaction. */
    val react: (MessageId, String) -> Unit = { _, _ -> },
    /** Sends [String] as a reply to the message. */
    val reply: (String, MessageId) -> Unit = { text, _ -> send(text) },
    val call: (CallKind) -> Unit = {},
    /** This chat's own look, and how to change it (null: no chat theme menu). */
    val theme: ChatTheme? = null,
    val setTheme: ((ChatTheme?) -> Unit)? = null,
    /** Opens the contact's profile card, or the group's info. */
    val profile: (() -> Unit)? = null,
    val edit: (MessageId, String) -> Unit = { _, _ -> },
    /** Our own message for everyone; a moderator's delete for others' messages in a group. */
    val delete: (MessageId) -> Unit = {},
    val history: (MessageId) -> Unit = {},
    val closeHistory: () -> Unit = {},
    val createPoll: (String, List<String>, Boolean) -> Unit = { _, _, _ -> },
    val vote: (MessageId, Int) -> Unit = { _, _ -> },
    val closePoll: (MessageId) -> Unit = {},
    /** Sends a picture the platform picker or camera gave; null where there is neither. */
    val sendImage: ((ByteArray) -> Unit)? = null,
    val sendFile: ((PickedFile) -> Unit)? = null,
    val sendVoice: ((RecordedVoice) -> Unit)? = null,
    /** The account's voice bitrate, in kbit/s. */
    val voiceKbps: Int = 16,
    val fetch: (MessageId) -> Unit = {},
    val openForward: (MessageId) -> Unit = {},
    val closeForward: () -> Unit = {},
    val forward: (MessageId, List<ContactId>) -> Unit = { _, _ -> },
    /** Pins (true) or unpins the message for everyone in the chat. */
    val pin: (MessageId, Boolean) -> Unit = { _, _ -> },
    /** Stars (true) or unstars the message on this device only. */
    val save: (MessageId, Boolean) -> Unit = { _, _ -> },
    /** Delete for me: called only once the undo snackbar has closed. */
    val deleteForMe: (MessageId) -> Unit = {},
    val openInfo: (MessageId) -> Unit = {},
    val closeInfo: () -> Unit = {},
    /** "Try now" on a message still sending: runs the core's background work at once. */
    val retryNow: () -> Unit = {},
    /** Sends a lost file once more. */
    val sendLostAgain: (MessageId) -> Unit = {},
    val now: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() },
    /** Opens the message search limited to this conversation (null: no search button). */
    val search: (() -> Unit)? = null,
    /** Sends again what the core had refused in this chat. */
    val sendAgain: (Unsent) -> Unit = {},
    /** The screen scrolled to the message the model asked for (`Conversation.jumpTo`). */
    val jumpDone: () -> Unit = {},
    val openThread: (MessageId) -> Unit = {},
    val closeThread: () -> Unit = {},
    /** Send without a notification sound on the receiver. */
    val sendSilently: (String) -> Unit = { send(it) },
    val replyInThread: (String, MessageId) -> Unit = reply,
    /** What is under way in this chat, kept while another one is open; null: only while this one shows. */
    val work: ChatWork? = null,
    /** Runs to its end even if the chat closes meanwhile (a file being read, a voice note being closed); null: stops with the chat. */
    val finish: ((suspend () -> Unit) -> Unit)? = null,
    /** The search this chat was opened from, on a phone. */
    val found: com.getqxchat.ui.screens.search.Found? = null,
    /** The message a search hit opened, and the words marked in it. */
    val marked: Pair<MessageId, String>? = null,
    /** The other person's picture; a group's comes with it. */
    val picture: Picture? = null,
    /** This account's name and picture, as its own things are signed; null: "You". */
    val myName: String? = null,
    val myPicture: Picture? = null,
    /** Every chat's picture, for the list one forwards to. */
    val pictures: Map<ContactId, Picture> = emptyMap(),
    /** The server is not reached: said on the bar. */
    val offline: Boolean = false,
    val unblock: (() -> Unit)? = null,
)

/** From this width of the page on, the header has room for the search and the feed for its margins. */
private val WidePage = 500.dp
private val ThreadPaneWidth = 360.dp
private const val ThreadSheetHeight = 0.9f

/** Below this height (in lines of text) the page keeps only what is needed to write. */
private val LowPage = 330.dp

/** One chat. What is under way in it (the text typed, a reply, a poll) never shows in another one, and waits for it in [ConversationActions.work]. */
@Composable
fun ConversationScreen(state: Conversation, actions: ConversationActions, modifier: Modifier = Modifier) = key(state.contact.id) {
    ConversationContent(state, actions, modifier)
}

/** What lies over the page. */
private sealed interface Over {
    data class Menu(val id: MessageId) : Over
    data class Delete(val id: MessageId) : Over
    data class Info(val message: Message) : Over
    data class Photo(val id: MessageId) : Over
    data class ClosePoll(val id: MessageId) : Over
}

@Composable
private fun ConversationContent(state: Conversation, actions: ConversationActions, modifier: Modifier) {
    val s = LocalStrings.current
    val contact = state.contact
    val group = contact.group
    val name = contact.displayName
    val work = actions.work ?: remember { ChatWork(actions.deleteForMe) }
    var over by remember { mutableStateOf<Over?>(null) }
    val playbackScope = rememberCoroutineScope()
    // The app's own goes on in another chat; a conversation shown alone has its own.
    val playback = LocalVoicePlayback.current ?: remember { VoicePlayback(playbackScope) }
    DisposableEffect(contact.id) {
        playback.here = contact.id
        onDispose { if (playback.here == contact.id) playback.here = null }
    }
    SideEffect {
        playback.about = { id -> state.messages.firstOrNull { it.id == id }?.let { m ->
            val who = if (m.fromMe) s.chat.you else m.senderName ?: m.sender?.let { who -> state.members.firstOrNull { it.id == who }?.name } ?: name
            VoiceFrom(contact.id, who, actions.myName.takeIf { m.fromMe } ?: who, actions.myPicture.takeIf { m.fromMe })
        } }
        playback.next = { id ->
            state.messages.dropWhile { it.id != id }.drop(1).firstNotNullOfOrNull { m -> (state.attachments[m.id] as? AttachmentShown.Voice)?.let { m.id to it } }
        }
    }
    // A delete for me waits for its undo line; the message is hidden meanwhile.
    val undo = work.undo
    DisposableEffect(undo) { onDispose { undo.flush() } }
    LaunchedEffect(undo.pending) {
        if (undo.pending != null) {
            delay(UNDO_MS)
            undo.flush()
        }
    }
    val shown = remember(state, undo.pending) { undo.pending?.let { hidden -> state.copy(messages = state.messages.filter { it.id != hidden }) } ?: state }
    // Only a message still leaving grows old on the page.
    val leaving = state.messages.any { it.status() == MessageStatus.Sending }
    val nowMs by produceState(actions.now(), leaving, state.messages.size) {
        value = actions.now()
        while (leaving) { delay(15_000); value = actions.now() }
    }
    val known = remember(state.members) { state.members.mapNotNull { it.name?.lowercase()?.replace(' ', '_') }.toSet() }
    val page = pageSheet(contact, actions.picture, actions.theme?.seed)
    val dark = MaterialTheme.isDark
    val style = LocalChatStyle.current
    val neutral = pageSheet(contact.copy(blocked = false, keyChanged = false, checkFailed = false), actions.picture, actions.theme?.seed)
    val mine = remember(style, neutral, dark) { if (style.ownChosen) surfaceSheet(style.own, style.onOwn, dark) else neutral }
    val other = remember(style, dark) { surfaceSheet(style.other, style.onOther, dark) }
    val list = rememberLazyListState()
    val nav = rememberMessageNav(shown, list)
    val names: (MemberId?) -> String = remember(state.members, s) { { id -> state.members.firstOrNull { it.id == id }?.name ?: s.groups.someone } }
    val current by rememberUpdatedState(actions)
    val talk = remember(state.contact, state.attachments, state.polls, state.members, nowMs, mine, other, style, names, actions.picture, actions.myName, actions.myPicture, actions.marked) {
        Talk(
            group != null, name, actions.picture, names, state, current, nowMs, mine, other, style.layout == MessageLayout.Lines, style.radius,
            open = { over = Over.Menu(it) }, reply = { work.editing = null; work.replyTo = it }, jump = nav::jumpTo, lit = { nav.highlighted },
            photo = { over = Over.Photo(it) }, closePoll = { over = Over.ClosePoll(it) },
        )
    }
    val photos = remember { Photos() }
    val alarmed = group == null && contact.keyChanged && !contact.blocked
    CompositionLocalProvider(LocalVoicePlayback provides playback, LocalKnownMentions provides { it in known }, LocalPhotos provides photos) {
        BoxWithConstraints(modifier.fillMaxSize().background(page.colour)) {
            val wide = maxWidth >= WidePage
            val threadSide = maxWidth >= 840.dp
            val scale = LocalDensity.current.fontScale
            val low = maxHeight / scale < LowPage
            // Nobody wrote here yet: the person, and who can read.
            val bare = shown.messages.isEmpty() && !state.loading && state.imported == null
            Row {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    ConversationHeader(state, actions, page, wide, bare = bare && !low, low = low)
                    if (state.withheld) WithheldLine(s.withheldBanner(name), page, actions.dismissWithheld)
                    // Above the messages, which open at the last one: stays in sight until the contact is verified again.
                    if (alarmed && !low) KeyChanged(contact, page, actions.verify)
                    if (!low) PinnedBar(state.pins, nav::jumpTo, Modifier.padding(horizontal = 8.dp), page)
                    if (bare) {
                        Bare(contact, actions, page, Modifier.weight(1f))
                    } else {
                        ChatBackground(
                            Modifier.weight(1f).padding(horizontal = if (wide) 12.dp else 0.dp).clip(RoundedCornerShape(Round)).background(MaterialTheme.colorScheme.surface),
                        ) {
                            Feed(shown, talk, nav, list, page, verify = actions.verify, jumped = actions.jumpDone)
                        }
                    }
                    undo.pending?.let { UndoLine(s.acts.deletedForMe, s.acts.undo, page, undo::undo) }
                    if (actions.offline && !low) StateLine(QxIcons.WifiOff, s.talk.offline, page)
                    when {
                        // While one goes from hit to hit, the search has the field's place.
                        actions.found != null -> com.getqxchat.ui.screens.search.FoundBar(actions.found, page)
                        contact.blocked -> BlockedBar(name, page, actions.unblock)
                        // A poll is written where messages are; closed, it waits like a draft.
                        work.poll != null && group?.removed != true && !(group?.locked == true && group.ownRole == null) -> PollWriter(
                            work.poll ?: PollDraft(), page, post = { q, o, m -> work.pollKept = null; actions.createPoll(q, o, m) }, close = { work.pollKept = work.poll; work.poll = null },
                        )
                        else -> Composer(
                            page, state.sending, work, name,
                            send = { text ->
                                val target = work.replyTo
                                work.replyTo = null
                                if (target != null) actions.reply(text, target.id) else actions.send(text)
                            },
                            sendSilently = { text ->
                                work.replyTo = null
                                actions.sendSilently(text)
                            },
                            edit = { m, text -> actions.edit(m.id, text) },
                            group = group != null, members = state.members,
                            locked = group != null && (group.removed || (group.locked && group.ownRole == null)),
                            calm = alarmed,
                            sendImage = actions.sendImage, sendFile = actions.sendFile, sendVoice = actions.sendVoice, voiceKbps = actions.voiceKbps,
                            sendAgain = actions.sendAgain, finish = actions.finish,
                            // Up to the top of the messages, under the header.
                            beside = if (wide) this@BoxWithConstraints.maxHeight - 160.dp else null,
                        )
                    }
                }
                state.thread?.takeIf { threadSide }?.let { thread ->
                    Box(Modifier.width(ThreadPaneWidth).fillMaxHeight()) { ThreadContent(state, thread, talk, page, work, Modifier.fillMaxSize().padding(end = 12.dp, bottom = 12.dp)) }
                }
            }
            state.thread?.takeIf { !threadSide }?.let { thread ->
                QxSheet(actions.closeThread, colour = page.colour) { ThreadContent(state, thread, talk, page, work, Modifier.fillMaxWidth().fillMaxHeight(ThreadSheetHeight)) }
            }
            Overlays(state, over, { over = it }, talk, page, work, actions)
        }
    }
}

/** What rises over the page: a message's menu and what it leads to. */
@Composable
private fun Overlays(state: Conversation, over: Over?, show: (Over?) -> Unit, talk: Talk, page: Sheet, work: ChatWork, actions: ConversationActions) {
    val s = LocalStrings.current
    val role = state.contact.group?.ownRole
    val close = { show(null) }
    fun find(id: MessageId) = state.messages.firstOrNull { it.id == id }
    when (over) {
        is Over.Menu -> find(over.id)?.let { m ->
            val clipboard = LocalClipboardManager.current
            val gone = m.kind == MessageKind.Deleted
            val line = m.kind == MessageKind.ExpiryChange
            val sheet = if (m.fromMe) talk.mine else talk.other
            val list = buildList {
                m.text?.let { text -> add(MenuAction(QxIcons.Copy, s.ui.copy, "") { clipboard.setText(AnnotatedString(text)); close() }) }
                if (m.fromMe && m.kind == MessageKind.Text && m.text != null) add(MenuAction(QxIcons.Edit, s.groups.edit, Tags.EditAction) { work.editing = m; work.editText = m.text; close() })
                if (m.edited) add(MenuAction(QxIcons.Pending, s.groups.history, Tags.HistoryAction) { actions.history(m.id); close() })
                if (m.kind == MessageKind.Text && m.text != null || m.kind is MessageKind.Attachment) add(MenuAction(QxIcons.Forward, s.acts.forward, ActsTags.forward) { actions.openForward(m.id); close() })
                if (state.canPin && !gone) add(MenuAction(QxIcons.Keep, if (m.pinned) s.acts.unpin else s.acts.pin, ActsTags.pin) { actions.pin(m.id, !m.pinned); close() })
                // Neither a deleted message nor a timer line can be starred.
                if (!gone && !line) add(MenuAction(QxIcons.Star, if (m.saved) s.acts.unsave else s.acts.save, ActsTags.save) { actions.save(m.id, !m.saved); close() })
                if (notSentAgeMs(m, talk.nowMs) != null) add(MenuAction(QxIcons.Sync, s.acts.tryNow, ActsTags.tryNow) { actions.retryNow(); close() })
                add(MenuAction(QxIcons.Info, s.ui.messageInfo, Tags.InfoAction) { show(Over.Info(m)) })
                if (!gone) add(MenuAction(QxIcons.Delete, s.talk.delete, Tags.DeleteAction, erases = true) { show(Over.Delete(m.id)) })
            }
            // A deleted message takes no reaction: the core refuses it.
            val title = "${talk.author(m, s.chat.you)}\u00a0: ${m.text?.lineSequence()?.first() ?: placeholder(s, m)}".let { if (s === French) it else it.replace("\u00a0:", ":") }
            MessageMenuSheet(title, sheet, if (gone || line) null else ({ e -> actions.react(m.id, e); close() }), if (line) null else ({ talk.reply(m); close() }), list, close)
        } ?: LaunchedEffect(over) { close() }
        is Over.Delete -> find(over.id)?.let { m ->
            val all = m.kind != MessageKind.Deleted && (m.fromMe || role != null)
            DeleteMessageSheet(
                state.contact.displayName, state.contact.group != null, page,
                forAll = if (all) ({ actions.delete(m.id); close() }) else null,
                here = if (canDeleteLocal(m)) ({ work.undo.start(m.id); close() }) else null,
                onDismiss = close,
            )
        } ?: LaunchedEffect(over) { close() }
        // Our own messages ask the core for the times; the others' were only received.
        is Over.Info -> if (over.message.fromMe) LaunchedEffect(over) { actions.openInfo(over.message.id) }
        is Over.ClosePoll -> AskSheet("${s.groups.closePoll}\u202f?".let { if (s === French) it else it.replace("\u202f", "") }, s.talk.closePollBody, s.groups.closePoll, page, close) { actions.closePoll(over.id) }
        is Over.Photo -> (state.attachments[over.id] as? AttachmentShown.Image)?.let { image ->
            val whole by produceState<androidx.compose.ui.graphics.ImageBitmap?>(LocalPhotos.current?.ready(image), image) {
                value = withContext(Dispatchers.Default) { decodeWallpaper(image.bytes) } ?: value
            }
            val file = find(over.id)?.kind as? MessageKind.Attachment
            val name = file?.name ?: s.ui.photoOrVideo
            val saveFile = LocalPlatform.current.saveFile
            PhotoPage(whole, name, file?.size ?: image.bytes.size.toLong(), page, saveFile?.let { save -> { save(file?.name ?: "qxchat.webp", image.bytes) } }, close)
        } ?: LaunchedEffect(over) { close() }
        null -> {}
    }
    CompositionLocalProvider(LocalSheet provides page) {
        state.history?.let { EditHistorySheet(it, onDismiss = actions.closeHistory) }
        val asked = (over as? Over.Info)?.message
        if (state.info != null || asked != null) MessageInfoContent(state.info, names = { talk.names(it) }, onDismiss = { close(); actions.closeInfo() }, asked, asked?.let { talk.author(it, s.chat.you) }.orEmpty())
    }
    state.forward?.let { ForwardSheetContent(it, { targets -> actions.forward(it.message, targets) }, actions.closeForward, actions.pictures) }
}

/** The replies to one message, and a bar to add one. */
@Composable
private fun ThreadContent(state: Conversation, thread: ThreadView, talk: Talk, page: Sheet, work: ChatWork, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val actions = talk.actions
    val draft = work.threads[thread.root].orEmpty()
    val canWrite = !state.contact.blocked && state.contact.group?.let { !it.removed && (!it.locked || it.ownRole != null) } != false
    fun submit() {
        if (draft.isBlank() || !canWrite) return
        work.threads -= thread.root
        actions.replyInThread(draft.trim(), thread.root)
    }
    val inThread = remember(state, thread.messages) { state.copy(messages = thread.messages, unreadAtOpen = 0, pins = emptyList(), imported = null, jumpTo = null, thread = null) }
    val list = rememberLazyListState()
    val nav = rememberMessageNav(inThread, list)
    val quiet = remember(talk, inThread, nav) { talk.copy(inThread, nav) }
    Column(modifier.testTag(Tags.ThreadPanel)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = 20.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(s.chat.thread, style = familyType(18, 700), color = page.ink, modifier = Modifier.weight(1f).semantics { heading() })
            BarIcon(QxIcons.Close, s.close, "", page, onClick = actions.closeThread)
        }
        Box(Modifier.weight(1f).clip(RoundedCornerShape(Round)).background(MaterialTheme.colorScheme.surface)) { Feed(inThread, quiet, nav, list, page, verify = null, jumped = {}) }
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(
                draft, { work.threads[thread.root] = it },
                Modifier.weight(1f).testTag(Tags.ThreadMessageField).semantics { contentDescription = s.messagePlaceholder }.onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Enter && !event.isShiftPressed) {
                        submit()
                        true
                    } else false
                },
                enabled = canWrite, maxLines = 5, textStyle = LocalMessageStyle.current.copy(color = page.ink), cursorBrush = SolidColor(page.ink),
                decorationBox = { inner ->
                    Box(Modifier.clip(RoundedCornerShape(26.dp)).background(page.hollow).heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                        if (draft.isEmpty()) Text(s.messagePlaceholder, Modifier.clearAndSetSemantics {}, style = LocalMessageStyle.current, color = page.quiet)
                        inner()
                    }
                },
            )
            val able = canWrite && draft.isNotBlank()
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(if (able) page.ink else page.hollow).clickable(enabled = able, role = Role.Button, onClick = ::submit).testTag(Tags.ThreadSend),
                contentAlignment = Alignment.Center,
            ) { Icon(QxIcons.Send, s.send, Modifier.size(24.dp), tint = if (able) page.colour else page.quiet) }
        }
    }
}

/** Who this is and whether they were verified, then the calls. */
@Composable
private fun ConversationHeader(state: Conversation, actions: ConversationActions, page: Sheet, wide: Boolean, bare: Boolean, low: Boolean) {
    val s = LocalStrings.current
    val contact = state.contact
    val name = contact.displayName
    val group = contact.group
    val large = LocalDensity.current.fontScale > 1.3f
    val icons: @Composable () -> Unit = {
        if (wide) actions.search?.let { BarIcon(QxIcons.Search, s.talk.searchHere, Tags.SearchMessages, page, onClick = it) }
        if (!contact.blocked && group?.removed != true) {
            // A group call rings every member.
            BarIcon(QxIcons.Call, s.chat.voiceCall, Tags.VoiceCall, page) { actions.call(CallKind.Voice) }
            BarIcon(QxIcons.Videocam, s.chat.videoCall, Tags.VideoCall, page) { actions.call(CallKind.Video) }
        }
    }
    val who: @Composable (Modifier) -> Unit = { modifier ->
        Row(
            modifier.clip(RoundedCornerShape(Hollow)).then(actions.profile?.let { Modifier.clickable(role = Role.Button, onClick = it).testTag(Tags.OpenProfile) } ?: Modifier).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!bare && !low) if (group?.image != null && actions.picture == null) GroupImage(name, group.image, 42.dp) else Face(name, actions.picture, 42.dp, group = group != null, ground = page.colour)
            Column(Modifier.weight(1f, fill = false)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(name, Modifier.weight(1f, fill = false).semantics { heading() }, style = familyType(18, 700, 1.28f), color = page.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (contact.verified && !contact.keyChanged && !contact.blocked) Icon(QxIcons.Verified, null, Modifier.size(18.dp), tint = page.ink)
                }
                val (icon, status) = when {
                    contact.blocked -> QxIcons.Block to s.talk.blocked
                    group != null -> null to s.groups.members(group.members)
                    contact.checkFailed -> QxIcons.Warning to s.ui.checkFailed
                    contact.keyChanged -> QxIcons.Warning to s.talk.keyChanged
                    contact.verified -> null to s.talk.verified
                    else -> null to null
                }
                if (status != null && !low) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        icon?.let { Icon(it, null, Modifier.size(16.dp), tint = page.quiet) }
                        Text(status, style = familyType(13, 550, 1.54f), color = page.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    val back: @Composable () -> Unit = { actions.back?.let { BarIcon(QxIcons.Back, s.actionBack, "", page, onClick = it) } }
    val pad = Modifier.fillMaxWidth().padding(start = if (actions.back == null) 13.dp else 4.dp, end = 6.dp)
    if (large && !wide && !low) {
        // Large text: the name has a line of its own.
        Column(pad) {
            Row(verticalAlignment = Alignment.CenterVertically) { back(); Spacer(Modifier.weight(1f)); icons() }
            who(Modifier.padding(start = 9.dp, bottom = 8.dp))
        }
    } else {
        Row(pad.heightIn(min = if (low) 48.dp else 72.dp), verticalAlignment = Alignment.CenterVertically) {
            back()
            Box(Modifier.weight(1f)) { who(Modifier) }
            if (!(low && large)) icons()
        }
    }
}

/** The key changed: what to do before writing on. */
@Composable
private fun KeyChanged(contact: Contact, page: Sheet, verify: () -> Unit) {
    val s = LocalStrings.current
    val name = contact.displayName
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 4.dp, bottom = 14.dp).semantics { liveRegion = LiveRegionMode.Assertive }, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(if (contact.checkFailed) s.ui.checkFailedTitle(name) else s.ui.keyQuestionTitle(name), Modifier.padding(horizontal = 6.dp).semantics { heading() }, style = familyType(20, 700), color = page.ink)
        Text(s.ui.keyRecheck(name), Modifier.padding(horizontal = 6.dp).padding(bottom = 6.dp), style = familyType(15, 550, 1.35f), color = page.ink)
        SheetButton(s.ui.keyVerifyAgain, page, modifier = Modifier.testTag(Tags.VerifyAgain), onClick = verify)
    }
}

/** The server may have held a message back. */
@Composable
private fun WithheldLine(text: String, page: Sheet, dismiss: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp).clip(RoundedCornerShape(Hollow)).background(page.hollow).testTag(Tags.WithheldBanner).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(QxIcons.Alarm, null, Modifier.size(22.dp), tint = page.ink)
        Text(text, Modifier.weight(1f).padding(vertical = 10.dp), style = familyType(14, 550, 1.35f), color = page.ink)
        BarIcon(QxIcons.Close, LocalStrings.current.gotIt, "", page, onClick = dismiss)
    }
}

/** One line on the page above the bar. */
@Composable
private fun StateLine(icon: ImageVector, text: String, page: Sheet) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(20.dp), tint = page.ink)
        Text(text, style = familyType(14, 550, 1.35f), color = page.ink)
    }
}

/** The message is gone from view; "Undo" brings it back before the core is called. */
@Composable
private fun UndoLine(text: String, action: String, page: Sheet, undo: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp).testTag(ActsTags.snackbar), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = familyType(14, 550), color = page.ink)
        Text(
            action, Modifier.clip(RoundedCornerShape(24.dp)).background(page.hollow).clickable(role = Role.Button, onClick = undo).testTag(ActsTags.undo).padding(horizontal = 18.dp, vertical = 14.dp),
            style = familyType(14, 700), color = page.ink,
        )
    }
}

/** In place of the bar: why nothing can be written, and the way back. */
@Composable
private fun BlockedBar(name: String, page: Sheet, unblock: (() -> Unit)?) {
    val s = LocalStrings.current
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(s.talk.blockedNotice(name), Modifier.padding(horizontal = 8.dp), style = familyType(15, 550, 1.35f), color = page.ink)
        unblock?.let { SheetButton(s.groups.unblock, page, modifier = Modifier.testTag(Tags.Unblock), onClick = it) }
    }
}

/** No message yet: the person's face, who can read, and the check still to make. */
@Composable
private fun Bare(contact: Contact, actions: ConversationActions, page: Sheet, modifier: Modifier) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val s = LocalStrings.current
    val face = minOf(maxWidth - 80.dp, maxHeight - 190.dp, 340.dp)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        // Too small to be a picture, it leaves its room to the words.
        if (face >= 96.dp) {
            val image = contact.group?.image
            if (image != null && actions.picture == null) GroupImage(contact.displayName, image, face)
            else Face(contact.displayName, actions.picture, face, group = contact.group != null, ground = page.colour)
        }
        Text(intro(s, contact), Modifier.widthIn(max = 420.dp), style = familyType(17, 550, 1.35f), color = page.ink, textAlign = TextAlign.Center)
        if (unverified(contact)) VerifyButton(s, contact.displayName, page, actions.verify)
    }
}

/** Only a check of the keys proves that nobody else reads; before it, only what is true of every chat. */
internal fun intro(s: Strings, contact: Contact): String =
    if (contact.group == null && contact.verified && !contact.keyChanged) s.talk.introOnly(contact.displayName) else s.talk.introServer

private fun unverified(contact: Contact) = contact.group == null && !contact.verified && !contact.keyChanged && !contact.blocked

@Composable
private fun VerifyButton(s: Strings, name: String, sheet: Sheet, verify: () -> Unit) {
    Row(
        Modifier.testTag(Tags.UnverifiedBanner).clip(RoundedCornerShape(28.dp)).background(sheet.hollow).clickable(role = Role.Button, onClick = verify).heightIn(min = 56.dp).padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(QxIcons.Verified, null, Modifier.size(24.dp), tint = sheet.ink)
        Text(s.talk.verifyName(name), style = familyType(16, 631, 1.2f), color = sheet.ink)
    }
}

/** The messages, standing at the bottom of their surface. */
@Composable
private fun Feed(state: Conversation, talk: Talk, nav: MessageNav, list: LazyListState, page: Sheet, verify: (() -> Unit)?, jumped: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val s = LocalStrings.current
    val messages = state.messages
    val importedAt = com.getqxchat.ui.screens.devices.importedLineAt(messages, state.imported)
    val feed = remember(messages, nav.dividerId, importedAt) { feedOf(messages, nav.dividerId, importedAt, ::localDay) }
    nav.feed = feed
    FollowMessages(nav, state, list)
    // A search hit asked for this message; jump once it is in the list.
    LaunchedEffect(state.jumpTo, messages.size) {
        val id = state.jumpTo
        if (id != null && messages.any { it.id == id }) {
            nav.jumpTo(id)
            jumped()
        }
    }
    val today = remember { localDay(kotlin.time.Clock.System.now().toEpochMilliseconds()) }
    val width = maxWidth
    val gap = 14.dp + LocalDensityStep.current
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(top = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.Bottom) {
        item(key = "intro") {
            if (verify != null && !state.loading) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 33.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(intro(s, state.contact), style = familyType(13, 550, 1.4f), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    if (unverified(state.contact)) VerifyButton(s, state.contact.displayName, sheetHere(), verify)
                }
            }
        }
        items(feed, key = { it.key }, contentType = { it::class }) { item ->
            val moving = Modifier.animateItem(fadeInSpec = MotionTokens.DefaultEffects.spec(), placementSpec = MotionTokens.StandardDefaultSpatial.spec())
            when (item) {
                is FeedItem.Day -> Text(
                    dayMark(s, item.atMs, today), moving.fillMaxWidth().padding(top = 14.dp).testTag(Tags.DaySeparator),
                    style = familyType(13, 631, 2f), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
                FeedItem.New -> NewDivider(state.unreadAtOpen, s, page)
                FeedItem.Imported -> state.imported?.let { com.getqxchat.ui.screens.devices.ImportedLine(it) }
                is FeedItem.Timer -> FeedLine(QxIcons.Timer, s.talk.timerChanged, moving)
                is FeedItem.Run -> RunView(item, talk, width, moving.padding(top = gap))
            }
        }
        item(key = "end") { Spacer(Modifier.height(20.dp)) }
    }
    val below = nav.below
    AnimatedVisibility(below != null, Modifier.align(Alignment.BottomEnd).padding(11.dp)) { JumpPill(below ?: 0, s, nav::toLatest) }
    // The memo playing stays in reach once it scrolls out of view.
    val playback = LocalVoicePlayback.current
    val playing = playback?.held?.takeIf { playback.from?.chat == state.contact.id }
    if (playback != null && playing != null) {
        val hidden by remember(playing, nav) {
            derivedStateOf { list.layoutInfo.visibleItemsInfo.none { v -> (nav.feed.getOrNull(v.index - LEAD) as? FeedItem.Run)?.messages?.any { it.id == playing } == true } }
        }
        if (hidden) MiniPlayer(playback, Modifier.align(Alignment.TopCenter), talk.picture.takeIf { state.contact.group == null && messages.firstOrNull { it.id == playing }?.fromMe == false })
    }
}

/** A chat's own colour and wallpaper, over the app theme; only for this chat. */
@Composable
internal fun ChatThemeSheet(theme: ChatTheme?, set: (ChatTheme?) -> Unit, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val t = s.theme
    QxSheet(onDismiss, Modifier.testTag(Tags.ChatThemeSheet)) {
        Column(Modifier.padding(horizontal = SpaceTokens.XLarge).padding(bottom = SpaceTokens.XLarge)) {
            Text(t.chatTheme, style = MaterialTheme.typography.titleLarge)
            Note(t.chatThemeNote)
            Label(s.ui.accent)
            val accents = Accent.entries
            SwatchRow(
                accents.indices.toList(), accents.indexOfFirst { it.seed.toInt() == theme?.seed },
                color = { Color(accents[it].seed) }, name = { s.ui.accentName(accents[it]) },
                onSelect = { set((theme ?: ChatTheme()).copy(seed = accents[it].seed.toInt())) },
            )
            Label(t.wallpaper)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Small)) {
                for (p in listOf<WallpaperPattern?>(null) + WallpaperPattern.entries) {
                    FilterChip(
                        selected = theme?.wallpaper?.let { it.pattern == p } == true,
                        onClick = { set((theme ?: ChatTheme()).copy(wallpaper = ChatWallpaper(pattern = p))) },
                        label = { Text(t.wallpaperName(p)) },
                    )
                }
            }
            TextButton(onClick = { set(null); onDismiss() }, enabled = theme != null, modifier = Modifier.padding(top = SpaceTokens.Medium)) {
                Text(t.useAppTheme)
            }
        }
    }
}

/** The messages the settings may show: plain ones only, and none that a timer erases. */
internal fun sampleOf(messages: List<Message>): List<Message> =
    // the app does not know which message has a timer, so everything after a change of timer is left out.
    messages.takeWhile { it.kind != MessageKind.ExpiryChange }.filter { it.kind == MessageKind.Text && !it.text.isNullOrBlank() && it.lost == null }.takeLast(6)

/** The last message, and the last one of the other side before it. */
internal fun oneOfEach(messages: List<Message>): List<Message> = messages.lastOrNull()?.let { last -> listOfNotNull(messages.lastOrNull { it.fromMe != last.fromMe }, last) }.orEmpty()

/** One real message, by itself: its first line and its time. */
@Composable
internal fun OneMessage(m: Message) {
    val style = LocalChatStyle.current
    val dark = MaterialTheme.isDark
    // The time by the family's colour rule: a fainter ink of its own would fall under 4.5 to 1 on some colours.
    val sheet = remember(style, m.fromMe, dark) { if (m.fromMe) surfaceSheet(style.own, style.onOwn, dark) else surfaceSheet(style.other, style.onOther, dark) }
    Row(
        Modifier.clip(RoundedCornerShape(style.radius)).background(sheet.colour).heightIn(min = 42.dp).padding(horizontal = 14.dp, vertical = 6.dp).clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(m.text.orEmpty().lineSequence().first(), Modifier.weight(1f, fill = false), color = sheet.ink, style = familyType(15, 467), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(timeOfDay(m.sentAtMs), color = sheet.quiet, style = familyType(12, 550), maxLines = 1, softWrap = false)
    }
}

/**
 * The chat opened last, drawn by the chat's own parts: a picture of it. Nothing in it is reached, sent, read or
 * fetched; without any chat, our own name over an empty one.
 */
@Composable
internal fun ConversationSample(around: SettingsAround, modifier: Modifier) {
    val s = LocalStrings.current
    val last = around.last
    val contact = last?.contact ?: Contact(ContactId("me"), around.me.name, verified = false)
    val picture = if (last == null) around.me.picture else around.pictures[contact.id]
    val state = remember(last, contact) { Conversation(contact, sampleOf(last?.messages.orEmpty()), withheld = false, sending = false, members = last?.members.orEmpty()) }
    val nothing = remember { ConversationActions(null, {}, {}, {}) }
    val actions = remember(picture) { nothing.copy(picture = picture) }
    val dark = MaterialTheme.isDark
    val style = LocalChatStyle.current
    // Of the colour of the page it is on: one surface with the choices.
    val page = LocalSheet.current ?: pageSheet(contact, picture, null)
    val mine = remember(style, page, dark) { if (style.ownChosen) surfaceSheet(style.own, style.onOwn, dark) else page }
    val other = remember(style, dark) { surfaceSheet(style.other, style.onOther, dark) }
    val names: (MemberId?) -> String = { id -> state.members.firstOrNull { it.id == id }?.name ?: s.groups.someone }
    val talk = remember(state, mine, other, style, picture) {
        Talk(contact.group != null, contact.displayName, picture, names, state, actions, 0L, mine, other, style.layout == MessageLayout.Lines, style.radius, {}, {}, {}, { null }, {}, {}, quiet = true)
    }
    Box(modifier.clearAndSetSemantics {}.focusProperties { canFocus = false }) {
        Column(Modifier.fillMaxSize().clip(RoundedCornerShape(Round)).background(page.colour)) {
            ConversationHeader(state, actions, page, wide = false, bare = false, low = false)
            ChatBackground(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(Round)).background(MaterialTheme.colorScheme.surface)) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val width = maxWidth
                    val gap = 14.dp + LocalDensityStep.current
                    // On a phone, one message of each: a whole run would lose its first line under the header.
                    val few = maxHeight < 330.dp
                    val feed = remember(state, few) { feedOf(if (few) oneOfEach(state.messages) else state.messages, null, null, ::localDay).filterIsInstance<FeedItem.Run>() }
                    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().wrapContentHeight(Alignment.Bottom, unbounded = true).padding(bottom = 20.dp)) {
                        for (run in feed) RunView(run, talk, width, Modifier.padding(top = gap))
                    }
                }
            }
        }
        // Over it all: a touch meets this, and scrolls the page.
        Box(Modifier.matchParentSize().pointerInput(Unit) {})
    }
}
