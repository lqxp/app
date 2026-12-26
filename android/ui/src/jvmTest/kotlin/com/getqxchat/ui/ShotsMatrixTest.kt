package com.getqxchat.ui

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.longClick

import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.AttachmentShown
import com.getqxchat.ui.core.FileKind
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.core.RecordedVoice
import com.getqxchat.ui.core.VoicePlayer
import com.getqxchat.ui.core.VoiceRecorder
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.ForwardNeeds
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageInfo
import com.getqxchat.ui.core.RecipientInfo
import com.getqxchat.ui.core.SearchHit
import com.getqxchat.ui.core.Tick
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.forward.ForwardSheet
import com.getqxchat.ui.screens.forward.ForwardSheetContent
import com.getqxchat.ui.screens.markdown.MdTags
import com.getqxchat.ui.screens.messageactions.ActsTags
import com.getqxchat.ui.screens.receipts.MessageInfoContent
import com.getqxchat.ui.screens.search.SearchActions
import com.getqxchat.ui.screens.search.SearchChats
import com.getqxchat.ui.screens.search.SearchPage
import com.getqxchat.ui.screens.search.SearchModel
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import org.junit.Test

private const val T0 = 1_767_225_600_000L
private const val NOW = T0 + 150_000
private val ana = Contact(ContactId("a"), "Ana Morel", verified = true)
private val team = Contact(ContactId("g"), "Design team", verified = false, group = Group(5, null, removed = false, locked = false, slowModeSeconds = 0))
private val owner = team.copy(group = team.group!!.copy(ownRole = GroupRole.Owner))
private val chats = listOf(ana, team, Contact(ContactId("l"), "Léo Martin", verified = true), Contact(ContactId("s"), "Sofia Kowalska", verified = false), Contact(ContactId("m"), "Mallory", verified = false, blocked = true))
private val manyChats = (1..20).map { Contact(ContactId("c$it"), if (it % 5 == 0) "A very long conversation name that keeps going past the edge of the row $it" else "Person number $it", verified = it % 2 == 0) }

private fun mine(id: String, text: String, tick: Tick, at: Long = T0, md: Boolean = false, more: (Message) -> Message = { it }) =
    more(Message(MessageId(id), true, text, at, Delivery.Sending, tick = tick, markdown = md))
private fun theirs(id: String, text: String, at: Long = T0, md: Boolean = false, more: (Message) -> Message = { it }) =
    more(Message(MessageId(id), false, text, at, Delivery.Received, markdown = md))

private const val LONG = "This is a deliberately long message that goes on and on to show how the text wraps over several lines, with a veryveryveryverylongunbrokenwordthatcannotwrapatallbecauseithasnospaces inside it."

private data class Size(val name: String, val w: Int, val h: Int)
private val SIZES = listOf(Size("phone", 390, 844), Size("desktop", 1440, 900))

/** The owner's all-states matrix for the acts and md screens (names: app-<screen>-<state>-<size>-<theme>[-fr].png). */
@OptIn(ExperimentalTestApi::class)
class ShotsMatrixTest {
    private val out = System.getenv("QXP_SHOTS")?.let(::File)?.takeIf { it.isDirectory }
        ?: File(System.getProperty("user.dir"), "build/screenshots/matrix").apply { mkdirs() }

    /** Renders [content] at every size and theme, plus one French phone-light shot. */
    private fun shoot(screen: String, state: String, setup: ComposeUiTest.() -> Unit = {}, content: @Composable () -> Unit) {
        val combos = SIZES.flatMap { s -> listOf(false, true).map { s to it } }.map { Triple(it.first, it.second, false) } + Triple(SIZES[0], false, true)
        for ((size, dark, fr) in combos) runDesktopComposeUiTest(size.w, size.h) {
            setContent { A11yScale {
                QxTheme(dark = dark, strings = if (fr) Strings.forLanguage("fr") else English) {
                    Surface(Modifier.size(size.w.dp, size.h.dp)) { content() }
                }
            }}
            waitForIdle()
            setup()
            waitForIdle()
            val name = "app-$screen-$state-${size.name}-${if (dark) "dark" else "light"}${if (fr) "-fr" else ""}"
            assertAccessible(name)
            ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(out, "$name.png"))
        }
    }

    private fun chat(contact: Contact, messages: List<Message>, more: (Conversation) -> Conversation = { it }, actions: ConversationActions.() -> ConversationActions = { this }): @Composable () -> Unit = {
        ConversationScreen(
            more(Conversation(contact, messages, withheld = false, sending = false)),
            ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, now = { NOW }).actions(),
        )
    }

    private fun ComposeUiTest.actionsOf(text: String) {
        onAllNodesWithText(text, substring = true).onLast().performTouchInput { longClick() }
    }

    // ---- forward sheet ----
    @Test fun forwardSheet() {
        val ok = ForwardNeeds(file = false, thumbnail = false)
        shoot("forward-sheet", "populated") { ForwardSheetContent(ForwardSheet(MessageId("m"), chats, ok), {}, {}) }
        shoot("forward-sheet", "selected", { onNodeWithTag(ActsTags.forwardRow("a")).performClick(); onNodeWithTag(ActsTags.forwardRow("l")).performClick() }) { ForwardSheetContent(ForwardSheet(MessageId("m"), chats, ok), {}, {}) }
        shoot("forward-sheet", "many-long-names") { ForwardSheetContent(ForwardSheet(MessageId("m"), manyChats, ok), {}, {}) }
        shoot("forward-sheet", "max-eight-picked", { for (i in 1..8) { onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(ActsTags.forwardRow("c$i"))); onNodeWithTag(ActsTags.forwardRow("c$i")).performClick() } }) { ForwardSheetContent(ForwardSheet(MessageId("m"), manyChats, ok), {}, {}) }
        shoot("forward-sheet", "file-groups-disabled") { ForwardSheetContent(ForwardSheet(MessageId("m"), chats, ForwardNeeds(file = true, thumbnail = true)), {}, {}) }
        shoot("forward-sheet", "loading") { ForwardSheetContent(ForwardSheet(MessageId("m"), chats, needs = null), {}, {}) }
        shoot("forward-sheet", "refused") { ForwardSheetContent(ForwardSheet(MessageId("m"), chats, needs = null, refused = true), {}, {}) }
        shoot("forward-sheet", "send-error", { onNodeWithTag(ActsTags.forwardRow("a")).performClick() }) { ForwardSheetContent(ForwardSheet(MessageId("m"), chats, ok, problem = com.getqxchat.ui.state.Problem.Unexpected), {}, {}) }
        shoot("forward-sheet", "empty") { ForwardSheetContent(ForwardSheet(MessageId("m"), emptyList(), ok), {}, {}) }
    }

    @Test fun forwardedMark() {
        shoot("forwarded-mark", "populated", content = chat(ana, listOf(theirs("a", "See this", T0) { it.copy(forwarded = true) }, mine("b", "Thanks", Tick.Read, T0 + 60_000) { it.copy(forwarded = true) })))
        shoot("forwarded-mark", "long-text", content = chat(ana, listOf(theirs("a", LONG, T0) { it.copy(forwarded = true) })))
    }

    // ---- pins ----
    @Test fun pinnedBar() {
        val base = listOf(theirs("a", "First"), mine("b", "Second", Tick.Read, T0 + 1000))
        fun pins(n: Int, text: (Int) -> String) = { c: Conversation -> c.copy(pins = (1..n).map { theirs("p$it", text(it), T0 + it) { m -> m.copy(pinned = true) } }, canPin = true) }
        shoot("pinned-bar", "none", content = chat(ana, base))
        shoot("pinned-bar", "one", content = chat(ana, base, pins(1) { "Meet at six at the station" }))
        shoot("pinned-bar", "several", content = chat(ana, base, pins(3) { "Pinned message number $it" }))
        shoot("pinned-bar", "ten", content = chat(ana, base, pins(12) { "Pinned message number $it" }))
        shoot("pinned-bar", "long-text", content = chat(ana, base, pins(2) { LONG }))
    }

    @Test fun pinAction() {
        val msg = listOf(theirs("a", "hello there"))
        shoot("pin-action", "pin-offered", { actionsOf("hello there") }, chat(ana, msg, { it.copy(canPin = true) }))
        shoot("pin-action", "unpin-offered", { actionsOf("hello there") }, chat(ana, listOf(theirs("a", "hello there") { it.copy(pinned = true) }), { it.copy(canPin = true, pins = listOf(theirs("a", "hello there") { m -> m.copy(pinned = true) })) }))
        shoot("pin-action", "group-member-no-pin", { actionsOf("hello there") }, chat(team, msg, { it.copy(canPin = false) }))
        shoot("pin-action", "group-owner-pin", { actionsOf("hello there") }, chat(owner, msg, { it.copy(canPin = true) }))
    }

    // ---- ticks ----
    @Test fun ticks() {
        for (t in Tick.entries) shoot("ticks", t.name.lowercase(), content = chat(ana, listOf(theirs("a", "Are you coming?"), mine("b", "On my way", t, T0 + 60_000))))
        val ids = listOf(MemberId("x"), MemberId("y"), MemberId("z"))
        shoot("ticks", "group-seen-by", content = chat(team, listOf(mine("b", "Looks good", Tick.Read, T0) { it.copy(seenBy = ids) })))
    }

    @Test fun notSent() {
        val stuck = listOf(mine("a", "stuck message", Tick.Sending, T0), mine("b", "sent fine", Tick.Sent, T0 + 1))
        shoot("not-sent", "age-2min", content = chat(ana, stuck))
        shoot("not-sent", "try-now-menu", { actionsOf("stuck message") }, chat(ana, stuck))
        shoot("not-sent", "still-sending-fresh", content = chat(ana, listOf(mine("a", "just sent", Tick.Sending, NOW - 5_000))))
        shoot("not-sent", "long-text", content = chat(ana, listOf(mine("a", LONG, Tick.Sending, T0))))
    }

    // ---- message info ----
    @Test fun messageInfo() {
        fun r(delivered: Boolean, read: Boolean, m: String? = null) = RecipientInfo(m?.let(::MemberId), delivered, if (delivered) T0 + 60_000 else null, read, if (read) T0 + 120_000 else null)
        shoot("message-info", "sent-only") { MessageInfoContent(MessageInfo(MessageId("a"), Tick.Sent, T0, listOf(r(false, false))), { "" }, {}) }
        shoot("message-info", "delivered") { MessageInfoContent(MessageInfo(MessageId("a"), Tick.Delivered, T0, listOf(r(true, false))), { "" }, {}) }
        shoot("message-info", "read") { MessageInfoContent(MessageInfo(MessageId("a"), Tick.Read, T0, listOf(r(true, true))), { "" }, {}) }
        val many = (1..14).map { r(true, it % 3 != 0, "u$it") }
        shoot("message-info", "group-seen-by-many") { MessageInfoContent(MessageInfo(MessageId("a"), Tick.Read, T0, many), { if (it.raw == "u4") "A member with a very long display name that overflows the row" else "Member ${it.raw.drop(1)}" }, {}) }
    }

    @Test fun deleteForMe() {
        val two = listOf(theirs("a", "keep me"), theirs("b", "drop me"))
        shoot("delete-for-me", "undo-snackbar", { actionsOf("drop me"); onNodeWithTag(Tags.DeleteAction).performClick(); onNodeWithTag(ActsTags.deleteForMe).performClick() }, chat(ana, two, actions = { copy(deleteForMe = {}) }))
        shoot("delete-for-me", "menu", { actionsOf("drop me") }, chat(ana, two, actions = { copy(deleteForMe = {}) }))
        shoot("delete-for-me", "own-sending-forbidden", { actionsOf("still sending") }, chat(ana, listOf(mine("a", "still sending", Tick.Sending, NOW - 1000)), actions = { copy(deleteForMe = {}) }))
    }

    @Test fun voiceNotes() {
        fun recorderScreen(recorder: VoiceRecorder): @Composable () -> Unit = {
            CompositionLocalProvider(LocalPlatform provides PlatformFeatures(voiceRecorder = recorder)) {
                chat(ana, emptyList(), actions = { copy(sendVoice = {}) })()
            }
        }
        val recorder = object : VoiceRecorder {
            override suspend fun start(kbps: Int) = true
            override suspend fun stop() = RecordedVoice(List(100) { ByteArray(40) }, ByteArray(16) { (it * 16).toByte() })
            override fun cancel() = Unit
        }
        shoot("voice", "idle", content = recorderScreen(recorder))
        shoot("voice", "held", {
            onNodeWithTag(Tags.SendButton).performTouchInput { down(center) }
            mainClock.advanceTimeBy(1_000)
        }, recorderScreen(recorder))
        shoot("voice", "cancelling", {
            onNodeWithTag(Tags.SendButton).performTouchInput {
                down(center)
                moveBy(androidx.compose.ui.geometry.Offset(-120.dp.toPx(), 0f))
            }
        }, recorderScreen(recorder))
        shoot("voice", "locked", { onNodeWithTag(Tags.SendButton).performClick() }, recorderScreen(recorder))
        val refused = object : VoiceRecorder {
            override suspend fun start(kbps: Int) = false
            override suspend fun stop(): RecordedVoice? = null
            override fun cancel() = Unit
        }
        shoot("voice", "mic-refused", { onNodeWithTag(Tags.SendButton).performClick() }, recorderScreen(refused))
        val slip = object : VoiceRecorder {
            override suspend fun start(kbps: Int) = true
            override suspend fun stop() = RecordedVoice(emptyList(), ByteArray(1))
            override fun cancel() = Unit
        }
        shoot("voice", "too-short", {
            onNodeWithTag(Tags.SendButton).performTouchInput { down(center) }
            mainClock.advanceTimeBy(1_000)
            onNodeWithTag(Tags.SendButton).performTouchInput { up() }
        }, recorderScreen(slip))

        val voice = Message(
            MessageId("v"), false, null, T0, Delivery.Received,
            kind = MessageKind.Attachment(FileKind.Voice, 21_000, null, 7_000, waveform = ByteArray(16) { (it * 16).toByte() }),
        )
        val player = object : VoicePlayer {
            override suspend fun play(frames: List<ByteArray>, from: Int, speed: Float, progress: (Int) -> Unit): Unit = awaitCancellation()
        }
        val playback: @Composable () -> Unit = {
            CompositionLocalProvider(LocalPlatform provides PlatformFeatures(voicePlayer = player)) {
                chat(ana, listOf(voice), { it.copy(attachments = mapOf(voice.id to AttachmentShown.Voice(List(350) { ByteArray(40) }, 7_000))) })()
            }
        }
        shoot("voice", "playback", content = playback)
        shoot("voice", "playing", { onNodeWithTag(Tags.PlayVoice).performClick() }, playback)
    }

    // ---- markdown ----
    private fun md(text: String, mine: Boolean = false) = listOf(if (mine) mine("m", text, Tick.Read, T0, md = true) else theirs("m", text, T0, md = true))

    @Test fun markdown() {
        shoot("markdown", "bold-italic-strike", content = chat(ana, md("**bold**, _italic_, ~~strike~~ and **_both_**.")))
        shoot("markdown", "spoiler-hidden", content = chat(ana, md("The answer is ||forty-two|| ok")))
        shoot("markdown", "spoiler-revealed", { onNodeWithTag(MdTags.Spoiler, useUnmergedTree = true).performClick() }, chat(ana, md("The answer is ||forty-two|| ok")))
        shoot("markdown", "inline-code", content = chat(ana, md("Run `cargo build --release` then `ls`.")))
        shoot("markdown", "code-block-long", content = chat(ana, md("```rust\n" + (1..14).joinToString("\n") { "    let value_$it = compute(\"a long string argument that is wide enough to scroll sideways\", $it); // comment $it" } + "\nfn main() {\n    println!(\"hi\");\n}\n```")))
        shoot("markdown", "table-wide", content = chat(ana, md("| Item | Quantity | Unit price | Supplier | Delivery date | Notes |\n|:---|---:|---:|:---|:---|:---|\n| Tea | 2 | 3.50 | Harbour co-op | 12 Nov | fragile |\n| Milk | 12 | 0.90 | Dairy | 13 Nov | keep cold |")))
        shoot("markdown", "links-button", content = chat(ana, md("Read [the notes](https://example.org/notes?id=42) and https://example.org/plain first.")))
        shoot("markdown", "link-sheet", { onNodeWithText("the notes", useUnmergedTree = true).performClick() }, chat(ana, md("[the notes](https://example.org/notes?id=42)")))
        shoot("markdown", "link-sheet-lookalike", { onNodeWithText("https://good.example", useUnmergedTree = true).performClick() }, chat(ana, md("[https://good.example](https://evil.example/very/long/path?x=1&token=abcdefghijklmnopqrstuvwxyz0123456789)")))
        shoot("markdown", "image-as-link", content = chat(ana, md("![a cat](https://example.org/cat.png)")))
        shoot("markdown", "hostile-as-text", content = chat(ana, md("<script>alert(1)</script> <img src=x onerror=alert(1)> [click](javascript:alert(1)) [data](data:text/html,<b>x</b>)\n\n<iframe src=\"https://evil.example\"></iframe>")))
        shoot("markdown", "long-text", content = chat(ana, md("# Heading\n$LONG\n\n> quote $LONG\n\n- one\n- two\n  - deeper")))
        shoot("markdown", "own-message", content = chat(ana, md("**Mine** with `code` and ||secret||", mine = true)))
    }

    // ---- search ----
    private fun hit(i: Int, text: String, own: Boolean = i % 2 == 0) = SearchHit(if (i % 3 == 0) ContactId("a") else ContactId("g"), Message(MessageId("h$i"), own, text, T0 - i * 3_600_000L, Delivery.Confirmed))
    private fun model(query: String, run: suspend (String, ContactId?, Int, Int) -> List<SearchHit>) =
        SearchModel(CoroutineScope(Dispatchers.Unconfined), null, debounceMs = 0, run = run).also { it.setQuery(query) }

    private fun search(state: String, scoped: Boolean = false, query: String, run: suspend (String, ContactId?, Int, Int) -> List<SearchHit>) {
        // One model per shot: its state lives in the scene.
        val names = mapOf("a" to "Ana Morel", "g" to "Design team")
        shoot(if (scoped) "message-search" else "chats-search", state) { val people = names.map { (id, n) -> Contact(ContactId(id), n, verified = false) }; SearchPage(androidx.compose.runtime.remember { model(query, run) }, people.first().takeIf { scoped }, SearchChats(people), { if (it.message.fromMe) "You" else "Ana" }, SearchActions({}, {}, {}, {})) }
    }

    @Test fun messageSearch() {
        val few = listOf(hit(1, "We could meet at the Café near the station on Friday"), hit(2, "the cafe is closed on Friday, see you at home"), hit(3, LONG.replace("deliberately", "cafe")))
        val page = (1..30).map { hit(it, "Message $it about the cafe on Friday") }
        for (scoped in listOf(true, false)) {
            search("empty-query", scoped, "") { _, _, _, _ -> few }
            search("one-letter-hint", scoped, "c") { _, _, _, _ -> few }
            search("loading", scoped, "cafe") { _, _, _, _ -> awaitCancellation() }
            search("no-result", scoped, "zzzz") { _, _, _, _ -> emptyList() }
            search("results", scoped, "cafe") { _, _, _, _ -> few }
            search("many-with-more-button", scoped, "cafe") { _, _, _, _ -> page }
            search("failed-offline", scoped, "cafe") { _, _, _, _ -> error("offline") }
        }
    }
}
