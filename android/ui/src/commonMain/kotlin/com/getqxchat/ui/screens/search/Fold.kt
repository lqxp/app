package com.getqxchat.ui.screens.search

/** One UTF-16 unit without accent and case; always exactly one unit, so positions stay aligned. */
internal expect fun foldUnit(c: Char): Char
