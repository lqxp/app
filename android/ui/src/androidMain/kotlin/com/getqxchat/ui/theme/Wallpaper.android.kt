package com.getqxchat.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun wallpaperScheme(dark: Boolean): ColorScheme? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val context = LocalContext.current
    return if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
}

// AOSP maps the system's standard, medium and high contrast to 0, 0.5 and 1.
@Composable
actual fun systemContrast(): Contrast {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return Contrast.Standard
    val level = (LocalContext.current.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).contrast
    return when {
        level >= 0.75f -> Contrast.High
        level >= 0.25f -> Contrast.Medium
        else -> Contrast.Standard
    }
}
