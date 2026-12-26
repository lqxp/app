package com.getqxchat.ui.core

/**
 * Turns a picked picture (JPEG, PNG, WebP, and HEIC where the platform decodes it) into what the core accepts
 * for a profile picture, a banner or a group image: upright, cropped at the centre to the target's shape,
 * at most [maxWidth] x [maxHeight] pixels, WebP that fits one object. The pixels are re-encoded, so no
 * metadata of the original (EXIF, GPS, XMP) survives; the core strips again anyway.
 * Null for a picture the platform cannot read or cannot fit in one object.
 */
expect fun encodeProfileImage(bytes: ByteArray, maxWidth: Int, maxHeight: Int): ByteArray?

/** The core's bound on one profile-kind object (one large segment). */
const val ProfileImageMaxBytes = 59_344

/** Pictures larger than this are refused before decoding (a camera photo is far below). */
const val ProfileImageSourceMaxBytes = 32 * 1024 * 1024

/** A square group image or profile picture. */
const val SquareImagePx = 512

/** A banner, twice as wide as high. */
const val BannerWidthPx = 1024
const val BannerHeightPx = 512

/** The centred crop of a [width] x [height] picture to the shape of [maxWidth] x [maxHeight]: left, top, width, height. */
fun centreCrop(width: Int, height: Int, maxWidth: Int, maxHeight: Int): IntArray {
    // Compare width/height with maxWidth/maxHeight without division.
    val (w, h) = if (width.toLong() * maxHeight > height.toLong() * maxWidth) {
        (height.toLong() * maxWidth / maxHeight).toInt() to height
    } else {
        width to (width.toLong() * maxHeight / maxWidth).toInt()
    }
    return intArrayOf((width - w) / 2, (height - h) / 2, w.coerceAtLeast(1), h.coerceAtLeast(1))
}

/** Sizes and qualities to try, best first: full size at falling quality, then smaller; never upscaled. */
fun encodingSteps(cropWidth: Int, maxWidth: Int, maxHeight: Int): List<Triple<Int, Int, Int>> {
    val steps = mutableListOf<Triple<Int, Int, Int>>()
    for (fraction in listOf(4, 3, 2, 1)) {
        val w = minOf(maxWidth * fraction / 4, cropWidth)
        val h = (w.toLong() * maxHeight / maxWidth).toInt().coerceAtLeast(1)
        if (steps.any { it.first == w }) continue
        for (quality in listOf(86, 72, 58)) steps += Triple(w, h, quality)
    }
    return steps
}

/** RIFF....WEBP. */
fun isWebp(bytes: ByteArray): Boolean =
    bytes.size >= 12 && bytes.copyOfRange(0, 4).decodeToString() == "RIFF" && bytes.copyOfRange(8, 12).decodeToString() == "WEBP"
