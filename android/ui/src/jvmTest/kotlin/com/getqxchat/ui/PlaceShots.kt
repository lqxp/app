package com.getqxchat.ui

import kotlinx.coroutines.runBlocking
import com.getqxchat.ui.core.FileVault
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.Unlock
import com.getqxchat.core.Network
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.getqxchat.ui.core.CallLogEntry
import com.getqxchat.ui.core.StatusKind
import com.getqxchat.ui.state.AppModel
import com.getqxchat.ui.state.Connection
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.Phase
import java.nio.file.Files
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.Core
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.SearchHit
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxTheme
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO

// What the tests of the places (calls, people, group, search, emoji) share: the people of the approved
// drawings, with plain pictures of the same colours, and the camera. Pictures go to qxp.shots.
internal object PlaceShots {
    private val out = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/places").apply { mkdirs() }

    fun picture(colour: Int) = Picture(
        BufferedImage(96, 96, BufferedImage.TYPE_INT_ARGB).apply {
            val g = createGraphics()
            g.color = Color(colour); g.fillRect(0, 0, 96, 96)
            g.color = Color(colour).darker(); g.fillOval(24, 20, 48, 48); g.fillOval(8, 66, 80, 60)
            g.dispose()
        }.toComposeImageBitmap(),
    )

    fun person(id: String, name: String, verified: Boolean = false, group: Group? = null) = Contact(ContactId(id), name, verified = verified, group = group)
    val kisakay = person("kisakay", "kisakay", true)
    val clearnet = person("clearnet", "Clearnet", true)
    val ips = person("ips", "ips")
    val ihorizon = person("ihorizon", "iHorizon")
    val maelys = person("maelys", "Maëlys Le Gall")
    val gwenn = person("gwenn", "Gwenn Tanguy")
    val yann = person("yann", "Yann Le Bihan")
    val long = person("long", "Maëlys-Rozenn Le Gall de Kerhervé")
    val word = person("mot", "LeVraiKorriganDuFinistèreNord")
    val lan = person("lan", "LAN samedi", group = Group(5, null, false, false, 0))
    val office = person("bureau", "Bureau de l’association des parents d’élèves", group = Group(31, null, false, false, 0))
    val people = listOf(kisakay, clearnet, ips, ihorizon, maelys, gwenn, yann, long, word, lan, office)
    val pictures = mapOf(kisakay.id to picture(0x3a4560), clearnet.id to picture(0x2f5788), ips.id to picture(0x303030), ihorizon.id to picture(0xc43a78))

    private val config = File(requireNotNull(System.getProperty("qxp.testConfig")) { "run through Gradle" }).readBytes()

    private val vault = FileVault(Files.createTempDirectory("qxp-places").toFile().apply { deleteOnExit() }, null)
    /** Opened once for all the pictures: nothing here writes to it. */
    private val empty by lazy { runBlocking { vault.create(Unlock.WithPassphrase(Secret.of("pictures only, never kept"))).openCore(config, Network.Offline) } }

    /** The model of the last [App], for what a key or a page outside this state asks of it. */
    lateinit var model: AppModel<*>

    /** The whole app over a real, empty core: what it shows is [state], with [calls] as the history of this device. */
    @Composable
    fun App(state: Phase.Chats, calls: List<CallLogEntry> = emptyList(), hits: List<SearchHit> = emptyList(), saved: List<Message> = emptyList(), generation: Int = 0) {
        val scope = rememberCoroutineScope()
        val model = remember {
            val core = empty.let { core ->
                object : Core by core {
                    override suspend fun savedMessages() = saved
                    override suspend fun callLog() = calls
                    override suspend fun search(text: String, contact: ContactId?, limit: Int, offset: Int) = hits.filter { contact == null || it.contact == contact }.drop(offset).take(limit)
                }
            }
            AppModel(vault, { core }, scope).also { made ->
                // Opened beforehand: this state is shown without the start of the app.
                AppModel::class.java.getDeclaredField("core").apply { isAccessible = true }.set(made, core)
            }
        }
        this.model = model
        // The history is the core's; this one is empty.
        @Suppress("UNCHECKED_CAST")
        (AppModel::class.java.getDeclaredField("_callLog").apply { isAccessible = true }.get(model) as MutableStateFlow<List<CallLogEntry>>).value = calls
        // A new [generation] forgets what the screen remembered and keeps the model, as when Android builds the screen again.
        key(generation) { QxChatContent(state, model) }
    }

    fun phase(contacts: List<Contact> = people, open: Contact? = null, messages: List<Message> = emptyList()) = Phase.Chats(
        "Snayz", contacts, Connection.Online, false, emptyList(), open?.let { Conversation(it, messages, withheld = false, sending = false) }, null, null, null,
        hasChannel = true, pictures = pictures, myPicture = picture(0x2a5a80), myStatus = StatusKind.Online,
    )

    @OptIn(ExperimentalTestApi::class)
    fun shoot(
        name: String, w: Int, h: Int, dark: Boolean, strings: Strings = French, text: Float = 1f, platform: PlatformFeatures = PlatformFeatures(enterSends = w >= 840), check: Boolean = true,
        act: ComposeUiTest.() -> Unit = {}, content: @Composable () -> Unit,
    ) {
        val locale = Locale.getDefault()
        Locale.setDefault(if (strings === French) Locale.FRANCE else Locale.UK)
        try {
            val scale = 2f
            runDesktopComposeUiTest((w * scale).toInt(), (h * scale).toInt()) {
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(scale, text), LocalPlatform provides platform) {
                        QxTheme(dark = dark, strings = strings) { Surface(Modifier.size(w.dp, h.dp)) { content() } }
                    }
                }
                waitForIdle()
                act()
                waitForIdle()
                val full = "$name-${w}x$h-${if (dark) "sombre" else "clair"}${if (text != 1f) "-${(text * 100).toInt()}" else ""}"
                // A sheet is a root of its own over the page; either has the whole window.
                ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(out, "$full.png"))
                if (check) assertAccessible(full)
            }
        } finally {
            Locale.setDefault(locale)
        }
    }
}
