package com.getqxchat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.onNodeWithText
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.search.FoundMark
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.screens.dateLabel
import com.getqxchat.ui.screens.rowClick
import com.getqxchat.ui.screens.search.foundRanges
import com.getqxchat.ui.theme.QxTheme
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import com.getqxchat.ui.core.SearchHit
import com.getqxchat.ui.screens.search.SearchActions
import com.getqxchat.ui.screens.search.SearchChats
import com.getqxchat.ui.screens.search.SearchPage
import com.getqxchat.ui.screens.search.SearchModel
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** Rules that both lines of pages share. */
@OptIn(ExperimentalTestApi::class)
class JoinedPagesTest {
    @Test
    fun aDateOfThisYearShowsNoYear() {
        val year = LocalDate.now().year
        fun at(y: Int) = LocalDate.of(y, 3, 5).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 43_200_000
        assertFalse(dateLabel(at(year)), "$year" in dateLabel(at(year)))
        assertTrue(dateLabel(at(year - 2)), "${year - 2}" in dateLabel(at(year - 2)))
    }

    @Test
    fun theWordsAreFoundAtAWordsStart() = assertEquals(listOf(0..4, 13..17), foundRanges("Power strip, powerful, empower", "power"))

    @Test
    fun theChosenRowKeepsThePagesColourUnderThePointer() {
        for (chosen in listOf(true, false)) runComposeUiTest {
            setContent {
                QxTheme(dark = true) {
                    Surface { Box(Modifier.size(80.dp).background(Color(0xff00504a)).rowClick(chosen, Color.White) {}.testTag("row")) }
                }
            }
            fun middle() = onNodeWithTag("row").captureToImage().toPixelMap().let { it[it.width / 2, it.height / 2] }
            val rest = middle()
            onNodeWithTag("row").performMouseInput { moveTo(center) }
            waitForIdle()
            if (chosen) assertEquals(rest, middle()) else assertNotEquals("the pointer is not seen at all: the test proves nothing", rest, middle())
        }
    }

    @Test
    fun theWordsAHitWasFoundByAreMarkedInTheOpenChat() = runComposeUiTest {
        fun said(id: String, text: String) = Message(MessageId(id), false, text, 1_767_225_600_000, Delivery.Received)
        val chat = Conversation(Contact(ContactId("b"), "Clearnet", verified = true), listOf(said("m1", "one more power strip"), said("m2", "the power is back")), withheld = false, sending = false)
        val actions = ConversationActions(back = {}, send = {}, verify = {}, dismissWithheld = {}, marked = MessageId("m1") to "power")
        setContent { QxTheme(dark = true, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { ConversationScreen(chat, actions) } } }
        fun marks(text: String) = onNodeWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text]
            .flatMap { t -> t.getStringAnnotations(FoundMark, 0, t.length).map { it.start to it.end } }
        assertEquals(listOf(9 to 14), marks("one more power strip"))
        assertEquals(emptyList<Pair<Int, Int>>(), marks("the power is back"))
    }

    /** The mark in the open chat and in the search results, side by side for the eyes; no check. */
    @Test
    fun picturesOfTheMarks() {
        val out = System.getenv("QXP_SHOTS")?.let(::File) ?: return
        val text = "We could meet near the station and bring one more power strip for the laptops"
        val message = Message(MessageId("m1"), false, text, 1_767_225_600_000, Delivery.Received)
        val chat = Conversation(Contact(ContactId("b"), "Clearnet", verified = true), listOf(message), withheld = false, sending = false)
        val search = SearchModel(CoroutineScope(Dispatchers.Unconfined), null, debounceMs = 0) { _, _, _, _ -> listOf(SearchHit(ContactId("b"), message)) }
        search.setQuery("power")
        for (dark in listOf(true, false)) for (open in listOf(true, false)) runComposeUiTest {
            setContent {
                QxTheme(dark = dark, strings = English) {
                    Surface(Modifier.size(390.dp, 500.dp)) {
                        if (open) ConversationScreen(chat, ConversationActions(back = {}, send = {}, verify = {}, dismissWithheld = {}, marked = MessageId("m1") to "power"))
                        else SearchPage(search, null, SearchChats(listOf(chat.contact)), { "" }, SearchActions({}, {}, {}, {}))
                    }
                }
            }
            waitForIdle()
            out.mkdirs()
            ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(out, "mark-${if (open) "chat" else "search"}-${if (dark) "dark" else "light"}.png"))
        }
    }
}
