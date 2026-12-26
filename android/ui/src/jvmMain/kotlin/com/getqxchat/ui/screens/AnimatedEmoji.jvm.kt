package com.getqxchat.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.ImageInfo

/** Skia's codec (shipped with Compose Desktop) decodes one frame at a time into one bitmap. */
private class SkiaEmojiAnimation(private val codec: Codec) : EmojiAnimation {
    // Premultiplied N32: the only target Skia decodes a frame onto the one before it.
    private val bitmap = Bitmap().apply { allocPixels(ImageInfo.makeN32Premul(codec.width, codec.height)) }
    private val image = bitmap.asComposeImageBitmap()
    private val durations = codec.framesInfo.map { it.duration.coerceAtLeast(MinFrameMs) }
    private var index = 0
    private val shown = mutableIntStateOf(0)
    private var closed = false

    init {
        codec.readPixels(bitmap, 0)
    }

    override suspend fun play() {
        if (durations.size < 2) return
        while (true) {
            // The wait is off the frame clock, so an emoji between frames
            // leaves the UI idle (screen tests see it idle too); the frame
            // itself is decoded at the next frame, which never comes while
            // the window is hidden.
            withContext(Dispatchers.Default) { delay(durations[index].toLong()) }
            withFrameMillis {
                if (closed) return@withFrameMillis
                val prior = index
                index = (index + 1) % durations.size
                // Each frame is drawn over the one before it, as the codec expects.
                codec.readPixels(bitmap, index, if (index == 0) -1 else prior)
                bitmap.notifyPixelsChanged()
                shown.intValue++
            }
        }
    }

    override fun DrawScope.draw() {
        shown.intValue
        // Its emoji changed or left, and this frame still holds it: Skia crashes on a closed bitmap.
        if (closed) return
        drawImage(image, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium)
    }

    override fun close() {
        closed = true
        bitmap.close()
        codec.close()
    }

    private companion object {
        const val MinFrameMs = 20
    }
}

internal actual fun decodeEmojiAnimation(bytes: ByteArray): EmojiAnimation? = SkiaEmojiAnimation(Codec.makeFromData(Data.makeFromBytes(bytes)))

/** No portable desktop setting: the app's own "Reduced" motion covers it. */
@Composable
internal actual fun systemReducesMotion(): Boolean = false
