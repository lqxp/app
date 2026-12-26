package com.getqxchat.ui.screens

import android.text.format.DateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal actual fun longDay(ms: Long, now: Long): String {
    val day = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
    val pattern = when {
        localDay(now) - localDay(ms) in 0L..6L -> "EEEE"
        day.year == today.year -> DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMMd")
        else -> DateFormat.getBestDateTimePattern(Locale.getDefault(), "yMMMMd")
    }
    return day.format(DateTimeFormatter.ofPattern(pattern))
}
