package com.getqxchat.ui.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.os.Build
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Android: the platform's decoders (HEIC from Android 9) and WebP encoder; EXIF orientation read with the platform's ExifInterface. */
actual fun encodeProfileImage(bytes: ByteArray, maxWidth: Int, maxHeight: Int): ByteArray? = runCatching {
    if (bytes.size > ProfileImageSourceMaxBytes) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    // Decode at the smallest power-of-two reduction that still covers the target, to bound memory.
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxOf(maxWidth, maxHeight)) sample *= 2
    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val orientation = runCatching { ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        .getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val turn = Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(270f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
        }
    }
    val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, turn, true)
    val (left, top, cw, ch) = centreCrop(upright.width, upright.height, maxWidth, maxHeight).toList()
    @Suppress("DEPRECATION")
    val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
    for ((w, h, quality) in encodingSteps(cw, maxWidth, maxHeight)) {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(upright, android.graphics.Rect(left, top, left + cw, top + ch), android.graphics.Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        val webp = ByteArrayOutputStream().also { out.compress(format, quality, it) }.toByteArray()
        if (!isWebp(webp)) return null
        if (webp.size <= ProfileImageMaxBytes) return webp
    }
    null
}.getOrNull()
