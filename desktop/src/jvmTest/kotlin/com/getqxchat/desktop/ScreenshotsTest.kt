@file:OptIn(ExperimentalComposeUiApi::class)

package com.getqxchat.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.getqxchat.ui.QxChatContent
import com.getqxchat.ui.core.Alarm
import com.getqxchat.ui.core.AlarmKind
import com.getqxchat.ui.core.InviteCode
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.ThemeChoice
import com.getqxchat.ui.core.Appearance
import com.getqxchat.ui.screens.AdaptiveHome
import com.getqxchat.ui.screens.Destination
import com.getqxchat.ui.screens.SettingsActions
import com.getqxchat.ui.screens.SettingsList
import com.getqxchat.ui.screens.SettingsSection
import com.getqxchat.ui.screens.SettingsSectionScreen
import com.getqxchat.ui.screens.WidthClass
import com.getqxchat.ui.state.CallLayout
import com.getqxchat.ui.state.CallMember
import com.getqxchat.ui.state.CallPanel
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.state.AppModel
import com.getqxchat.ui.state.CallKind
import com.getqxchat.ui.state.CallStage
import com.getqxchat.ui.state.CallState
import com.getqxchat.ui.state.CallTransport
import com.getqxchat.ui.state.Connection
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.InviteSheet
import com.getqxchat.ui.state.OnboardingMode
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.RecoveryStep
import com.getqxchat.ui.state.SafetySheet
import com.getqxchat.ui.state.SettingsState
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.QxTheme
import com.getqxchat.ui.theme.Contrast
import com.getqxchat.ui.core.BubbleStyle
import com.getqxchat.ui.core.ChatWallpaper
import com.getqxchat.ui.core.ColorRole
import com.getqxchat.ui.core.MessageLayout
import com.getqxchat.ui.core.WallpaperPattern
import com.getqxchat.ui.screens.ProfileActions
import com.getqxchat.ui.screens.DeleteAccountActions
import com.getqxchat.ui.screens.DeleteAccountContent
import com.getqxchat.ui.screens.GroupActions
import com.getqxchat.ui.screens.GroupPage
import com.getqxchat.ui.screens.NewGroupActions
import com.getqxchat.ui.screens.NewGroupPage
import com.getqxchat.ui.screens.PollComposerContent
import com.getqxchat.ui.screens.PairingActions
import com.getqxchat.ui.screens.PairingContent
import com.getqxchat.ui.state.PairingSheet
import com.getqxchat.ui.state.BackupState
import com.getqxchat.ui.state.DeleteAccountSheet
import com.getqxchat.ui.state.GroupSheet
import com.getqxchat.ui.state.NewGroupMode
import com.getqxchat.ui.state.NewGroupSheet
import com.getqxchat.ui.core.JoinRequest
import com.getqxchat.ui.core.LinkedDevice
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.screens.ProfileSheetContent
import com.getqxchat.ui.state.CheckupStep
import com.getqxchat.ui.state.ContactProfile
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.seconds
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.EncodedImageFormat
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Renders the shared screens off screen (Skia raster surface, no window) at
 * two desktop sizes in light and dark, and writes the PNGs to qxp.screensDir.
 */
/** Where the chat list ends in a wide window (rail and list pane), as AdaptiveHome lays them out at 1440 px. */
private val ListPaneEnd = 456.dp

class ScreenshotsTest {
    private val scope = CoroutineScope(Job())
    private val out = File(System.getProperty("qxp.screensDir") ?: "build/screens").apply { mkdirs() }

    @After
    fun stop() = scope.cancel()

    private val unreadable = mutableListOf<String>()

    // Only receives the clicks; the phase drawn is the one passed below.
    private val model = AppModel(OpenVault(), { SampleCore() }, scope)
    private val unsignedModel = AppModel(OpenVault(), { SampleCore() }, scope, signedRelease = { false })

    private val words = Secret.words((1..24).joinToString(" ") { "word$it" })

    private fun chats(open: Boolean = false, call: CallState? = null, group: Boolean = false) = Phase.Chats(
        me = "Grace",
        contacts = listOf(climbing) + sampleChats,
        previews = samplePreviews,
        connection = Connection.Online,
        splitView = false,
        alarms = emptyList(),
        open = when {
            group -> Conversation(
                climbing, sampleGroupThread, withheld = false, sending = false,
                polls = mapOf(MessageId("g3") to samplePoll), members = sampleMembers, attachments = sampleAttachments,
            )
            open -> Conversation(bob, sampleThread, withheld = false, sending = false)
            else -> null
        },
        invite = null,
        safety = null,
        problem = null,
        call = call,
    )

    private fun call(
        kind: CallKind, stage: CallStage, seconds: Int = 0, mic: Boolean = true, transport: CallTransport = CallTransport.Direct,
        camera: Boolean = kind == CallKind.Video, sharing: Boolean = false,
    ) = CallState(bob.id, bob.displayName, kind, stage, transport, micOn = mic, cameraOn = camera, elapsedSec = seconds, sharing = sharing)

    private val settings = SettingsState(
        login = "grace", identityKey = "221543766162011716104842590948", configNumber = 1,
        account = sampleAccountSettings, device = sampleDeviceSettings, appearance = Appearance(ThemeChoice.Dark),
        admin = sampleAdmin,
        backup = BackupState(enabled = true, lastVersion = 12),
        blocked = listOf(frank),
        devices = listOf(LinkedDevice("Laptop", 20_400, thisDevice = true, id = "this"), LinkedDevice("Desktop at home", 20_380, thisDevice = false, id = "desktop")),
        checkup = setOf(CheckupStep.RecoveryWords, CheckupStep.AppLock, CheckupStep.VerifyContact),
    )

    /** A customised look: any seed, a pattern wallpaper, own bubble colour, a role colour that fails and gets corrected. */
    private val custom = Appearance(
        seed = 0xFFB5651D.toInt(), wallpaper = ChatWallpaper(WallpaperPattern.Dots, dim = 0), amoled = true,
        bubbles = BubbleStyle(radius = 12, own = 0xFF0F766E.toInt()), overrides = mapOf(ColorRole.Tertiary to 0xFFF5D0E0.toInt()),
    )

    private val screens: List<Pair<String, Phase>> = listOf(
        "onboarding-signin" to Phase.Onboarding(OnboardingMode.SignIn, Work.Idle, null),
        "onboarding-create" to Phase.Onboarding(OnboardingMode.Create, Work.Idle, null),
        "onboarding-recover" to Phase.Onboarding(OnboardingMode.Recover, Work.Idle, null),
        "lock-screen" to Phase.Locked(UnlockMethod.Passphrase, Work.Idle, null),
        "recovery-words" to Phase.RecoverySetup(words, listOf(2, 11, 20), RecoveryStep.Write, Work.Idle, null),
        "recovery-check" to Phase.RecoverySetup(words, listOf(2, 11, 20), RecoveryStep.Confirm, Work.Idle, null),
        "chats-nothing-open" to chats(),
        "conversation" to chats(open = true),
        "safety-number" to chats(open = true).copy(safety = SafetySheet(bob.id, bob.displayName, SAFETY_DIGITS)),
        "settings" to chats(open = true).copy(settings = settings),
        "invite" to chats().copy(invite = InviteSheet(InviteCode("482 913 750", NOW + 600_000), Work.Idle, null)),
        "alarms" to chats(open = true).copy(alarms = listOf(Alarm(AlarmKind.ConfigRollback, null), Alarm(AlarmKind.BackupRollback, null))),
        "call-prejoin-video" to chats(open = true, call = call(CallKind.Video, CallStage.PreJoin)),
        "call-incoming-voice" to chats(open = true, call = call(CallKind.Voice, CallStage.Incoming)),
        "call-outgoing-voice" to chats(open = true, call = call(CallKind.Voice, CallStage.Outgoing)),
        "call-active-video" to chats(open = true, call = call(CallKind.Video, CallStage.Active, seconds = 754)),
        "call-active-video-camera-off" to chats(open = true, call = call(CallKind.Video, CallStage.Active, seconds = 754, camera = false)),
        "call-active-video-sharing" to chats(open = true, call = call(CallKind.Video, CallStage.Active, seconds = 754, sharing = true)),
        "call-active-voice-muted-tor" to chats(open = true, call = call(CallKind.Voice, CallStage.Active, 65, mic = false, transport = CallTransport.Tor)),
        "call-ended" to chats(open = true, call = call(CallKind.Video, CallStage.Ended, seconds = 754)),
        "call-group-gallery" to chats(open = true, call = groupCall()),
        "call-group-speaker" to chats(open = true, call = groupCall().copy(layout = CallLayout.Speaker)),
        "call-group-people" to chats(open = true, call = groupCall().copy(panel = CallPanel.People)),
        "call-pip" to chats(open = true, call = groupCall().copy(minimized = true)),
        "profile-contact" to chats(open = true).copy(profile = anaProfile),
        "profile-same-name" to chats(open = true).copy(profile = aliceProfile),
        "settings-checkup" to chats().copy(settings = settings.copy(checkup = setOf(CheckupStep.RecoveryWords, CheckupStep.AppLock, CheckupStep.VerifyContact))),
        "group-conversation" to chats(group = true),
        "safety-words" to chats(open = true).copy(
            safety = SafetySheet(bob.id, bob.displayName, SAFETY_DIGITS, words = listOf("orbit", "maple", "tunnel", "violet", "harbor", "cactus", "lemon", "anchor")),
        ),
    )

    private fun groupCall() = call(CallKind.Video, CallStage.Active, seconds = 1453).copy(
        name = "Design team",
        others = listOf(
            CallMember("Ana Morel", verified = true, speaking = true),
            CallMember("Ben Dubois", verified = false),
            CallMember("Léo Martin", verified = true, micOn = false, cameraOn = false),
            CallMember("Sofia Kowalska", verified = false, keyChanged = true, weakConnection = true),
            CallMember("Noah Weber", verified = false, micOn = false),
            CallMember("Ivan Petrov", verified = true),
            CallMember("Chloé Bernard", verified = false),
        ),
    )

    /** A settings section the app opens by a click; drawn here in the same two-pane layout. */
    @Composable
    private fun SettingsAt(section: SettingsSection, state: SettingsState = settings, actions: SettingsActions = SettingsActions({}, {}, {})) = AdaptiveHome(
        destination = Destination.Settings,
        navigate = {},
        newChat = {},
        list = { m, w -> SettingsList("Grace", "grace", section, {}, SettingsActions({}, {}, {}), m, checkup = state.checkup, admin = true, state = state, wide = w != WidthClass.Compact && w != WidthClass.Medium) },
        detail = { m, w -> SettingsSectionScreen(section, state, actions, back = if (w == WidthClass.Compact) ({}) else null, modifier = m, wide = w != WidthClass.Compact && w != WidthClass.Medium) },
        bare = true,
    )

    /** The phone profile sheet over the chat, as the app shows it (the sheet's own window is not in the capture). */
    @Composable
    private fun ProfileOverChat(p: ContactProfile) = SheetOverChat(chats(open = true)) { ProfileSheetContent(p, ProfileActions({}, {}, {}, {}, {}, {})) }

    /** A bottom sheet's content over the app, drawn in place of the sheet's own window. */
    @Composable
    private fun SheetOverChat(under: Phase, content: @Composable () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
        // Under the scrim, as under the app's modal sheet: not read out, not judged for contrast.
        Box(Modifier.clearAndSetSemantics {}) { QxChatContent(under, model) }
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)))
        // As QxSheet draws it: a bottom sheet on every width, at most 640 wide, over the content pane.
        val wide = maxWidth >= 600.dp
        Surface(
            Modifier.align(Alignment.BottomCenter).offset(x = if (wide) ListPaneEnd / 2 else 0.dp)
                .widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight(0.55f),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column {
                Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(32.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)))
                }
                content()
            }
        }
    }
    private fun shoot(name: String, width: Int, height: Int, dark: Boolean, look: Appearance = Appearance(), strings: com.getqxchat.ui.i18n.Strings = English, content: @Composable () -> Unit): File {
        val scene = ImageComposeScene(width, height, Density(1f)) {
            QxTheme(look, dark, Contrast.Standard, strings) {
                // A bare background, not a Surface: text must take its colour from the theme alone.
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                    CompositionLocalProvider(LocalPlatform provides DesktopFeatures, content = content)
                }
            }
        }
        try {
            // Springs settle well within a second.
            for (t in 0L..1_500L step 100L) scene.render(t * 1_000_000)
            val image = scene.render(2_000_000_000)
            val pixels = IntArray(width * height).also { image.toComposeImageBitmap().readPixels(it) }
            val shot = "$name-${width}x$height-${if (dark) "dark" else "light"}"
            for (f in ContrastCheck(width, height, pixels).check(scene.semanticsOwners)) unreadable += "$shot: $f"
            // No modal dialog anywhere: every transient surface is a bottom sheet.
            for (owner in scene.semanticsOwners) assertTrue("$shot opens a dialog", !hasDialog(owner.unmergedRootSemanticsNode))
            val png = checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes
            return File(out, "$name-${width}x$height-${if (dark) "dark" else "light"}.png").apply { writeBytes(png) }
        } finally {
            scene.close()
        }
    }

    // Compose marks a bottom sheet's modal layer as a dialog too; a layer
    // without the sheet's drag handle is a real dialog.
    private fun hasDialog(node: androidx.compose.ui.semantics.SemanticsNode): Boolean =
        (androidx.compose.ui.semantics.SemanticsProperties.IsDialog in node.config && !hasDragHandle(node)) || node.children.any(::hasDialog)

    private fun hasDragHandle(node: androidx.compose.ui.semantics.SemanticsNode): Boolean =
        node.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { null }.orEmpty().contains("Drag handle") ||
            node.children.any(::hasDragHandle)

    /** The stock-Arti Tor page and its relay sheet, in every supported language. */
    @Test
    fun rendersTheTorPageSecondStep() {
        kotlinx.coroutines.runBlocking { com.getqxchat.ui.screens.worldMap() }
        val files = mutableListOf<File>()
        val on = settings.copy(tree = settings.tree + ("NW02" to 1))
        val reader = com.getqxchat.ui.screens.TorReader({ sampleRelays }, { sampleCircuit }, refreshMs = null)
        val locales = listOf("en" to English, "fr" to French, "es" to com.getqxchat.ui.i18n.Spanish, "ru" to com.getqxchat.ui.i18n.Russian, "pl" to com.getqxchat.ui.i18n.Polish)
        for ((w, h) in listOf(1440 to 1500, 390 to 2000)) for (dark in listOf(false, true)) {
            val a = SettingsActions({}, {}, {}, tor = reader)
            for ((lang, strings) in locales) files += shoot("step2-page-$lang", w, h, dark, strings = strings) { SettingsAt(SettingsSection.Tor, on, a) }
            files += shoot("step2-page-off", w, h, dark) { SettingsAt(SettingsSection.Tor, settings.copy(tree = settings.tree + ("NW02" to 0)), a) }
        }
        for ((w, h) in listOf(1440 to 900, 390 to 844)) for (dark in listOf(false, true)) {
            for ((lang, strings) in locales) files += shoot("step2-sheet-relays-$lang", w, h, dark, strings = strings) {
                SheetOverChat(chats().copy(settings = on)) { com.getqxchat.ui.screens.TorSheetContent(com.getqxchat.ui.screens.TorSheet.Relays, sampleRelays) }
            }
        }
        assertTrue(files.all { it.length() > 0 })
        assertTrue("${unreadable.size} contrast failures, first ones:\n" + unreadable.take(30).joinToString("\n"), unreadable.isEmpty())
    }

    @Test
    fun rendersEveryScreenAtBothSizesInBothThemes() {
        kotlinx.coroutines.runBlocking { com.getqxchat.ui.screens.worldMap() }
        val files = mutableListOf<File>()
        val sizes = listOf(1440 to 900, 390 to 844)
        for ((name, phase) in screens) {
            for ((w, h) in sizes) for (dark in listOf(false, true)) files += shoot(name, w, h, dark) { QxChatContent(phase, model) }
        }
        for (section in SettingsSection.entries) {
            for ((w, h) in sizes) for (dark in listOf(false, true)) files += shoot("settings-${section.name.lowercase()}", w, h, dark) { SettingsAt(section) }
        }
        for ((w, h) in sizes) for (dark in listOf(false, true)) {
            files += shoot("appearance-custom", w, h, dark, custom) { SettingsAt(SettingsSection.Appearance, settings.copy(appearance = custom)) }
            files += shoot("conversation-custom", w, h, dark, custom) { QxChatContent(chats(open = true), model) }
            files += shoot("conversation-lines", w, h, dark, Appearance(bubbles = BubbleStyle(layout = MessageLayout.Lines))) { QxChatContent(chats(open = true), model) }
            files += shoot("admin", w, h, dark) { SettingsAt(SettingsSection.Admin) }
            // The Tor page with stock Arti: circuit on the map, no path overrides.
            val torOn = settings.copy(tree = settings.tree + ("NW02" to 1))
            val torActions = SettingsActions({}, {}, {}, tor = com.getqxchat.ui.screens.TorReader({ sampleRelays }, { sampleCircuit }, refreshMs = null))
            files += shoot("tor-page", w, h, dark) { SettingsAt(SettingsSection.Tor, torOn, torActions) }
            for (sheet in com.getqxchat.ui.screens.TorSheet.entries) files += shoot("tor-sheet-${sheet.name.lowercase()}", w, h, dark) {
                SheetOverChat(chats().copy(settings = torOn)) {
                    com.getqxchat.ui.screens.TorSheetContent(sheet, sampleRelays)
                }
            }
            // Every remaining Tor page state, including failures and French.
            fun tor(name: String, st: SettingsState, relays: suspend () -> List<com.getqxchat.ui.core.TorRelay> = { sampleRelays }, circuit: suspend () -> List<com.getqxchat.ui.core.TorRelay>? = { sampleCircuit }, strings: com.getqxchat.ui.i18n.Strings = English) {
                val a = SettingsActions({}, {}, {}, tor = com.getqxchat.ui.screens.TorReader(relays, circuit, refreshMs = null))
                files += shoot("tor-state-$name", w, h, dark, strings = strings) { SettingsAt(SettingsSection.Tor, st, a) }
            }
            val noTor = settings.copy(tree = settings.tree + ("NW02" to 0))
            tor("off", noTor)
            tor("connecting", torOn, circuit = { null })
            tor("circuit", torOn)
            tor("unknown-hop", torOn, circuit = { sampleCircuit.mapIndexed { i, r -> if (i == 1) r.copy(country = "") else r } })
            tor("relays-loading", torOn, relays = { kotlinx.coroutines.awaitCancellation() })
            tor("relays-loaded", torOn)
            tor("error", torOn, relays = { throw com.getqxchat.ui.core.CoreFailure.Unsupported }, circuit = { null })
            tor("fr", torOn, strings = French)
            files += shoot("tor-sheet-fr", w, h, dark, strings = French) {
                SheetOverChat(chats().copy(settings = torOn)) {
                    com.getqxchat.ui.screens.TorSheetContent(com.getqxchat.ui.screens.TorSheet.Relays, sampleRelays)
                }
            }
            files += shoot("admin-account-badges", w, h, dark) {
                SheetOverChat(chats().copy(settings = settings)) {
                    com.getqxchat.ui.screens.AccountBadgesContent(
                        com.getqxchat.ui.screens.AccountBadgesView(login = "ana", heldBy = "ana", held = listOf("artist"), pick = "vip"),
                        listOf("artist", "translator", "vip"), {}, {}, {}, {}, {},
                    )
                }
            }
            files += shoot("profile-sheet-half", 390, 844, dark) { ProfileOverChat(anaProfile) }
            val group = chats(group = true)
            val none = GroupActions({}, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})
            val sheet = GroupSheet(
                sampleMembers, listOf(JoinRequest("r1", "Chloé Bernard")), sampleGroupLog, link = "https://getqxchat.invalid/#group=k7Qd",
                policy = com.getqxchat.ui.state.GroupPolicy(locked = false, slowModeSeconds = 30, timer = com.getqxchat.ui.core.ExpiryTimer.Day1),
            )
            files += shoot("group-info", w, h, dark) { GroupPage(climbing, sheet, sampleChats, none, compact = w < 840) }
            files += shoot("group-new", w, h, dark) { NewGroupPage(NewGroupSheet(NewGroupMode.Create), NewGroupActions({}, {}, {})) }
            files += shoot("group-join-sent", w, h, dark) {
                NewGroupPage(NewGroupSheet(NewGroupMode.Join, joined = "Climbing club"), NewGroupActions({}, {}, {}))
            }
            files += shoot("poll-composer", w, h, dark) { SheetOverChat(group) { PollComposerContent({ _, _, _ -> }, {}) } }
            val qr = com.getqxchat.ui.core.QrMatrix(25, List(25 * 25) { (it * 7 + it / 25) % 3 == 0 })
            val pairing = PairingActions({}, {}, {}, {}, {})
            files += shoot("pairing-offer", w, h, dark) {
                SheetOverChat(chats().copy(settings = settings)) {
                    PairingContent(PairingSheet.Offer("QX-7F3K-PQ2M", qr, codes = listOf("4721", "0913", "5560")), pairing)
                }
            }
            files += shoot("pairing-join", w, h, dark) {
                SheetOverChat(chats().copy(settings = settings)) { PairingContent(PairingSheet.Join(shortCode = "0913"), pairing) }
            }
            files += shoot("delete-account", w, h, dark) {
                SheetOverChat(chats().copy(settings = settings)) { DeleteAccountContent(DeleteAccountSheet(), DeleteAccountActions({ it.close() }, {})) }
            }
        }
        for ((w, h) in sizes) for (dark in listOf(false, true)) {
            files += shoot("shortcuts", w, h, dark) { SheetOverChat(chats(open = true)) { ShortcutsContent({}, ShortcutsEn) } }
        }
        for (dark in listOf(false, true)) files += shoot("conversation-compact", 480, 800, dark) { QxChatContent(chats(open = true), model) }
        runBlocking { withTimeout(10.seconds) { unsignedModel.unsignedRelease.first { it } } }
        for (dark in listOf(false, true)) {
            files += shoot("unsigned-release-lock", 1024, 700, dark) { QxChatContent(Phase.Locked(UnlockMethod.Passphrase, Work.Idle, null), unsignedModel) }
            files += shoot("unsigned-release-chats", 1024, 700, dark) { QxChatContent(chats(open = true), unsignedModel) }
            files += shoot("lock-screen-keyring", 1024, 700, dark) {
                QxChatContent(Phase.CreateVault(listOf(UnlockMethod.Keyring, UnlockMethod.Passphrase), UnlockMethod.Keyring, Work.Idle, null), model)
            }
        }
        assertTrue(files.all { it.length() > 10_000 })
        File(out, "contrast.txt").writeText(unreadable.joinToString("\n"))
        assertTrue("${unreadable.size} contrast failures, first ones:\n" + unreadable.take(30).joinToString("\n"), unreadable.isEmpty())
        println("screenshots ${files.size} in ${out.absolutePath}")
    }
}
