package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.Poll
import com.getqxchat.ui.core.PollOption
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.PollCard
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Test

private val ana = MemberId("ana")
private val leo = MemberId("leo")
private val ben = MemberId("ben")
private val names: (MemberId) -> String = { mapOf(ana to "Ana Morel", leo to "Léo Martin", ben to "Ben Dubois")[it] ?: "?" }
private fun poll(own: Int = 0, closed: Boolean = false, multi: Boolean = false) = Poll(
    "Saturday?", listOf(PollOption("Crag", listOf(ana, leo, ben)), PollOption("Gym", listOf(ben))),
    multi = multi, closed = closed, voters = 3, ownChoices = own, canClose = true,
)

/** Poll variant A, as the owner chose it. */
@OptIn(ExperimentalTestApi::class)
class FifthPassTest {
    private val g = English.groups

    private fun ComposeUiTest.screen(content: @Composable () -> Unit) = setContent {
        QxTheme(dark = false, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { content() } }
    }

    @Test
    fun beforeVotingTheResultsStayHidden() = runComposeUiTest {
        screen { PollCard(poll(), names, {}, {}) }
        onNodeWithText("${g.chooseOne} · ${g.publicVotes}", useUnmergedTree = true).assertExists()
        onNodeWithText(g.voteToSee, substring = true, useUnmergedTree = true).assertExists()
        onNodeWithText("67%", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag(Tags.pollBar(0), useUnmergedTree = true).assertDoesNotExist()
        onNodeWithContentDescription("Ana Morel", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithText(g.closePoll, useUnmergedTree = true).assertExists()
    }

    @Test
    fun myVoteShowsTheResultsWithPillsFilledByTheirShare() = runComposeUiTest {
        screen { PollCard(poll(own = 1), names, {}, {}) }
        onNodeWithTag(Tags.pollOption(0), useUnmergedTree = true).assertIsSelected()
        onNodeWithTag(Tags.pollOption(1), useUnmergedTree = true).assertIsNotSelected()
        onNodeWithText("100%", useUnmergedTree = true).assertExists()
        onNodeWithText("33%", useUnmergedTree = true).assertExists()
        onNodeWithContentDescription("Ana Morel", useUnmergedTree = true).assertExists()
        val pill = onNodeWithTag(Tags.pollOption(1), useUnmergedTree = true).getBoundsInRoot()
        val fill = onNodeWithTag(Tags.pollBar(1), useUnmergedTree = true).getBoundsInRoot()
        // The coloured spine that holds the marks (56) runs on into the share of what is left.
        assertEquals(1f / 3, (fill.right - fill.left - 56.dp) / (pill.right - pill.left - 56.dp), 0.02f)
    }

    @Test
    fun aClosedPollShowsTheFinalResults() = runComposeUiTest {
        screen { PollCard(poll(closed = true), names, {}, {}) }
        onNodeWithText(g.pollClosed, useUnmergedTree = true).assertExists()
        onNodeWithText(g.finalResults, substring = true, useUnmergedTree = true).assertExists()
        onNodeWithText("100%", useUnmergedTree = true).assertExists()
        onNodeWithText(g.closePoll, useUnmergedTree = true).assertDoesNotExist()
    }
}
