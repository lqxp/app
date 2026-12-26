package com.getqxchat.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.decodeToImageBitmap

/** The group's image as a circle, or its initial while it has none (or is still fetched). */
@Composable
fun GroupImage(name: String, image: ByteArray?, size: androidx.compose.ui.unit.Dp) {
    val bitmap = remember(image) { image?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() } }
    if (bitmap == null) Avatar(name, size = size)
    else Image(bitmap, name, Modifier.size(size).clip(CircleShape), contentScale = ContentScale.Crop)
}
