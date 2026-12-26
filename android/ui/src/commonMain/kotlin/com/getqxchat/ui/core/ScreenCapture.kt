package com.getqxchat.ui.core

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.flow.StateFlow

/** What came of asking the platform for the screen. */
enum class ScreenCaptureResult { Started, Denied, Failed }

/**
 * The platform's screen capture for calls: Android's MediaProjection
 * behind its consent dialog and a foreground service, the desktop's AWT
 * Robot. It gives this device's own preview only: the app has no call
 * media path yet, so nothing captured leaves the device.
 */
interface ScreenCapture {
    /** Asks the system (its consent dialog) and starts capturing at [height] (null: the screen's own) and [fps]. */
    suspend fun start(height: Int?, fps: Int): ScreenCaptureResult
    fun stop()
    /** The last frame, about once a second, for our own tile; null while not capturing. */
    val preview: StateFlow<ImageBitmap?>
    /** Set by the app: called once when the system ended a running capture (Android's own stop control, a lost display). */
    var onLost: (() -> Unit)?
}
