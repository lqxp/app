package com.getqxchat.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.getqxchat.core.qrMatrix
import com.getqxchat.ui.core.QrMatrix
import com.getqxchat.ui.screens.QrCode
import com.getqxchat.ui.theme.mcu.contrastRatio
import com.getqxchat.ui.theme.qrColours
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class QrCodeTest {
    private val body = "Zk3vQ8mT1xR7bLw0YcN5uHsA2dGfJ9ePqK4iVoXt6Bz"

    /** A friend's link, a safety number, a group's link and a device to link, at their lengths. */
    private val payloads = listOf(
        "https://qxch.at/#invite=$body",
        "QXSN:$body${body}x",
        "https://qxch.at/#group=$body$body${body.take(20)}",
        "QXDL:$body$body$body$body${body.take(20)}",
    )

    /** Read back from the screen at 160 dp on one pixel to a dp, the smallest a code is shown. */
    @Test
    fun aCameraReadsEveryKindOfCodeAtItsSmallest() = runDesktopComposeUiTest(400, 400) {
        var shown by mutableStateOf(payloads[0])
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                val qr = qrMatrix(shown).let { QrMatrix(it.size.toInt(), it.dark) }
                QrCode(qr, Color(0xff00695c), Modifier.size(160.dp).testTag("code"))
            }
        }
        for (text in payloads) {
            shown = text
            waitForIdle()
            val image = onNodeWithTag("code").captureToImage().toAwtImage()
            assertEquals(160, image.width)
            val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
            val read = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(image.width, image.height, pixels))))
            assertEquals(text, read.text)
        }
    }

    /** The avatar colours, the empty page's own, and two greys. */
    @Test
    fun everyColourOfACodeReadsSevenToOne() {
        val colours = listOf(0x653e00, 0x0b497c, 0x255023, 0x4e4807, 0x763037, 0x3b4950, 0x00504b, 0x733510, 0x00695c, 0x202020, 0xf4f4f4)
        for (colour in colours) {
            val (ground, ink) = qrColours(colour)
            val ratio = contrastRatio(ground, ink)
            assertTrue("${colour.toString(16)}: $ratio", ratio >= 7)
            assertTrue("${colour.toString(16)}: the code is darker than its ground", contrastRatio(ink, -1) > contrastRatio(ground, -1))
        }
    }
}
