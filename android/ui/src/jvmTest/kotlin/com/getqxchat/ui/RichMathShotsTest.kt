package com.getqxchat.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertTrue
import org.junit.Test

private fun msg(n: Int, mine: Boolean, text: String) =
    Message(MessageId("r$n"), mine, text, 1_700_000_000_000L + 60_000L * n, if (mine) Delivery.Confirmed else Delivery.Received, markdown = true)

/** Every state of math and diagrams in a chat, as the owner's screenshot rule asks. */
private val STATES: Map<String, List<Message>> = mapOf(
    "math-drawn" to listOf(
        msg(1, false, "Euler \$e^{i\\pi} + 1 = 0\$ and the roots:\n\n\$\$\nx = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}\n\$\$"),
        msg(2, true, "\$\$\n\\int_0^\\infty e^{-x^2}\\,dx = \\frac{\\sqrt{\\pi}}{2}\n\$\$"),
        msg(3, false, "\$\$\n\\begin{pmatrix} a & b \\\\ c & d \\end{pmatrix}^{-1} = \\frac{1}{ad-bc}\\begin{pmatrix} d & -b \\\\ -c & a \\end{pmatrix}\n\$\$"),
    ),
    "math-long" to listOf(
        msg(1, false, "\$\$\n" + (1..30).joinToString(" + ") { "\\frac{x^{$it}}{$it!}" } + "\n\$\$"),
    ),
    "math-refused" to listOf(
        msg(1, false, "A link: \$\\href{https://evil.example}{click}\$"),
        msg(2, false, "\$\$\n\\def\\a{\\a\\a}\\a\n\$\$"),
        msg(3, false, "\$\$\n\\includegraphics{https://evil.example/a.png}\n\$\$"),
    ),
    "math-toomany" to listOf(
        msg(1, false, (1..45).joinToString("\n\n") { "\$\$\nx_{$it}\n\$\$" }),
    ),
    "diagram-drawn" to listOf(
        msg(1, false, "```mermaid\nflowchart TD\n  s[Message typed] --> e{Has math?}\n  e -->|yes| r((Drawn))\n  e -.->|no| t(Plain text)\n  r ==> d[Shown]\n  t --> d\n```"),
    ),
    "diagram-refused" to listOf(
        msg(1, false, "```mermaid\ngraph LR\nA-->B\nclick A \"https://evil.example\"\n```"),
        msg(2, false, "```mermaid\ngraph TD\n" + (1..60).joinToString("\n") { "n$it" } + "\n```"),
    ),
)

@OptIn(ExperimentalTestApi::class)
class RichMathShotsTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/android").apply { mkdirs() }

    private fun shoot(name: String, width: Int, height: Int, dark: Boolean, strings: Strings, messages: List<Message>, act: ComposeUiTest.() -> Unit = {}) =
        runSkikoComposeUiTest(Size(width.toFloat(), height.toFloat())) {
            setContent {
                QxTheme(dark = dark, strings = strings) {
                    Surface(Modifier.fillMaxSize()) {
                        ConversationScreen(Conversation(Contact(ContactId("b"), "Bob", verified = true), messages, withheld = false, sending = false), ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}))
                    }
                }
            }
            waitForIdle()
            act()
            waitForIdle()
            val image = onRoot().captureToImage().toAwtImage()
            assertTrue(name, image.width == width && image.height == height)
            ImageIO.write(image, "png", File(shots, "$name.png"))
        }

    private fun all(state: String, messages: List<Message>, act: ComposeUiTest.() -> Unit = {}) {
        for ((size, w, h) in listOf(Triple("phone", 390, 844), Triple("desktop", 1440, 900)))
            for (dark in listOf(false, true)) shoot("$state-$size-${if (dark) "dark" else "light"}-app", w, h, dark, English, messages, act)
        shoot("$state-phone-light-app-fr", 390, 844, false, French, messages, act)
    }

    @Test
    fun screenshotsOfEveryState() {
        for ((state, messages) in STATES) all(state, messages)
        // The source of a drawn formula, after a tap on "Source".
        all("math-source", STATES.getValue("math-drawn")) {
            val label = if (onAllNodesWithText(English.richMath.showSource).fetchSemanticsNodes().isNotEmpty()) English.richMath.showSource else French.richMath.showSource
            onAllNodesWithText(label).onFirst().performClick()
        }
    }
}
