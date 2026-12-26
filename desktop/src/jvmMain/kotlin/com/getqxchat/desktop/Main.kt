package com.getqxchat.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.getqxchat.core.Network
import com.getqxchat.core.QxpException
import com.getqxchat.core.checkProductionConfig
import com.getqxchat.ui.QxChatApp
import com.getqxchat.ui.core.FileVault
import com.getqxchat.ui.core.KeyGuards
import com.getqxchat.ui.core.ThemeFile
import com.getqxchat.ui.core.TorSwitchFile
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.rememberWallpaper
import com.getqxchat.ui.state.AppModel
import com.getqxchat.ui.screens.PickedFile
import com.getqxchat.ui.state.shown
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.theme.QxTheme
import java.awt.Dimension
import java.io.File
import java.util.Base64
import javax.swing.SwingUtilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun resourcesDir(): File? = System.getProperty("compose.application.resources.dir")?.let(::File)

fun main() {
    // Packaged app: the library and the configuration sit in the resources directory.
    resourcesDir()?.let { System.setProperty("jna.library.path", it.path) }
    val config = (resourcesDir()?.resolve("spike-config.qxcf") ?: File(System.getProperty("qxp.spikeConfig"))).readBytes()
    val training = System.getProperty("compose.aot.training-run") == "true"
    val exitAfterChecks = System.getenv("QXP_SPIKE_EXIT") == "1" || training
    // The training run scrolls the conversation too, so its classes and profiles land in the archive.
    val benchSeconds = System.getenv("QXP_BENCH_SECONDS")?.toInt() ?: if (training) 3 else 0
    val benchSpeed = System.getenv("QXP_BENCH_PX_PER_S")?.toFloat() ?: 3000f

    // Before anything touches AWT: the scale is read once, when the toolkit starts.
    val bus = SessionBus.connect()
    val xwaylandScale = applyXwaylandScale(bus)
    val oneShot = exitAfterChecks || benchSeconds > 0
    val instance = if (oneShot) null else SingleInstance.acquire() ?: run {
        println("spike another instance is running; asked it to show its window")
        return
    }
    val soakConfig = System.getenv("QXP_SOAK_CONFIG")?.let { File(it).readBytes() }
    val soakIntervalMs = System.getenv("QXP_SOAK_INTERVAL_S")?.toLong()?.times(1000) ?: 60_000L

    application {
        // One-shot runs keep the small window their measurements were taken with.
        val windowState = if (oneShot) rememberWindowState(width = 640.dp, height = 480.dp) else rememberWindowState(width = 1280.dp, height = 800.dp)
        var visible by remember { mutableStateOf(true) }
        val show = { SwingUtilities.invokeLater { visible = true } }
        val quit = { SwingUtilities.invokeLater { exitApplication() } }
        val shell = remember {
            val notifier = bus?.let { Notifier(it, show) }
            val tray = bus?.let { StatusNotifier(it, "QxChat", "Open QxChat", "Quit", show, quit) }
            if (bus != null && !oneShot) {
                runCatching {
                    bus.start {
                        notifier?.subscribe()
                        tray?.export()
                    }
                }.onFailure { System.err.println("desktop integration unavailable: $it") }
            }
            instance?.listen(show)
            Shell(notifier, tray)
        }
        val soak = remember { soakConfig?.let { Soak(it, shell.notifier, soakIntervalMs) } }
        val appScope = rememberCoroutineScope()
        val model = remember {
            // The soak drives its own harness screen, not the app.
            if (oneShot || soakConfig != null) {
                null
            } else {
                // The keyring opens the vault without a passphrase; a passphrase vault stays
                // independent of it, so it still opens when the keyring is gone.
                val keyring = SecretServiceGuard.connect(bus)
                val guards = keyring?.let { KeyGuards(device = null, user = it, userMethod = UnlockMethod.Keyring) }
                val themeFile = ThemeFile(dataDir().resolve("theme"))
                val torSwitch = TorSwitchFile(dataDir().resolve("tor-switch"))
                AppModel(
                    FileVault(dataDir().resolve("vault"), guards), { it.openCore(config, network(torSwitch.read()), ::network) }, appScope,
                    useTor = torSwitch.read(), saveUseTor = torSwitch::write,
                    theme = themeFile.read(), saveTheme = themeFile::write,
                    wallpaper = themeFile.wallpaperImage(), saveWallpaper = themeFile::saveWallpaperImage,
                    signedRelease = { resourcesDir() != null && isProductionConfig(config) },
                    notify = { n ->
                        val (title, body) = n.shown(desktopStrings.account)
                        shell.notifier?.show(title, body, desktopStrings.account.open, n.silent)
                    },
                    openCallAudio = { withContext(Dispatchers.IO) { DesktopCallAudio.open() } },
                )
            }
        }
        val sendAttachments: (java.awt.datatransfer.Transferable) -> Unit = { t -> model?.sendFiles { withContext(Dispatchers.IO) { attachmentsOf(t) } } }
        val shortcuts = remember { model?.let(::Shortcuts) }
        // Closing hides the window while a tray icon can bring it back; otherwise it quits.
        Window(
            onCloseRequest = { if (shell.tray?.registered == true) visible = false else exitApplication() },
            visible = visible,
            title = "QxChat",
            state = windowState,
            onPreviewKeyEvent = { e -> (model != null && pasteAttachments(e, sendAttachments)) || shortcuts?.handle(e) ?: false },
        ) {
            LaunchedEffect(visible) { if (visible) window.toFront() }
            if (model != null && shortcuts != null) {
                window.minimumSize = Dimension(360, 560)
                DisposableEffect(window) { acceptDrops(window, sendAttachments); onDispose { } }
                val theme by model.theme.collectAsState()
                QxTheme(theme, wallpaperImage = rememberWallpaper(model)) {
                    CompositionLocalProvider(LocalPlatform provides DesktopFeatures.copy(pickImage = { pickImageFile(window) }, pickFile = { images -> pickAttachment(window, images) }, saveFile = { name, bytes -> saveNewFile(window, name, bytes) })) {
                        QxChatApp(model)
                        if (shortcuts.helpOpen) ShortcutsSheet(onClose = { shortcuts.helpOpen = false })
                    }
                }
                return@Window
            }
            var state by remember { mutableStateOf<CheckState>(CheckState.Running) }
            val scope = rememberCoroutineScope()
            var renderInfo by remember { mutableStateOf("") }
            var conversation by remember { mutableStateOf(false) }
            val listState = rememberLazyListState()
            // Room for a 240 Hz display with margin.
            val probe = remember { FrameProbe(benchSeconds * 400 + 1) }
            val messages = remember { if (benchSeconds > 0) sampleConversation(10_000) else emptyList() }

            suspend fun check() {
                state = CheckState.Running
                state = withContext(Dispatchers.IO) {
                    runCatching { runCoreChecks(config) }.fold({ CheckState.Done(it) }, { CheckState.Failed(it.toString()) })
                }
            }

            LaunchedEffect(Unit) {
                withFrameNanos { }
                withFrameNanos { }
                // Known only once the first frame is drawn: Skiko falls back to software on GPU failure.
                renderInfo = "render: ${window.renderApi}, scale: ${window.graphicsConfiguration.defaultTransform.scaleX}" +
                    ", xwayland scale: $xwaylandScale, uiScale: ${System.getProperty("sun.java2d.uiScale")}, window: ${window.width}x${window.height}"
                println("spike first-frame epoch-ms=${System.currentTimeMillis()} $renderInfo")
                check()
                val done = state
                println("spike checks epoch-ms=${System.currentTimeMillis()} $done")
                println("spike shell tray=${shell.tray?.registered} tray-failures=${shell.tray?.registerFailures?.get()} bus=${bus?.uniqueName}")
                if (soak != null) {
                    conversation = true
                    soak.run()
                }
                if (benchSeconds > 0) {
                    conversation = true
                    runScrollBench(listState, probe, benchSeconds, benchSpeed)
                }
                if (exitAfterChecks || benchSeconds > 0) exitApplication()
            }

            if (conversation) {
                MaterialTheme(darkColorScheme()) {
                    Surface {
                        Box {
                            ConversationScreen(soak?.shown ?: messages, listState)
                            // Drawn last and invalidated every frame, so its timestamp closes the frame's draw pass.
                            Box(Modifier.fillMaxSize().drawBehind { probe.frames.value; probe.drawn() })
                        }
                    }
                }
            } else {
                SpikeScreen(state, renderInfo, onRerun = { scope.launch { check() } })
            }
        }
    }
}

/** A physical keyboard, a pointer, screen capture through the desktop portal, and voice memos through libopus. */
val DesktopFeatures = PlatformFeatures(
    enterSends = true, screenShare = true, screenCapture = DesktopScreenCapture(),
    voiceRecorder = DesktopVoiceRecorder(), voicePlayer = DesktopVoicePlayer(),
)

/** The system file dialog for one picture; null when the user cancels or the file is too large or unreadable. */
suspend fun pickImageFile(owner: java.awt.Frame): ByteArray? {
    val file = withContext(Dispatchers.Main) {
        val dialog = java.awt.FileDialog(owner, "", java.awt.FileDialog.LOAD)
        dialog.setFilenameFilter { _, name -> name.substringAfterLast('.').lowercase() in setOf("png", "jpg", "jpeg", "webp") }
        dialog.isVisible = true
        dialog.files.firstOrNull()
    } ?: return null
    return withContext(Dispatchers.IO) {
        try {
            file.takeIf { it.length() <= ThemeFile.MAX_WALLPAPER }?.readBytes()
        } catch (_: java.io.IOException) {
            null
        }
    }
}

/** The system's file dialog; the file is read whole, refused past the core's 100 MB. */
suspend fun pickAttachment(owner: java.awt.Frame, images: Boolean): PickedFile? {
    val file = withContext(Dispatchers.Main) {
        val dialog = java.awt.FileDialog(owner, "", java.awt.FileDialog.LOAD)
        if (images) dialog.setFilenameFilter { _, name -> name.substringAfterLast('.').lowercase() in setOf("png", "jpg", "jpeg", "webp") }
        dialog.isVisible = true
        dialog.files.firstOrNull()
    } ?: return null
    return withContext(Dispatchers.IO) {
        try {
            if (file.length() > PickedFile.MAX_BYTES) return@withContext null
            val mime = java.nio.file.Files.probeContentType(file.toPath()) ?: "application/octet-stream"
            PickedFile(file.name, mime, file.readBytes())
        } catch (_: java.io.IOException) {
            null
        }
    }
}

/** The system's save dialog; null when the user cancels, false when the file could not be written. */
suspend fun saveNewFile(owner: java.awt.Frame, name: String, bytes: ByteArray): Boolean? {
    val file = withContext(Dispatchers.Main) {
        val dialog = java.awt.FileDialog(owner, "", java.awt.FileDialog.SAVE)
        dialog.file = name
        dialog.isVisible = true
        dialog.files.firstOrNull()
    } ?: return null
    return withContext(Dispatchers.IO) {
        try {
            file.writeBytes(bytes)
            true
        } catch (_: java.io.IOException) {
            false
        }
    }
}

/**
 * Whether [config] is signed by the production log key baked in at packaging time
 * (`-Pqxp.productionLogKey`); a build without the key is never a signed release.
 */
private fun isProductionConfig(config: ByteArray): Boolean {
    val key = System.getProperty("qxp.productionLogKey").orEmpty()
    if (key.isEmpty()) return false
    return try {
        checkProductionConfig(config, Base64.getDecoder().decode(key))
        true
    } catch (e: QxpException) {
        System.err.println("not a signed release: $e")
        false
    }
}

/** The vault and Arti's state and directory cache live under the user's data directory. */
private fun dataDir(): File {
    val base = System.getenv("XDG_DATA_HOME")?.let(::File) ?: File(System.getProperty("user.home"), ".local/share")
    return File(base, "qxchat")
}

/** Tor unless the user turned it off; Arti's directory is made only then. */
private fun network(tor: Boolean): Network =
    if (tor) Network.Tor(dataDir().resolve("tor").apply { mkdirs() }.path) else Network.Direct

/** The notifications speak the system's language, as the app does. */
private val desktopStrings by lazy { Strings.forLanguage(java.util.Locale.getDefault().language) }

private class Shell(val notifier: Notifier?, val tray: StatusNotifier?)
