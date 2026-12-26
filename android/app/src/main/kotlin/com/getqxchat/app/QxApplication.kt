package com.getqxchat.app

import android.app.Application
import android.hardware.biometrics.BiometricManager
import android.os.Build
import android.os.SystemClock
import com.getqxchat.core.Network
import com.getqxchat.core.QxpException
import com.getqxchat.core.checkProductionConfig
import com.getqxchat.ui.core.FileVault
import com.getqxchat.ui.core.KeyGuards
import com.getqxchat.ui.core.PerVaultGuard
import com.getqxchat.ui.core.ThemeFile
import com.getqxchat.ui.core.TorSwitchFile
import com.getqxchat.ui.core.VaultFailure
import com.getqxchat.ui.core.failure
import com.getqxchat.ui.state.AppModel
import com.getqxchat.ui.state.ModelHolder
import com.getqxchat.ui.state.Phase
import java.security.GeneralSecurityException
import java.security.ProviderException
import java.util.Base64
import javax.crypto.Cipher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Owns the state holder for the life of the process. While an account is
 * signed in, [DeliveryService] keeps the process in the foreground, so the
 * feed keeps running after the task is swiped away; signing out stops it.
 */
class QxApplication : Application() {
    /** The activity in front asks for a biometric, or for the screen lock too; null while none is. */
    @Volatile
    var authenticator: (suspend (cipher: Cipher, screenLockToo: Boolean) -> Cipher)? = null

    /** The activity in front asks for RECORD_AUDIO (a call's sound); null while none is. */
    @Volatile
    var askMic: (suspend () -> Boolean)? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val holder: ModelHolder<FileVault.Opened> by lazy {
        val config = assets.open("server-config.qxcf").use { it.readBytes() }
        // Tor by default, with Arti's state in the app's files. The switch
        // allows direct connections with the existing IP notice. Debug
        // builds may reach a local test server without TLS.
        val network = { tor: Boolean -> if (tor) Network.Tor(filesDir.resolve("arti").path) else Network.Direct }
        val vault = FileVault(filesDir.resolve("vault"), keyGuards(), SystemClock::elapsedRealtime)
        val themeFile = ThemeFile(filesDir.resolve("theme"))
        val torSwitch = TorSwitchFile(filesDir.resolve("tor-switch"))
        ModelHolder(scope) { modelScope ->
            AppModel(
                vault = vault,
                openCore = { it.openCore(config, network(torSwitch.read()), network) },
                useTor = torSwitch.read(),
                saveUseTor = torSwitch::write,
                scope = modelScope,
                configCheck = {
                    if (!BuildConfig.DEBUG) requireProductionConfig(config)
                    probeKeystore()
                },
                theme = themeFile.read(),
                saveTheme = themeFile::write,
                wallpaper = themeFile.wallpaperImage(),
                saveWallpaper = themeFile::saveWallpaperImage,
                // A release build has checked the production configuration in configCheck.
                signedRelease = { !BuildConfig.DEBUG },
                notify = { postMessage(this, it) },
                // The activity asks for the microphone when it is on screen; without it, no call sound.
                openCallAudio = { if (askMic?.invoke() != false) AndroidCallAudio.open(this) else null },
                askCallMic = { askMic?.invoke() ?: true },
            ).also(::followSignIn)
        }
    }

    // Signed in: the service holds the process; signed out: it goes.
    private fun followSignIn(model: AppModel<*>) {
        scope.launch {
            model.state.map { it is Phase.Chats }.distinctUntilChanged().collect { signedIn ->
                if (signedIn) DeliveryService.start(this@QxApplication) else DeliveryService.stop(this@QxApplication)
            }
        }
    }

    /** Set by [probeKeystore]. */
    @Volatile
    private var secureKeys = false

    /** Whether the Keystore's keys are in secure hardware, which a key made for this shows. Asked at each start, off the main thread. */
    private suspend fun probeKeystore() = withContext(Dispatchers.IO) {
        if (!secureKeys) secureKeys = try {
            KeystoreGuard(this@QxApplication, "qxp-vault-probe", KeyUse.Always, strongBox = false).location().secure
        } catch (_: GeneralSecurityException) {
            false
        } catch (_: ProviderException) {
            false
        }
    }

    /**
     * The passphrase key always exists. Biometrics need Android 11 (one
     * prompt per use) and an enrolled one; a new PIN needs secure hardware
     * ([probeKeystore]). The old keys only open vaults made
     * before this change.
     */
    private fun keyGuards(): KeyGuards {
        val prompts = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        suspend fun ask(cipher: Cipher, screenLockToo: Boolean) = authenticator?.invoke(cipher, screenLockToo) ?: throw VaultFailure.Cancelled
        return KeyGuards(
            device = KeystoreGuard(this, "qxp-vault-passphrase", KeyUse.Always),
            oldDevice = PerVaultGuard("qxp-vault-device") { KeystoreGuard(this, it, use = null) },
            user = PerVaultGuard("qxp-vault-user") { alias -> KeystoreGuard(this, alias, use = null) { ask(it, screenLockToo = true) } }.takeIf { prompts },
            biometric = KeystoreGuard(this, "qxp-vault-biometric", KeyUse.Biometric) { ask(it, screenLockToo = false) }.takeIf { prompts },
            pin = KeystorePinKey(this, "qxp-vault-pin"),
            // In the TEE: it is replaced at each wrong try, and StrongBox is slow at that.
            counter = KeystoreGuard(this, "qxp-vault-tries", KeyUse.Always, strongBox = false),
            pinReady = { secureKeys },
            biometricReady = {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && getSystemService(BiometricManager::class.java)
                    .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
            },
        )
    }

    private fun requireProductionConfig(config: ByteArray) {
        val key = BuildConfig.PRODUCTION_LOG_KEY.let { if (it.isEmpty()) ByteArray(0) else Base64.getDecoder().decode(it) }
        try {
            checkProductionConfig(config, key)
        } catch (e: QxpException) {
            throw failure(e)
        }
    }
}
