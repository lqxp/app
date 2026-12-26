package com.getqxchat.ui.core

import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/** Desktop: Skia, already in Compose Desktop (skiko), decodes, turns upright with the EXIF origin, and encodes WebP. */
actual fun encodeProfileImage(bytes: ByteArray, maxWidth: Int, maxHeight: Int): ByteArray? = runCatching {
    if (bytes.size > ProfileImageSourceMaxBytes) return null
    val codec = Codec.makeFromData(Data.makeFromBytes(bytes))
    val raw = Image.makeFromBitmap(codec.readPixels())
    val origin = codec.encodedOrigin
    val (width, height) = if (origin.swapsWidthHeight()) codec.height to codec.width else codec.width to codec.height
    val (left, top, cw, ch) = centreCrop(width, height, maxWidth, maxHeight).toList()
    val upright = origin.toMatrix(codec.width, codec.height)
    for ((w, h, quality) in encodingSteps(cw, maxWidth, maxHeight)) {
        val surface = Surface.makeRasterN32Premul(w, h)
        surface.canvas.apply {
            scale(w.toFloat() / cw, h.toFloat() / ch)
            translate(-left.toFloat(), -top.toFloat())
            concat(upright)
            drawImageRect(raw, Rect.makeWH(codec.width.toFloat(), codec.height.toFloat()), Rect.makeWH(codec.width.toFloat(), codec.height.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true)
        }
        val out = surface.makeImageSnapshot().encodeToData(EncodedImageFormat.WEBP, quality)?.bytes ?: return null
        if (!isWebp(out)) return null
        if (out.size <= ProfileImageMaxBytes) return out
    }
    null
}.getOrNull()
