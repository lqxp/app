package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.PlaceShots.clearnet
import com.getqxchat.ui.PlaceShots.lan
import com.getqxchat.ui.PlaceShots.maelys
import com.getqxchat.ui.PlaceShots.people
import com.getqxchat.ui.PlaceShots.phase
import com.getqxchat.ui.PlaceShots.yann
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.places
import com.getqxchat.ui.screens.Destination
import com.getqxchat.ui.screens.PeopleActions
import com.getqxchat.ui.screens.PeopleTags
import com.getqxchat.ui.screens.PersonPage
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.peopleNamed
import com.getqxchat.ui.screens.peopleOf
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The people: who is listed, found, and what one does with a friend. */
@OptIn(ExperimentalTestApi::class)
class PeopleTest {
    @Test
    fun theyAreInOrderWithoutTheGroupsAndFoundWithoutAccents() {
        val all = peopleOf(people + Contact(com.getqxchat.ui.core.ContactId("e"), "Éloi", verified = false))
        assertFalse(lan in all)
        assertEquals(listOf("Clearnet", "Éloi", "Gwenn Tanguy"), all.take(3).map { it.displayName })
        assertEquals(listOf(maelys.displayName), peopleNamed(all, " MAELYS le").map { it.displayName })
        assertEquals(all, peopleNamed(all, " "))
    }

    private fun ComposeUiTest.window(w: Int, contacts: List<Contact> = people) {
        setContent { QxTheme(dark = true, strings = French) { Surface(Modifier.size(w.dp, 900.dp)) { PlaceShots.App(phase(contacts)) } } }
        onNodeWithTag(Tags.nav(Destination.People)).performClick()
        waitForIdle()
    }

    @Test
    fun oneTouchedShowsBesideTheListAndASearchThatFindsNobodySaysSo() = runDesktopComposeUiTest(1440, 900) {
        window(1440)
        onAllNodesWithTag(PeopleTags.Row)[0].assertIsSelected()
        onAllNodesWithTag(PeopleTags.Row)[1].performClick()
        waitForIdle()
        onAllNodesWithTag(PeopleTags.Row)[1].assertIsSelected()
        onNodeWithTag(PeopleTags.Person).assertIsDisplayed()
        onNodeWithTag(PeopleTags.Search).performTextInput("zzz")
        onNodeWithText(French.places.nobodyNamed).assertIsDisplayed()
    }

    @Test
    fun aFriendIsWrittenToAndCalledABlockedOneOnlyWrittenTo() = runDesktopComposeUiTest(900, 900) {
        val done = mutableListOf<String>()
        var who by androidx.compose.runtime.mutableStateOf(clearnet)
        setContent { QxTheme(dark = true) { PersonPage(who, null, null, PeopleActions({ done += "message" }, { _, v -> done += if (v) "video" else "voice" }, {}), Modifier.size(900.dp), null) } }
        for (t in listOf(PeopleTags.Message, PeopleTags.Call, PeopleTags.Video)) onNodeWithTag(t).performClick()
        assertEquals(listOf("message", "voice", "video"), done)
        who = yann.copy(blocked = true)
        waitForIdle()
        onNodeWithTag(PeopleTags.Message).assertIsDisplayed()
        onNodeWithTag(PeopleTags.Call).assertDoesNotExist()
        onNodeWithTag(PeopleTags.Video).assertDoesNotExist()
    }
}
