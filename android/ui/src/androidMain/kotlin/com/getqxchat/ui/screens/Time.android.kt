package com.getqxchat.ui.screens

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private fun local(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())

internal actual fun timeOfDay(ms: Long): String = local(ms).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

internal actual fun localDay(ms: Long): Long = local(ms).toLocalDate().toEpochDay()

internal actual fun dateLabel(ms: Long): String = local(ms).let {
    it.format(
        if (it.year != java.time.LocalDate.now().year) DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        else DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "MMMd")),
    )
}

internal actual fun weekday(ms: Long): String = local(ms).format(DateTimeFormatter.ofPattern("EEE"))
