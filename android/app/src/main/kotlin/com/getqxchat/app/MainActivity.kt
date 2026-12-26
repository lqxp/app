package com.getqxchat.app

import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.content.FileProvider
import androidx.lifecycle.LifecycleDestroyedException
import androidx.lifecycle.withResumed
import com.getqxchat.ui.QxChatApp
import com.getqxchat.ui.core.ThemeFile
import com.getqxchat.ui.core.VaultFailure
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.rememberWallpaper
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.PickedFile
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.theme.QxTheme
import com.getqxchat.ui.theme.isDark
import javax.crypto.Cipher
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Conversations stay out of the recent-apps thumbnail even where
        // FLAG_SECURE is off (on until the vault says otherwise).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)
        val app = application as QxApplication
        app.authenticator = ::authenticate
        app.askMic = ::askMic
        openInvitation(intent)
        setContent {
            val model = app.holder.model
            val theme by model.theme.collectAsState()
            val privacy by model.screenPrivacy.collectAsState()
            LaunchedEffect(privacy) {
                blockAll = privacy.blockScreenshots
                applySecure()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!privacy.hideInRecents)
            }
            // The page's own colour lies behind the system's bars, and their signs are read on it: by the app's theme, not the phone's.
            val dark = theme.theme.isDark()
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.BLACK)
                enableEdgeToEdge(style, style)
            }
            val phase by model.state.collectAsState()
            // Asked once somebody can write to this account, never at start.
            val reachable = (phase as? Phase.Chats)?.contacts?.isNotEmpty() == true
            LaunchedEffect(reachable) { if (reachable) askNotifications() }
            val conf = LocalConfiguration.current
            val hardKeyboard = conf.keyboard == Configuration.KEYBOARD_QWERTY && conf.hardKeyboardHidden == Configuration.HARDKEYBOARDHIDDEN_NO
            QxTheme(theme, wallpaperImage = rememberWallpaper(model)) {
                val features = PlatformFeatures(
                    enterSends = hardKeyboard,
                    wallpaperColors = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                    pickImage = ::pickImage,
                    pickFile = ::pickFile,
                    saveFile = ::saveFile,
                    takePhoto = ::takePhoto,
                    voiceRecorder = recorder,
                    voicePlayer = if (voiceSupported()) OpusPlayer() else null,
                    screenPrivacy = true,
                    screenShare = true,
                    screenCapture = screenCapture,
                    shareText = { text ->
                        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
                    },
                    micAllowed = { checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED },
                    openAppSettings = { startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) },
                    onlyFingerprint = packageManager.run {
                        hasSystemFeature(PackageManager.FEATURE_FINGERPRINT) && !hasSystemFeature(PackageManager.FEATURE_FACE) && !hasSystemFeature(PackageManager.FEATURE_IRIS)
                    },
                )
                CompositionLocalProvider(LocalPlatform provides features) {
                    IncognitoKeyboard(privacy.incognitoKeyboard) { QxChatApp(model, secureWindow = ::secureWindow) }
                }
            }
        }
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    /** Android 13 asks once; refused, the app still receives, it only shows no notification. */
    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openInvitation(intent)
    }

    /** Hands an invitation link to the model and drops it here; one replayed from the recent apps is old. */
    private fun openInvitation(intent: Intent) {
        val link = intent.takeIf { it.action == Intent.ACTION_VIEW }?.dataString ?: return
        intent.data = null
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) (application as QxApplication).holder.model.invite(link)
    }

    /** A picker or the camera app in front is not the user leaving: no automatic lock for it. */
    private var awayForResult = false

    override fun onStart() {
        super.onStart()
        awayForResult = false
        (application as QxApplication).holder.model.appShown(SystemClock.elapsedRealtime())
    }

    override fun onStop() {
        // elapsedRealtime keeps counting in deep sleep, unlike the coroutine clock.
        if (!awayForResult && !isChangingConfigurations) (application as QxApplication).holder.model.appHidden(SystemClock.elapsedRealtime())
        super.onStop()
    }

    override fun onDestroy() {
        val app = application as QxApplication
        if (app.authenticator == ::authenticate) app.authenticator = null
        if (app.askMic == ::askMic) app.askMic = null
        super.onDestroy()
    }

    /** Registered with the activity: its consent dialog answers through a result launcher. */
    private val screenCapture = AndroidScreenCapture(this)

    /** Android 10 and later; null before, where the platform has no Opus encoder. */
    private val recorder by lazy { if (voiceSupported()) OpusRecorder(::askMic) else null }

    private var micAnswer: ((Boolean) -> Unit)? = null
    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micAnswer?.invoke(granted)
        micAnswer = null
    }

    /** RECORD_AUDIO, asked when the user first taps the mic. */
    private suspend fun askMic(): Boolean {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) return true
        return suspendCancellableCoroutine { cont ->
            micAnswer = { cont.resume(it) }
            micPermission.launch(android.Manifest.permission.RECORD_AUDIO)
        }
    }

    private var document: ((Uri?) -> Unit)? = null
    private val documents = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        document?.invoke(uri)
        document = null
    }

    /** The Storage Access Framework's picker: no storage permission, only the file the user chose. */
    private suspend fun pickFile(images: Boolean): PickedFile? {
        val uri = suspendCancellableCoroutine<Uri?> { cont ->
            document = { cont.resume(it) }
            awayForResult = true
            documents.launch(if (images) arrayOf("image/*") else arrayOf("*/*"))
        } ?: return null
        return withContext(Dispatchers.IO) {
            val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: "file"
            val mime = contentResolver.getType(uri) ?: "application/octet-stream"
            // One byte over the limit tells a file too large apart from one that fits.
            val bytes = contentResolver.openInputStream(uri)?.use { it.readNBytes(PickedFile.MAX_BYTES + 1) }
            bytes?.takeIf { it.size <= PickedFile.MAX_BYTES }?.let { PickedFile(name, mime, it) }
        }
    }

    private var created: ((Uri?) -> Unit)? = null
    private val newDocuments = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        created?.invoke(uri)
        created = null
    }

    /** Writes a new file where the user chooses, through the Storage Access Framework. */
    private suspend fun saveFile(name: String, bytes: ByteArray): Boolean? {
        val uri = suspendCancellableCoroutine<Uri?> { cont ->
            created = { cont.resume(it) }
            awayForResult = true
            newDocuments.launch(name)
        } ?: return null
        return withContext(Dispatchers.IO) {
            try {
                contentResolver.openOutputStream(uri)?.use { it.write(bytes) } != null
            } catch (_: java.io.IOException) {
                false
            }
        }
    }

    private var shot: ((Boolean) -> Unit)? = null
    private val camera = registerForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        shot?.invoke(taken)
        shot = null
    }

    /**
     * The camera app writes into a file of our cache that only it is lent
     * (through a FileProvider URI), which is read and deleted at once.
     */
    private suspend fun takePhoto(): ByteArray? {
        val dir = cacheDir.resolve("camera").apply { mkdirs() }
        val file = dir.resolve("photo.jpg")
        val uri = FileProvider.getUriForFile(this, "$packageName.camera", file)
        val taken = suspendCancellableCoroutine { cont ->
            shot = { cont.resume(it) }
            awayForResult = true
            camera.launch(uri)
        }
        return withContext(Dispatchers.IO) {
            try {
                if (taken && file.length() in 1..PickedFile.MAX_BYTES.toLong()) file.readBytes() else null
            } finally {
                file.delete()
            }
        }
    }

    private var picked: ((ByteArray?) -> Unit)? = null
    private val pictures = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val bytes = uri?.let { u ->
            contentResolver.openInputStream(u)?.use { input ->
                // One byte over the limit tells a too-large picture apart from one that fits.
                input.readNBytes(ThemeFile.MAX_WALLPAPER + 1).takeIf { it.size <= ThemeFile.MAX_WALLPAPER }
            }
        }
        picked?.invoke(bytes)
        picked = null
    }

    /** The system picker for one image; null when the user backs out or the picture is too large. */
    private suspend fun pickImage(): ByteArray? = suspendCancellableCoroutine { cont ->
        picked = { cont.resume(it) }
        awayForResult = true
        pictures.launch("image/*")
    }

    /** Every screen kept out of screenshots, not only those with a secret. */
    private var blockAll = true
    private var secretShown = false

    private fun secureWindow(secure: Boolean) {
        secretShown = secure
        applySecure()
    }

    private fun applySecure() {
        if (secretShown || blockAll) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    /** The system's prompt for [cipher]: a fingerprint or face, and the screen lock where [screenLockToo] (old vaults). */
    internal suspend fun authenticate(cipher: Cipher, screenLockToo: Boolean): Cipher {
        // Neither key exists below Android 11 (QxApplication.keyGuards).
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) throw VaultFailure.KeyLost
        // Asked at once by the lock screen, which may be drawn while the app is still behind: the system refuses the prompt there.
        try {
            lifecycle.withResumed {}
        } catch (_: LifecycleDestroyedException) {
            throw VaultFailure.Cancelled
        }
        return suspendCancellableCoroutine { done ->
            val cancel = CancellationSignal()
            done.invokeOnCancellation { cancel.cancel() }
            val strings = Strings.forLanguage(resources.configuration.locales[0].language)
            val prompt = BiometricPrompt.Builder(this).setTitle(strings.unlockPrompt).run {
                if (screenLockToo) {
                    setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
                } else {
                    setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG)
                    // Its listener is called instead of onAuthenticationError.
                    setNegativeButton(strings.home.cancel, mainExecutor) { _, _ ->
                        awayForResult = false
                        if (done.isActive) done.resumeWithException(VaultFailure.Cancelled)
                    }
                }
                build()
            }
            prompt.authenticate(
                BiometricPrompt.CryptoObject(cipher),
                cancel,
                mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        val authorised = result.cryptoObject?.cipher
                        if (authorised != null) done.resume(authorised) else done.resumeWithException(VaultFailure.Unreadable)
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (done.isActive) done.resumeWithException(VaultFailure.Cancelled)
                    }
                },
            )
        }
    }
}
