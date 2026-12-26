package com.getqxchat.ui.state

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * What v1 shows. What is false here keeps its code and is only left out
 * of the interface; the tests of that code run with [Full].
 */
data class V1Scope(
    /** Account badges (all but the cryptographic trust states): marks, choices, pages, admin grants. */
    val accountBadges: Boolean = false,
    /** Duress code, decoy vault, dead-man message. */
    val destructiveDuress: Boolean = false,
    /** Public Kêr discovery, listing and certification. */
    val publicKer: Boolean = false,
    /** The whiteboard. */
    val whiteboard: Boolean = false,
) {
    fun shows(def: SettingDef): Boolean = when (def.id) {
        "PR10", "PR11" -> accountBadges
        "SE50", "SE51", "SE52", "SE57" -> destructiveDuress
        // Directory, public channels, welcome and rules pages (CT12: the welcome bot).
        "CT09", "CT10", "CT11", "CT12", "GR20", "GR23", "KR01", "KR02", "KR08", "KR11" -> publicKer
        else -> true
    }

    companion object {
        val Full = V1Scope(accountBadges = true, destructiveDuress = true, publicKer = true, whiteboard = true)
    }
}

val LocalV1Scope = staticCompositionLocalOf { V1Scope() }
