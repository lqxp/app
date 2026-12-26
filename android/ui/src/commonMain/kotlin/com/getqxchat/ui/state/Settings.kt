package com.getqxchat.ui.state

import com.getqxchat.ui.core.AccountSettings
import com.getqxchat.ui.core.DeviceSettings
import com.getqxchat.ui.core.Appearance

/**
 * How a call's media reach our Pons relay. Direct UDP is the
 * default: over Tor only 11 % of measured calls met the delay target.
 * Peers never see each other's address either way; with [Direct] the
 * server sees this device's address, which the call screen says.
 */
enum class CallTransport { Direct, Tor }

/**
 * What the settings screen shows: facts about the account, its settings
 * (synced to the user's devices) and this device's settings (never sent),
 * as qxp-core holds them. The call transport and the appearance are kept by
 * the app: the core has no setting for them, and the lock screen needs the
 * theme before the vault opens.
 */
data class SettingsState(
    val login: String,
    /** Fingerprint of the account's identity key, digits only. */
    val identityKey: String,
    /** Null for a configuration without a sequence number. */
    val configNumber: Long?,
    val account: AccountSettings,
    val device: DeviceSettings,
    val callTransport: CallTransport = CallTransport.Direct,
    val appearance: Appearance = Appearance(),
    /** Checkup steps done; see [CheckupStep]. */
    val checkup: Set<CheckupStep> = emptySet(),
    /** Choices on the settings-tree rows the core has no setting for, by row id (kept in the vault with the app values). */
    val tree: Map<String, Int> = emptyMap(),
    /** Admin fixtures (tests and screenshots); see [AdminState]. */
    val admin: AdminState? = null,
    /** While connected to an admin listener: the catalogue's grantable badges (memory only). */
    val adminBadges: List<String>? = null,
    val backup: BackupState = BackupState(enabled = false),
    val devices: List<com.getqxchat.ui.core.LinkedDevice> = emptyList(),
    /** Contacts blocked on this account. */
    val blocked: List<com.getqxchat.ui.core.Contact> = emptyList(),
)
