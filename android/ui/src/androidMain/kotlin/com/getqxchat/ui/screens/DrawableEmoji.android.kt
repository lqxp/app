package com.getqxchat.ui.screens

import android.graphics.Paint

private val paint = Paint()

internal actual fun canDraw(emoji: String): Boolean = paint.hasGlyph(emoji)
