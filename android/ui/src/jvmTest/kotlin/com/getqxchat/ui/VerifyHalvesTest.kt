package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.SafetyActions
import com.getqxchat.ui.screens.SafetyContent
import com.getqxchat.ui.screens.VerifyTags
import com.getqxchat.ui.screens.readsFirstHalf
import com.getqxchat.ui.state.SafetySheet
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Test

/** Each of the two reads four of the eight words, and both devices agree on which without a message. */
@OptIn(ExperimentalTestApi::class)
class VerifyHalvesTest {
    // The same values as the web client's test (ui/qr.test.ts). Version 1, then our key hash, then the friend's.
    private val oneThenTwo = "QXSN:AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgI"
    private val twoThenOne = "QXSN:AQICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE"
    private val lowThenHigh = "QXSN:AX9_f39_f39_f39_f39_f39_f39_f39_f39_f39_f39_gICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgIA"

    @Test
    fun theSmallerKeyReadsTheFirstFour() {
        assertEquals(true, readsFirstHalf(oneThenTwo))
        assertEquals(false, readsFirstHalf(twoThenOne))
        assertEquals("bytes are unsigned", true, readsFirstHalf(lowThenHigh))
        for (bad in listOf(null, "", "QXSN:k", "QXSN:", oneThenTwo.dropLast(4), "x$oneThenTwo")) assertEquals(bad, null, readsFirstHalf(bad))
    }

    @Test
    fun whatIReadIsWhatMyFriendSeesMeRead() {
        val words = listOf("harbor", "velvet", "tundra", "glimpse", "cobalt", "ripple", "meadow", "lantern")
        for ((code, mine) in listOf(oneThenTwo to words.take(4), twoThenOne to words.drop(4))) runComposeUiTest {
            setContent {
                QxTheme(dark = false, strings = English) {
                    Surface(Modifier.size(390.dp, 844.dp)) { SafetyContent(SafetySheet(ContactId("a"), "Ana", "1".repeat(60), code, words = words), SafetyActions({}, {})) }
                }
            }
            val mineNode = onNodeWithTag(VerifyTags.Mine)
            val theirs = onNodeWithTag(VerifyTags.Theirs)
            mineNode.assertTextContains("You read")
            theirs.assertTextContains("Ana reads")
            for (w in mine) mineNode.assertTextContains(w)
            for (w in words - mine.toSet()) theirs.assertTextContains(w)
        }
    }
}
