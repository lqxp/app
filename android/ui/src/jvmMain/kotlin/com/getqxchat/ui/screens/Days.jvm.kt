package com.getqxchat.ui.screens

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal actual fun longDay(ms: Long, now: Long): String {
    val day = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
    return day.format(
        when {
            localDay(now) - localDay(ms) in 0L..6L -> DateTimeFormatter.ofPattern("EEEE")
            day.year == today.year -> DateTimeFormatter.ofLocalizedPattern("MMMMd")
            else -> DateTimeFormatter.ofLocalizedPattern("yMMMMd")
        },
    )
}
