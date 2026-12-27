@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.getqxchat.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import com.getqxchat.ui.screens.ChatList
import com.getqxchat.ui.screens.ChatsActions
import com.getqxchat.ui.screens.PileActions
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.InviteSheet
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Test

/** U8: with friends already, "new chat" still offers every way of the empty page, and a pasted link is taken as it is. */
class InviteWaysTest {
    @Test
    fun withAFriendTheFourWaysOfTheEmptyPageAreThere() {
        val state = PlaceShots.phase(listOf(PlaceShots.clearnet)).copy(invite = InviteSheet(null, Work.Idle, null))
        for (dark in listOf(true, false)) for ((w, h) in listOf(390 to 844, 1440 to 900)) {
            PlaceShots.shoot("inviter", w, h, dark, act = {
                for (way in listOf("Mine", "Share", "Link", "Code")) onNodeWithTag(Tags.PileSheet + way).assertIsDisplayed()
                onNodeWithTag(Tags.NewGroup).assertIsDisplayed()
                onNodeWithTag(Tags.PileSheet + "Link").performClick()
                waitForIdle()
                onNodeWithTag(Tags.LinkField).assertIsDisplayed()
            }) { PlaceShots.App(state) }
        }
    }

    @Test
    fun aLinkPastedWhereTheShortCodeGoesIsTakenAsItIs() = runComposeUiTest {
        val link = "https://qxchat.example/#/join?invite=aB3x_9"
        val taken = mutableListOf<String>()
        val pile = PileActions(useLink = { taken += "link $it" }, useCode = { taken += "code $it" })
        setContent { QxTheme(dark = false) { ChatList(PlaceShots.phase(emptyList()), ChatsActions({}, {}, {}, { _, _ -> }, pile = pile)) } }
        onNodeWithTag(Tags.PileSheet + "Code").performClick()
        onNodeWithTag(Tags.CodeField).performTextInput(link)
        onNodeWithTag(Tags.CodeField).assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(link)))
        onNodeWithTag(Tags.Submit).performClick()
        waitForIdle()
        assertEquals(listOf("link $link"), taken)
    }
}
