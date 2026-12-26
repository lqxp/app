package com.getqxchat.ui.screens

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.awaitCancellation
import java.nio.ByteBuffer

/** The platform's animated WebP decoder (ImageDecoder, Android 9 and later). */
@RequiresApi(Build.VERSION_CODES.P)
private class PlatformEmojiAnimation(private val drawable: AnimatedImageDrawable) : EmojiAnimation {
    private val frames = mutableIntStateOf(0)
    private val handler = Handler(Looper.getMainLooper())

    // A drawable holds its callback weakly: this field keeps it.
    private val callback = object : Drawable.Callback {
        override fun invalidateDrawable(who: Drawable) {
            frames.intValue++
        }

        override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
            handler.postAtTime(what, `when`)
        }

        override fun unscheduleDrawable(who: Drawable, what: Runnable) {
            handler.removeCallbacks(what)
        }
    }

    init {
        drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
        drawable.callback = callback
    }

    override suspend fun play() {
        drawable.start()
        try {
            awaitCancellation()
        } finally {
            drawable.stop()
        }
    }

    override fun DrawScope.draw() {
        frames.intValue
        drawable.setBounds(0, 0, size.width.toInt(), size.height.toInt())
        drawIntoCanvas { drawable.draw(it.nativeCanvas) }
    }

    override fun close() {
        drawable.stop()
        drawable.callback = null
    }
}

internal actual fun decodeEmojiAnimation(bytes: ByteArray): EmojiAnimation? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
    val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(bytes)))
    return (drawable as? AnimatedImageDrawable)?.let(::PlatformEmojiAnimation)
}

/** Animations off in the developer or accessibility settings ("Remove animations"), or battery saver on. */
@Composable
internal actual fun systemReducesMotion(): Boolean {
    val context = LocalContext.current
    val noAnimations = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    return noAnimations || context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
}
