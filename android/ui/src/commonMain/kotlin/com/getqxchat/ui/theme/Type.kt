package com.getqxchat.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.getqxchat.ui.res.Res
import com.getqxchat.ui.res.sn_pro
import org.jetbrains.compose.resources.Font

// Every weight a style uses, each an instance of the variable font.
private val Weights = (
    listOf(WeightTokens.Regular, WeightTokens.Display, WeightTokens.Medium, WeightTokens.Emphasized, WeightTokens.Bold) +
        allRoles().flatMap { listOf(it.weight, it.emphasizedWeight) }
    ).distinct()

private fun allRoles() = TypeScaleTokens.run {
    listOf(
        DisplayLarge, DisplayMedium, DisplaySmall, HeadlineLarge, HeadlineMedium, HeadlineSmall, TitleLarge, TitleMedium, TitleSmall,
        BodyLarge, BodyMedium, BodySmall, LabelLarge, LabelMedium, LabelSmall, Message,
    )
}

@Composable
private fun variableFamily(resource: org.jetbrains.compose.resources.FontResource): FontFamily {
    val fonts = Weights.map { w ->
        Font(resource, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    }
    emojiFallback()
    return remember(fonts) { FontFamily(fonts) }
}

/**
 * Desktop: makes the bundled Noto Color Emoji (OFL) the font every
 * glyph SN Pro lacks falls back to, before any system font. Android: nothing
 * (the system's emoji font).
 */
@Composable
internal expect fun emojiFallback()

/**
 * SN Pro (variable, wght axis), bundled: the app draws text from no system
 * or remote font. Upstream file SNPro-VariableRegular.ttf, sha256
 * 0ab9ac774c916eb07d1a1d3a031e1e6fa008bc8e0fbc7793651454b92d7bebc1, OFL.
 */
@Composable
fun snPro(): FontFamily = variableFamily(Res.font.sn_pro)

/**
 * Codes, safety numbers and recovery words: SN Pro with tabular figures,
 * so columns of digits line up (there is no monospaced font).
 */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

fun typography(family: FontFamily): Typography {
    fun style(role: TypeRole, emphasized: Boolean) = TextStyle(
        fontFamily = family,
        fontSize = role.size.sp,
        lineHeight = role.lineHeight.sp,
        fontWeight = FontWeight(if (emphasized) role.emphasizedWeight else role.weight),
        letterSpacing = role.tracking.sp,
    )
    val t = TypeScaleTokens
    return Typography(
        displayLarge = style(t.DisplayLarge, false),
        displayMedium = style(t.DisplayMedium, false),
        displaySmall = style(t.DisplaySmall, false),
        headlineLarge = style(t.HeadlineLarge, false),
        headlineMedium = style(t.HeadlineMedium, false),
        headlineSmall = style(t.HeadlineSmall, false),
        titleLarge = style(t.TitleLarge, false),
        titleMedium = style(t.TitleMedium, false),
        titleSmall = style(t.TitleSmall, false),
        bodyLarge = style(t.BodyLarge, false),
        bodyMedium = style(t.BodyMedium, false),
        bodySmall = style(t.BodySmall, false),
        labelLarge = style(t.LabelLarge, false),
        labelMedium = style(t.LabelMedium, false),
        labelSmall = style(t.LabelSmall, false),
        displayLargeEmphasized = style(t.DisplayLarge, true),
        displayMediumEmphasized = style(t.DisplayMedium, true),
        displaySmallEmphasized = style(t.DisplaySmall, true),
        headlineLargeEmphasized = style(t.HeadlineLarge, true),
        headlineMediumEmphasized = style(t.HeadlineMedium, true),
        headlineSmallEmphasized = style(t.HeadlineSmall, true),
        titleLargeEmphasized = style(t.TitleLarge, true),
        titleMediumEmphasized = style(t.TitleMedium, true),
        titleSmallEmphasized = style(t.TitleSmall, true),
        bodyLargeEmphasized = style(t.BodyLarge, true),
        bodyMediumEmphasized = style(t.BodyMedium, true),
        bodySmallEmphasized = style(t.BodySmall, true),
        labelLargeEmphasized = style(t.LabelLarge, true),
        labelMediumEmphasized = style(t.LabelMedium, true),
        labelSmallEmphasized = style(t.LabelSmall, true),
    )
}

/** Message text: 15/22, its own style outside the M3 scale. */
fun messageStyle(family: FontFamily): TextStyle = TypeScaleTokens.Message.let {
    TextStyle(fontFamily = family, fontSize = 16.sp, lineHeight = it.lineHeight.sp, fontWeight = FontWeight(it.weight))
}

/** Message text style (16 / 22, as drawn), provided by the theme. */
val LocalMessageStyle = staticCompositionLocalOf { TextStyle.Default }
