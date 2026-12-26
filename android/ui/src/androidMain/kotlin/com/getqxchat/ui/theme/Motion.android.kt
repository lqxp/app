package com.getqxchat.ui.theme

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

// "Remove animations" in the accessibility settings sets the animator duration scale to 0.
@Composable
actual fun systemMotionOff(): Boolean =
    Settings.Global.getFloat(LocalContext.current.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
