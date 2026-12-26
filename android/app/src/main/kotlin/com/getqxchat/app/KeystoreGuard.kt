package com.getqxchat.app

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import com.getqxchat.ui.core.KeyGuard
import com.getqxchat.ui.core.PinKey
import com.getqxchat.ui.core.VaultFailure
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec

private const val KEYSTORE = "AndroidKeyStore"
private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val IV_LEN = 12
private const val TAG_BITS = 128

/** Where a key-store key lives, as the Keystore reports it. */
enum class KeyLocation { StrongBox, TrustedEnvironment, Software, Unknown }

/** What must be true when the key is used. */
enum class KeyUse {
    /** Nothing: the passphrase slot, which must survive a removed screen lock. */
    Always,
    /**
     * The device is unlocked. Only from Android 15 on: from 12 to 14 the
     * system deletes such a key with the screen lock, cannot make one
     * without a screen lock, and does not free it after a weak face unlock.
     */
    Unlocked,
    /** A strong biometric, once per use. A new one enrolled, or none left, destroys the key. */
    Biometric,
}

/**
 * An AES-256-GCM key in the Android Keystore that wraps vault secrets
 * (`iv(12) ‖ ciphertext`). The key is generated in StrongBox when the
 * device has one, in the TEE otherwise, and never leaves it.
 *
 * [authenticate] shows the system prompt for the cipher and returns it once
 * authorised: [KeyUse.Biometric] and the old screen lock key need it.
 *
 * [use] is null for the two keys of vaults made before this change, which all had
 * the same names: they only open, are never made or replaced, and go only with their vault.
 */
class KeystoreGuard(
    private val context: Context,
    private val alias: String,
    private val use: KeyUse?,
    /** StrongBox where there is one: slower to make a key in. */
    private val strongBox: Boolean = true,
    private val authenticate: (suspend (Cipher) -> Cipher)? = null,
) : KeyGuard {
    override suspend fun wrap(secret: ByteArray): ByteArray = keystore {
        if (use == null) throw VaultFailure.Unreadable
        // Never the key that is there: one not given back just now would be lost, and an old count would still open.
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, generate()) }
        val ready = authenticate?.invoke(cipher) ?: cipher
        ready.iv + ready.doFinal(secret)
    }

    override suspend fun unwrap(wrapped: ByteArray): ByteArray = keystore {
        if (wrapped.size <= IV_LEN) throw VaultFailure.Unreadable
        val key = storedKey(alias) ?: throw VaultFailure.KeyLost
        val cipher = Cipher.getInstance(TRANSFORMATION)
        try {
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, wrapped, 0, IV_LEN))
        } catch (_: KeyPermanentlyInvalidatedException) {
            throw VaultFailure.KeyLost
        }
        val ready = authenticate?.invoke(cipher) ?: cipher
        ready.doFinal(wrapped, IV_LEN, wrapped.size - IV_LEN)
    }

    /** Makes the key, and says where the device holds it. */
    fun location(): KeyLocation = locationOf(generate())

    override suspend fun forget(wrapped: ByteArray) {
        forgetKey(alias)
    }

    override fun forVault(vault: String): KeystoreGuard = KeystoreGuard(context, "$alias-$vault", use, strongBox, authenticate)

    private fun generate(): SecretKey = generateKey(context, KeyProperties.KEY_ALGORITHM_AES, strongBox) {
        val use = use ?: throw VaultFailure.KeyLost
        KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .require(use)
    }
}

/**
 * The HMAC-SHA256 key every PIN tried must go through ([PinKey]).
 */
class KeystorePinKey(private val context: Context, private val alias: String) : PinKey {
    override suspend fun make(): Unit = keystore {
        val key = generateKey(context, KeyProperties.KEY_ALGORITHM_HMAC_SHA256, strongBox = true) {
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN).require(KeyUse.Unlocked)
        }
        if (!locationOf(key).secure) {
            forgetKey(alias)
            throw VaultFailure.NoSecureHardware
        }
    }

    override suspend fun mac(input: ByteArray): ByteArray = keystore {
        val key = storedKey(alias) ?: throw VaultFailure.KeyLost
        Mac.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256).run {
            init(key)
            doFinal(input)
        }
    }

    override suspend fun forget() = forgetKey(alias)

    override fun named(name: String): KeystorePinKey = KeystorePinKey(context, "$alias-$name")
}

/** Out of reach of the Android system itself. */
val KeyLocation.secure get() = this == KeyLocation.StrongBox || this == KeyLocation.TrustedEnvironment

/**
 * Keystore errors become vault failures: a changed wrap fails its GCM tag,
 * anything else is the Keystore not giving its key, perhaps only now.
 */
private inline fun <T> keystore(block: () -> T): T = try {
    block()
} catch (_: AEADBadTagException) {
    throw VaultFailure.Unreadable
} catch (_: GeneralSecurityException) {
    throw VaultFailure.KeyLost
} catch (_: ProviderException) {
    // The Keystore service refused or failed (it throws unchecked).
    throw VaultFailure.KeyLost
}

private fun locationOf(key: SecretKey): KeyLocation {
    val info = SecretKeyFactory.getInstance(key.algorithm, KEYSTORE).getKeySpec(key, KeyInfo::class.java) as KeyInfo
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        when (info.securityLevel) {
            KeyProperties.SECURITY_LEVEL_STRONGBOX -> KeyLocation.StrongBox
            KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> KeyLocation.TrustedEnvironment
            KeyProperties.SECURITY_LEVEL_SOFTWARE -> KeyLocation.Software
            else -> KeyLocation.Unknown
        }
    } else {
        @Suppress("DEPRECATION")
        if (info.isInsideSecureHardware) KeyLocation.TrustedEnvironment else KeyLocation.Software
    }
}

private fun keyStore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

private fun storedKey(alias: String): SecretKey? = try {
    keyStore().getKey(alias, null) as SecretKey?
} catch (_: UnrecoverableKeyException) {
    null
}

/** A key left behind would still open an old copy of what it wrapped: not deleting it is a failure. */
private fun forgetKey(alias: String) {
    try {
        keyStore().deleteEntry(alias)
    } catch (_: GeneralSecurityException) {
        throw VaultFailure.WriteFailed
    } catch (_: ProviderException) {
        throw VaultFailure.WriteFailed
    }
}

private fun generateKey(context: Context, algorithm: String, strongBox: Boolean, spec: () -> KeyGenParameterSpec.Builder): SecretKey {
    fun make(inStrongBox: Boolean): SecretKey {
        val builder = spec()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) builder.setIsStrongBoxBacked(inStrongBox)
        return KeyGenerator.getInstance(algorithm, KEYSTORE).run {
            init(builder.build())
            generateKey()
        }
    }
    if (strongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)
    ) {
        try {
            return make(inStrongBox = true)
        } catch (_: StrongBoxUnavailableException) {
            // Advertised but refused this key: the TEE holds it instead.
        }
    }
    return make(inStrongBox = false)
}

private fun KeyGenParameterSpec.Builder.require(use: KeyUse): KeyGenParameterSpec.Builder {
    if (use != KeyUse.Always && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) setUnlockedDeviceRequired(true)
    if (use == KeyUse.Biometric && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        setUserAuthenticationRequired(true).setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG).setInvalidatedByBiometricEnrollment(true)
    }
    return this
}
