package com.getqxchat.ui.screens

/** The day of [ms] in full, in the current locale: "dimanche" within the last week, else "12 décembre", with the year when it is not [now]'s. */
internal expect fun longDay(ms: Long, now: Long): String
