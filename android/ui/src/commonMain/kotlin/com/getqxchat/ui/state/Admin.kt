package com.getqxchat.ui.state

import com.getqxchat.ui.screens.BadgeKind

/** The steps of the security checkup on the settings home. */
enum class CheckupStep { RecoveryWords, AppLock, VerifyContact, Backup, Devices }

enum class RegistrationMode { Open, InviteOnly, Closed }

enum class ReportState { Open, Assigned, Resolved }

/** A report holds only what a user chose to forward; nothing names the reporter. */
data class AdminReport(val id: String, val category: String, val content: String, val hour: String, val state: ReportState)

data class AdminChannel(val name: String, val logSize: Int, val appendedToday: Int, val throttled: Int)

/** One entry of the signed admin log; times to the hour. */
data class AdminLogEntry(val hour: String, val action: String, val key: String)

/**
 * What the server admin section shows. The section stays hidden in the app
 * until an operator key can be loaded; tests draw it from fixtures.
 */
data class AdminState(
    val operatorKey: String,
    val updatedAt: String,
    val accounts: Int,
    val registration: RegistrationMode,
    val liveFeed: Int,
    val liveRequests: Int,
    val liveCalls: Int,
    val depositsPerMinute: Int,
    val depositsRefused: Int,
    val dbBytes: Long,
    val objects: Int,
    /** Deposits per hour, oldest first, 24 values from the in-memory series. */
    val hourly: List<Int>,
    val checkpointsOk: Boolean,
    val witnessesCosigned: Int,
    val witnesses: Int,
    val authRefusals: Int,
    val version: String,
    val limits: List<Pair<String, String>>,
    val channels: List<AdminChannel>,
    val reports: List<AdminReport>,
    val badges: List<BadgeKind>,
    val maintenance: Boolean,
    val log: List<AdminLogEntry>,
)
