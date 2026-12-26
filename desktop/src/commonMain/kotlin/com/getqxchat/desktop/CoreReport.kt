package com.getqxchat.desktop

data class CoreReport(
    val identityPrefix: String,
    val identityBytes: Int,
    val openMillis: Long,
    val deviceMillis: Long,
    val stateBytes: Int,
    val reopened: Boolean,
    val safetyNumber: String,
)

sealed interface CheckState {
    data object Running : CheckState
    data class Done(val report: CoreReport) : CheckState
    data class Failed(val reason: String) : CheckState
}
