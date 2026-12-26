package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.SearchHit
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.markdown.InlineMath
import com.getqxchat.ui.screens.markdown.LocalRichRenderers
import com.getqxchat.ui.screens.markdown.MarkdownView
import com.getqxchat.ui.screens.markdown.MdTags
import com.getqxchat.ui.screens.markdown.RichRenderers
import com.getqxchat.ui.screens.markdown.parseMarkdown
import com.getqxchat.ui.screens.search.SearchActions
import com.getqxchat.ui.screens.search.SearchChats
import com.getqxchat.ui.screens.search.SearchPage
import com.getqxchat.ui.screens.search.SearchModel
import com.getqxchat.ui.screens.search.SearchStatus
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Test

private val BOB = Contact(ContactId("b"), "Bob", verified = true)

private fun md(n: Int, mine: Boolean, text: String) =
    Message(MessageId("m$n"), mine, text, 1_700_000_000_000L + 60_000L * n, if (mine) Delivery.Confirmed else Delivery.Received, markdown = true)

private val SAMPLE = listOf(
    md(1, false, "# Plan\n**Bold**, _italic_, ~~strike~~ and `inline code`. Read [the notes](https://example.org/notes?id=42) first.\nThe answer is ||forty-two|| and the energy is \$E = mc^2\$."),
    md(2, true, "```rust\nfn main() {\n    let n = 42; // the answer\n    println!(\"{}\", \"hi\");\n}\n```"),
    md(3, false, "| Item | Qty |\n|:---|---:|\n| Tea | 2 |\n| Milk | 12 |\n\n- one\n- two\n  - deeper\n\n> a quote"),
)

/** The Markdown renderer and the message search sheet on screen. */
@OptIn(ExperimentalTestApi::class)
class MarkdownAppTest {
    private val shots = System.getenv("QXP_SHOTS")?.let(::File)?.takeIf { it.isDirectory }
        ?: File(System.getProperty("user.dir"), "build/screenshots/android").apply { mkdirs() }

    private fun ComposeUiTest.shot(name: String) {
        waitForIdle()
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(shots, "$name.png"))
    }

    private fun ComposeUiTest.open(messages: List<Message>, dark: Boolean = false, jumpTo: MessageId? = null, jumped: () -> Unit = {}) {
        val state = Conversation(BOB, messages, withheld = false, sending = false, jumpTo = jumpTo)
        setContent {
            QxTheme(dark = dark) {
                Surface(Modifier.size(390.dp, 900.dp)) { ConversationScreen(state, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, jumpDone = jumped)) }
            }
        }
        waitForIdle()
    }

    @Test
    fun aMarkdownMessageIsRenderedAndPlainTextStaysAsItWas() = runComposeUiTest {
        open(SAMPLE + Message(MessageId("p"), true, "5 * 3 * 2 and **not bold**", 1_700_000_900_000L, Delivery.Confirmed))
        onNodeWithText("Plan").assertIsDisplayed()
        onAllNodesWithText("5 * 3 * 2 and **not bold**").onFirst().assertExists()
        onAllNodesWithTag(MdTags.Code, useUnmergedTree = true).onFirst().assertExists()
        onAllNodesWithTag(MdTags.Table, useUnmergedTree = true).onFirst().assertExists()
        shot("md-markdown-app")
    }

    @Test
    fun theSameInDark() = runComposeUiTest {
        open(SAMPLE, dark = true)
        shot("md-markdown-app-dark")
    }

    private fun ComposeUiTest.view(text: String, uri: UriHandler? = null, rich: RichRenderers = RichRenderers()) {
        setContent {
            QxTheme(dark = false) {
                Surface(Modifier.size(390.dp, 600.dp)) {
                    CompositionLocalProvider(LocalRichRenderers provides rich, *(uri?.let { arrayOf(LocalUriHandler provides it) } ?: emptyArray())) {
                        MarkdownView(parseMarkdown(text), isMember = { it == "bob" })
                    }
                }
            }
        }
        waitForIdle()
    }

    @Test
    fun aSpoilerIsHiddenFromTheTextAndFromTheReaderUntilTapped() = runComposeUiTest {
        view("the answer is ||forty-two|| ok")
        onAllNodesWithText("forty-two", substring = true).let { assertEquals(0, it.fetchSemanticsNodes().size) }
        onNodeWithTag(MdTags.Spoiler).assertExists()
        val said = onNodeWithTag(MdTags.Spoiler).fetchSemanticsNode().config[SemanticsProperties.ContentDescription]
        assertEquals(listOf("the answer is Hidden text, tap to reveal ok"), said)
    }

    @Test
    fun aLinkShowsItsWholeAddressAndOpensOnlyOnTheExplicitAction() = runComposeUiTest {
        val opened = mutableListOf<String>()
        val url = "https://evil.example/very/long/path?x=1"
        view("[https://good.example]($url)", object : UriHandler { override fun openUri(uri: String) { opened += uri } })
        onNodeWithText("https://good.example").performClick()
        waitForIdle()
        assertEquals(emptyList<String>(), opened)
        onNodeWithText(url).assertExists()
        onNodeWithText("Link address").assertExists()
        onNodeWithTag(MdTags.OpenLink).performClick()
        waitForIdle()
        assertEquals(listOf(url), opened)
    }

    @Test
    fun mathIsShownAsCodeUntilTheMathLinePlugsIn() = runComposeUiTest {
        view("energy \$E = mc^2\$\n\n\$\$\nx^2\n\$\$")
        onAllNodesWithTag(MdTags.Code, useUnmergedTree = true).onFirst().assertExists()
        onNodeWithText("x^2").assertExists()
    }

    @Test
    fun theHookCanTakeOverMathBlocks() = runComposeUiTest {
        view("\$\$\nx^2\n\$\$", rich = RichRenderers(mathBlock = { androidx.compose.material3.Text("RENDERED:$it") }, mathInline = { InlineMath(androidx.compose.ui.unit.TextUnit.Unspecified, androidx.compose.ui.unit.TextUnit.Unspecified) {} }))
        onNodeWithText("RENDERED:x^2").assertExists()
    }

    @Test
    fun aSearchHitJumpsToTheMessageOnceItIsInTheList() = runComposeUiTest {
        var done = 0
        val list = (1..100).map { Message(MessageId("m$it"), false, "line %03d".format(it), 1_000L * it, Delivery.Received) }
        open(list, jumpTo = MessageId("m20"), jumped = { done++ })
        waitForIdle()
        assertEquals(1, done)
        onNodeWithText("line 020").assertIsDisplayed()
    }

    private fun ComposeUiTest.searchShot(dark: Boolean) {
        val hits = listOf(
            SearchHit(ContactId("b"), Message(MessageId("h1"), false, "We could meet at the Caf\u00e9 near the station on Friday", 1_700_000_000_000L, Delivery.Received)),
            SearchHit(ContactId("g"), Message(MessageId("h2"), true, "the cafe is closed on Friday, see you at home", 1_699_000_000_000L, Delivery.Confirmed)),
        )
        val model = SearchModel(CoroutineScope(Dispatchers.Unconfined), null, debounceMs = 0) { _, _, _, _ -> hits }
        model.setQuery("cafe friday")
        assertEquals(SearchStatus.Done, model.state.value.status)
        val names = mapOf("b" to "Bob", "g" to "Book club")
        setContent {
            QxTheme(dark = dark) {
                Surface(Modifier.size(390.dp, 844.dp)) { SearchPage(model, null, SearchChats(names.map { (id, n) -> Contact(ContactId(id), n, verified = false) }), { if (it.message.fromMe) "You" else "" }, SearchActions({}, {}, {}, {})) }
            }
        }
        waitForIdle()
        assertEquals(2, onAllNodesWithTag("search-hit").fetchSemanticsNodes().size)
        shot(if (dark) "md-search-app-dark" else "md-search-app")
    }

    @Test
    fun theSearchSheetShowsHitsWithTheWordsMarked() = runComposeUiTest { searchShot(dark = false) }

    @Test
    fun theSearchSheetInDark() = runComposeUiTest { searchShot(dark = true) }
}
