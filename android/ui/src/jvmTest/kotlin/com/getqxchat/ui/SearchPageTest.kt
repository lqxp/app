package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.PlaceShots.clearnet
import com.getqxchat.ui.PlaceShots.ihorizon
import com.getqxchat.ui.PlaceShots.lan
import com.getqxchat.ui.PlaceShots.long
import com.getqxchat.ui.PlaceShots.office
import com.getqxchat.ui.PlaceShots.people
import com.getqxchat.ui.PlaceShots.phase
import com.getqxchat.ui.PlaceShots.shoot
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.SearchHit
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.search.SearchTags
import com.getqxchat.ui.screens.search.chatsNamed
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The search as a page: the names, the messages, the way from one hit to the next. */
@OptIn(ExperimentalTestApi::class)
class SearchPageTest {
    private val now = System.currentTimeMillis()
    private fun hit(id: String, c: Contact, text: String, days: Double, mine: Boolean = false, who: String? = null) =
        SearchHit(c.id, Message(MessageId(id), mine, text, now - (days * 86_400_000).toLong(), Delivery.Received, senderName = who))

    private val hits = listOf(
        hit("1", lan, "Bon, on la fait quand cette LAN ?", 0.01, who = "ips"),
        hit("2", clearnet, "c’est quoi ton adresse pour la LAN ?", 1.0, mine = true),
        hit("3", clearnet, "j’ai changé d’adresse mail, la LAN aussi", 30.0),
        hit("4", clearnet, "la LAN c’est avec ou sans dodo ?", 31.0),
        hit("5", ihorizon, "la LAN c’est avec ou sans dodo ? je dois prévenir mes parents et trouver un duvet, et puis il me faut un écran", 60.0),
        hit("6", office, "LAN de l’association", 90.0, who = "Maëlys-Rozenn Le Gall de Kerhervé"),
    )
    private val messages = hits.filter { it.contact == clearnet.id }.map { it.message }.reversed()

    private fun ComposeUiTest.type(text: String) {
        onNodeWithTag(SearchTags.Field).performTextInput(text)
        mainClock.advanceTimeBy(400)
        waitForIdle()
    }

    private fun ComposeUiTest.everywhere(text: String? = "lan") {
        PlaceShots.model.requestSearch()
        waitForIdle()
        if (text != null) type(text)
    }

    /** Within one chat: its face is touched. */
    private fun ComposeUiTest.inChat(text: String? = "lan") {
        everywhere(null)
        onAllNodesWithTag(SearchTags.Face)[people.indexOf(clearnet)].performClick()
        waitForIdle()
        if (text != null) type(text)
    }

    private fun ComposeUiTest.hits() = onAllNodesWithTag(SearchTags.Hit).fetchSemanticsNodes().size

    @Test
    fun aNameIsFoundByTheStartOfOneOfItsWords() {
        assertEquals(listOf(lan), chatsNamed(people, "lan"))
        assertEquals(listOf(long), chatsNamed(people, "rozenn"))
        assertTrue(chatsNamed(people, "l").isEmpty())
        assertTrue(chatsNamed(people, "learnet").isEmpty())
    }

    @Test
    fun onAPhoneOneGoesFromHitToHitInTheChat() = runDesktopComposeUiTest(390, 844) {
        setContent { QxTheme(dark = true, strings = French) { Surface(Modifier.size(390.dp, 844.dp)) { PlaceShots.App(phase(open = clearnet, messages = messages), hits = hits) } } }
        inChat()
        assertEquals(3, hits())
        onAllNodesWithTag(SearchTags.Hit)[0].performClick()
        waitForIdle()
        onNodeWithTag(SearchTags.Page).assertDoesNotExist()
        onNodeWithTag(Tags.MessageField).assertDoesNotExist()
        onNodeWithText("1 sur 3").assertIsDisplayed()
        onNodeWithTag(SearchTags.Newer).assertIsNotEnabled()
        repeat(2) { onNodeWithTag(SearchTags.Older).performClick(); waitForIdle() }
        onNodeWithText("3 sur 3").assertIsDisplayed()
        onNodeWithTag(SearchTags.Older).assertIsNotEnabled()
        onNodeWithTag(SearchTags.Newer).assertIsEnabled().performClick()
        onNodeWithText("2 sur 3").assertIsDisplayed()
        // The cross gives the field back, in the same chat.
        onNodeWithTag(SearchTags.Bar).assertIsDisplayed()
        onNode(androidx.compose.ui.test.hasContentDescription(French.md.searchClose)).performClick()
        waitForIdle()
        onNodeWithTag(Tags.MessageField).assertIsDisplayed()
    }

    @Test
    fun theChatsPieceGoesAndTheWordsStay() = runDesktopComposeUiTest(390, 844) {
        setContent { QxTheme(dark = true, strings = French) { Surface(Modifier.size(390.dp, 844.dp)) { PlaceShots.App(phase(open = clearnet, messages = messages), hits = hits) } } }
        inChat()
        assertEquals(3, hits())
        onNodeWithTag(SearchTags.Piece).performClick()
        mainClock.advanceTimeBy(400)
        waitForIdle()
        onNodeWithTag(SearchTags.Piece).assertDoesNotExist()
        onNodeWithText("lan").assertIsDisplayed()
        assertEquals(1, onAllNodesWithTag(SearchTags.Name).fetchSemanticsNodes().size)
        assertTrue(hits() > 3)
    }

    @Test
    fun onAComputerTheArrowsReadOneHitAfterTheOther() = runDesktopComposeUiTest(1440, 900) {
        setContent { QxTheme(dark = true, strings = French) { Surface(Modifier.size(1440.dp, 900.dp)) { PlaceShots.App(phase(open = clearnet, messages = messages), hits = hits) } } }
        everywhere()
        onNodeWithTag(Tags.MessageField).assertIsDisplayed()
        onNodeWithTag(SearchTags.Field).performKeyInput { pressKey(Key.DirectionDown); pressKey(Key.DirectionDown) }
        waitForIdle()
        onAllNodesWithTag(SearchTags.Hit)[1].assertIsSelected()
        onNodeWithTag(SearchTags.Field).performKeyInput { pressKey(Key.DirectionUp) }
        waitForIdle()
        onAllNodesWithTag(SearchTags.Hit)[0].assertIsSelected()
        // Escape empties the field, then ends the search.
        onNodeWithTag(SearchTags.Field).performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertEquals(0, hits())
        onNodeWithTag(SearchTags.Field).performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNodeWithTag(SearchTags.Page).assertDoesNotExist()
        onNodeWithTag(Tags.ChatRows).assertIsDisplayed()
    }

    @Test
    fun pictures() {
        val app: @androidx.compose.runtime.Composable (Boolean) -> Unit = { chat -> PlaceShots.App(if (chat) phase(open = clearnet, messages = messages) else phase(), hits = hits) }
        for (dark in listOf(true, false)) {
            shoot("recherche-depart", 390, 844, dark, act = { everywhere(null) }) { app(false) }
            shoot("recherche-tout", 390, 844, dark, act = { everywhere() }) { app(false) }
            shoot("recherche-discussion", 390, 844, dark, act = { inChat() }) { app(true) }
            shoot("recherche-suivant", 390, 844, dark, act = { inChat(); onAllNodesWithTag(SearchTags.Hit)[1].performClick() }) { app(true) }
            shoot("recherche-tout", 1440, 900, dark, act = { everywhere(); onAllNodesWithTag(SearchTags.Hit)[1].performClick() }) { app(true) }
        }
        shoot("recherche-depart", 1440, 900, true, act = { everywhere(null) }) { app(true) }
        shoot("recherche-rien", 390, 844, true, act = { everywhere() }) { PlaceShots.App(phase(listOf(clearnet))) }
        shoot("recherche-tout", 390, 844, true, text = 2f, act = { everywhere() }) { app(false) }
        shoot("recherche-depart", 390, 844, true, text = 2f, act = { everywhere(null) }) { app(false) }
        shoot("recherche-discussion", 320, 640, true, text = 2f, act = { inChat() }) { app(true) }
        shoot("recherche-suivant", 320, 640, true, text = 2f, act = { inChat(); onAllNodesWithTag(SearchTags.Hit)[0].performClick() }) { app(true) }
        shoot("recherche-tout", 320, 640, true, act = { everywhere() }) { app(false) }
    }
}
