package com.getqxchat.ui

import com.getqxchat.ui.core.BannerHeightPx
import com.getqxchat.ui.core.BannerWidthPx
import com.getqxchat.ui.core.ProfileImageMaxBytes
import com.getqxchat.ui.core.SquareImagePx
import com.getqxchat.ui.core.centreCrop
import com.getqxchat.ui.core.encodeProfileImage
import com.getqxchat.ui.core.isWebp
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Color
import org.jetbrains.skia.Data
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The picture re-encoder the group image and the banner go through before the core (desktop: Skia). */
class ProfileImageTest {
    private val gpsJpeg = requireNotNull(javaClass.getResource("/gps-orient6.jpg")).readBytes()

    private fun <T : Any> assertNotNull(value: T?, what: String = ""): T = requireNotNull(value) { "null $what" }

    private fun size(webp: ByteArray): Pair<Int, Int> = Codec.makeFromData(Data.makeFromBytes(webp)).let { it.width to it.height }

    private fun contains(haystack: ByteArray, needle: String): Boolean = haystack.toList().windowed(needle.length).any { it.toByteArray().decodeToString() == needle }

    private fun picture(width: Int, height: Int, format: EncodedImageFormat): ByteArray {
        val surface = Surface.makeRasterN32Premul(width, height)
        // Noise, so the encoder cannot make it tiny: the size loop is exercised.
        val random = java.util.Random(7)
        val paint = Paint()
        for (y in 0 until height step 8) for (x in 0 until width step 8) {
            paint.color = Color.makeRGB(random.nextInt(256), random.nextInt(256), random.nextInt(256))
            surface.canvas.drawRect(Rect.makeXYWH(x.toFloat(), y.toFloat(), 8f, 8f), paint)
        }
        return requireNotNull(surface.makeImageSnapshot().encodeToData(format, 95)).bytes
    }

    @Test
    fun malformed_or_unreadable_pictures_are_refused() {
        assertNull(encodeProfileImage(ByteArray(0), SquareImagePx, SquareImagePx))
        assertNull(encodeProfileImage("not an image".encodeToByteArray(), SquareImagePx, SquareImagePx))
        // A JPEG cut after its header.
        assertNull(encodeProfileImage(gpsJpeg.copyOf(40), SquareImagePx, SquareImagePx))
        assertNull(encodeProfileImage(ByteArray(33 * 1024 * 1024), SquareImagePx, SquareImagePx))
    }

    @Test
    fun a_jpeg_with_gps_comes_out_as_webp_without_any_metadata() {
        assertTrue(contains(gpsJpeg, "GPS") && contains(gpsJpeg, "Exif") && contains(gpsJpeg, "shot by Alice"))
        val webp = assertNotNull(encodeProfileImage(gpsJpeg, SquareImagePx, SquareImagePx))
        assertTrue(isWebp(webp))
        for (marker in listOf("EXIF", "Exif", "XMP ", "ICCP", "GPS", "ExampleCam", "shot by Alice")) assertFalse(marker, contains(webp, marker))
        // Upright (EXIF orientation 6 turns 32 x 16 into 16 x 32), then the centred square: never upscaled.
        assertEquals(16 to 16, size(webp))
        // The banner's 2:1 shows the turn: 16 x 8 upright, 32 x 16 if it were ignored.
        assertEquals(16 to 8, size(assertNotNull(encodeProfileImage(gpsJpeg, BannerWidthPx, BannerHeightPx))))
    }

    @Test
    fun a_large_picture_is_cropped_and_scaled_into_one_object() {
        for (format in listOf(EncodedImageFormat.PNG, EncodedImageFormat.JPEG, EncodedImageFormat.WEBP)) {
            val square = assertNotNull(encodeProfileImage(picture(2000, 1200, format), SquareImagePx, SquareImagePx), "$format")
            val (w, h) = size(square)
            assertTrue("$format $w x $h ${square.size}", w == h && w <= SquareImagePx && square.size <= ProfileImageMaxBytes)
            val banner = assertNotNull(encodeProfileImage(picture(900, 1600, format), BannerWidthPx, BannerHeightPx), "$format")
            val (bw, bh) = size(banner)
            assertTrue("$format $bw x $bh ${banner.size}", bw == 2 * bh && bw <= BannerWidthPx && banner.size <= ProfileImageMaxBytes)
        }
    }

    @Test
    fun the_crop_is_centred_on_the_target_shape() {
        assertArrayEquals(intArrayOf(400, 0, 1200, 1200), centreCrop(2000, 1200, 512, 512))
        assertArrayEquals(intArrayOf(0, 575, 900, 450), centreCrop(900, 1600, 1024, 512))
        assertArrayEquals(intArrayOf(0, 0, 1, 1), centreCrop(1, 1, 512, 512))
    }
}
