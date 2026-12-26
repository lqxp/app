package com.getqxchat.desktop

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.getqxchat.ui.core.ScreenCapture
import com.getqxchat.ui.core.ScreenCaptureResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Robot
import java.awt.Toolkit
import java.awt.image.BufferedImage

/** The whole primary screen through the AWT Robot; on Wayland the JDK asks the ScreenCast portal (its own consent). */
private fun robotGrab(): BufferedImage? {
    if (GraphicsEnvironment.isHeadless()) return null
    return Robot().createScreenCapture(Rectangle(Toolkit.getDefaultToolkit().screenSize))
}

/**
 * Screen capture for calls on the desktop, with the JDK's own AWT
 * Robot: the desktop has no other media stack (its sound is javax.sound).
 * The frames feed our own preview, about once a second; the app has no
 * call media path yet, so nothing leaves the device. [grab] is the Robot,
 * replaced in tests.
 */
class DesktopScreenCapture(private val grab: () -> BufferedImage? = ::robotGrab) : ScreenCapture {
    private val frames = MutableStateFlow<ImageBitmap?>(null)
    override val preview: StateFlow<ImageBitmap?> = frames
    override var onLost: (() -> Unit)? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loop: Job? = null

    private fun frame(): Result<ImageBitmap?> = runCatching { grab()?.toComposeImageBitmap() }

    override suspend fun start(height: Int?, fps: Int): ScreenCaptureResult {
        val first = withContext(Dispatchers.IO) { frame() }
        first.exceptionOrNull()?.let { return if (it is SecurityException) ScreenCaptureResult.Denied else ScreenCaptureResult.Failed }
        frames.value = first.getOrNull() ?: return ScreenCaptureResult.Failed
        loop = scope.launch {
            while (isActive) {
                delay(1_000)
                val next = frame().getOrNull()
                if (next == null) {
                    // The portal's session ended or the display went away.
                    frames.value = null
                    onLost?.invoke()
                    break
                }
                frames.value = next
            }
        }
        return ScreenCaptureResult.Started
    }

    override fun stop() {
        loop?.cancel()
        loop = null
        frames.value = null
    }
}
