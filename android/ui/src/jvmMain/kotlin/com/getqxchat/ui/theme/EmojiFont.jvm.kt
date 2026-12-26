package com.getqxchat.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import com.getqxchat.ui.res.Res
import com.getqxchat.ui.res.noto_color_emoji
import org.jetbrains.compose.resources.Font

/**
 * Compose Desktop registers every font it loads with Skia's font provider,
 * which Skia also asks for glyphs no requested font has: loading the emoji
 * font once makes it that fallback for all text.
 */
@Composable
internal actual fun emojiFallback() {
    val font = Font(Res.font.noto_color_emoji)
    val resolver = LocalFontFamilyResolver.current
    remember(font, resolver) { resolver.resolve(FontFamily(font)) }
}
