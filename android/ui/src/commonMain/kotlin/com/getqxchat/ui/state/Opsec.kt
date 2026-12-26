package com.getqxchat.ui.state

/**
 * What the screen privacy switches ask the platform: SE40 keeps every
 * screen out of screenshots and screen recordings, SE42 blanks the
 * recent-apps preview, SE41 asks the keyboard not to learn. All on until
 * the vault says otherwise, so the lock screen is protected too.
 */
data class ScreenPrivacy(
    val blockScreenshots: Boolean = true,
    val hideInRecents: Boolean = true,
    val incognitoKeyboard: Boolean = true,
)

private fun Map<String, Int>.on(id: String): Boolean = (validSettingRows(this)[id] ?: settingDefault(id) ?: 1) == 1

fun screenPrivacyOf(rows: Map<String, Int>) = ScreenPrivacy(rows.on("SE40"), rows.on("SE42"), rows.on("SE41"))

private const val MIN = 60_000L

/** SE32 in its catalogue order: 1 min, 10 min, 30 min, 1 h, 2 h, 5 h, on exit (0), never (null). */
private val AUTO_LOCK: List<Long?> = listOf(MIN, 10 * MIN, 30 * MIN, 60 * MIN, 120 * MIN, 300 * MIN, 0L, null)

/** How long the app may stay out of sight before it locks; null: never. */
fun autoLockAfterMs(rows: Map<String, Int>): Long? =
    AUTO_LOCK[validSettingRows(rows)["SE32"] ?: settingDefault("SE32") ?: 1]
