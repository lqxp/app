package com.getqxchat.ui.screens

/** The local time of day of [ms], short style of the current locale ("11:47 PM", "23:47"). */
internal expect fun timeOfDay(ms: Long): String

/** The local calendar day of [ms], as days since the epoch. */
internal expect fun localDay(ms: Long): Long

/** The local date of [ms], medium style of the current locale; without its year when it is this one. */
internal expect fun dateLabel(ms: Long): String

/** The short name of the local weekday of [ms] ("ven."). */
internal expect fun weekday(ms: Long): String
