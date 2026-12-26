package com.getqxchat.desktop

import com.getqxchat.ui.core.ScreenCaptureResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.awt.AWTException
import java.awt.image.BufferedImage

// K04 on the desktop: the AWT Robot's capture (on Wayland through the
// ScreenCast portal) gives our own preview; a refusal of the system is
// Denied, a platform without capture Failed, and stopping clears the preview.
class DesktopScreenCaptureTest {
    @Test
    fun theFirstFrameStartsTheShareAndStopClearsIt() = runBlocking {
        val capture = DesktopScreenCapture { BufferedImage(64, 36, BufferedImage.TYPE_INT_RGB) }
        assertEquals(ScreenCaptureResult.Started, capture.start(720, 30))
        assertNotNull(capture.preview.value)
        capture.stop()
        assertNull(capture.preview.value)
    }

    @Test
    fun aRefusalIsDeniedAndNoCaptureIsFailed() = runBlocking {
        assertEquals(ScreenCaptureResult.Denied, DesktopScreenCapture { throw SecurityException("no") }.start(null, 30))
        assertEquals(ScreenCaptureResult.Failed, DesktopScreenCapture { throw AWTException("headless") }.start(null, 30))
        assertEquals(ScreenCaptureResult.Failed, DesktopScreenCapture { null }.start(null, 30))
    }
}
