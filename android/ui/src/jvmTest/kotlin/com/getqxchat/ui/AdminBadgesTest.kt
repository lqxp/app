package com.getqxchat.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.AdminActions
import com.getqxchat.ui.screens.AdminSection
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Test

/** Badges granted and revoked from the admin section, against a fake admin listener. */
@OptIn(ExperimentalTestApi::class)
class AdminBadgesTest {
    private val calls = mutableListOf<String>()
    private val held = mutableMapOf("ana" to mutableSetOf<String>())
    private var grantable by mutableStateOf<List<String>?>(null)
    private val actions = AdminActions(
        connect = { url, key ->
            val text = key.withBytes { it.decodeToString() }
            key.close()
            if (text != "b3BlcmF0b3I=") throw CoreFailure.AuthFailed
            calls += "connect $url"
            grantable = listOf("artist", "vip")
        },
        accountBadges = { held[it]?.sorted() ?: throw CoreFailure.NotFound },
        grant = { login, badge -> calls += "grant $login $badge"; held.getValue(login) += badge },
        revoke = { login, badge -> calls += "revoke $login $badge"; held.getValue(login) -= badge },
    )

    private fun content() = @androidx.compose.runtime.Composable {
        QxTheme(dark = false, strings = English) { Surface(Modifier.size(600.dp, 1000.dp)) { Column { AdminSection(null, grantable, actions) } } }
    }

    @Test
    fun aWrongKeyIsRefusedInline() = runComposeUiTest {
        setContent(content())
        onNodeWithTag(Tags.AdminKey).performTextInput("d3Jvbmc=")
        onNodeWithTag(Tags.AdminConnect).performClick()
        onNodeWithTag(Tags.AdminError).assertExists()
        onNodeWithText("Refused: wrong credentials or expired session.").assertExists()
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun anOperatorConnectsGrantsThenRevokes() = runComposeUiTest {
        setContent(content())
        onNodeWithTag(Tags.AdminKey).performTextInput("b3BlcmF0b3I=")
        onNodeWithTag(Tags.AdminConnect).performClick()
        waitForIdle()
        onNodeWithTag(Tags.AccountBadges).performClick()
        onNodeWithTag(Tags.AdminLogin).performTextInput("nobody")
        onNodeWithTag(Tags.AdminLookUp).performClick()
        onNodeWithText("Not found (expired or already used).").assertExists()

        onNodeWithTag(Tags.AdminLogin).performTextReplacement("ana")
        onNodeWithTag(Tags.AdminLookUp).performClick()
        onNodeWithText("No badge yet.").assertExists()
        onNodeWithTag(Tags.AdminGrant).assertIsNotEnabled()
        onNodeWithTag(Tags.adminBadge("artist")).performClick()
        onNodeWithTag(Tags.AdminGrant).performClick()
        onNodeWithTag(Tags.adminRevoke("artist")).assertExists()
        onNodeWithTag(Tags.adminBadge("artist")).assertDoesNotExist()

        onNodeWithTag(Tags.adminRevoke("artist")).performClick()
        onNodeWithText("No badge yet.").assertExists()
        assertEquals(listOf("connect http://127.0.0.1:8092", "grant ana artist", "revoke ana artist"), calls)
    }
}
