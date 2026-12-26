package com.getqxchat.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val QxShapes = Shapes(
    extraSmall = RoundedCornerShape(CornerTokens.ExtraSmall),
    small = RoundedCornerShape(CornerTokens.Small),
    medium = RoundedCornerShape(CornerTokens.Medium),
    large = RoundedCornerShape(CornerTokens.Large),
    extraLarge = RoundedCornerShape(CornerTokens.ExtraLarge),
    largeIncreased = RoundedCornerShape(CornerTokens.LargeIncreased),
    extraLargeIncreased = RoundedCornerShape(CornerTokens.ExtraLargeIncreased),
    extraExtraLarge = RoundedCornerShape(CornerTokens.ExtraExtraLarge),
)

/** Smallest touch target (Material: 48 x 48 dp; WCAG 2.5.8 asks 24). */
val MinTarget: Dp = SizeTokens.TouchTarget

/** Width beyond which content stops growing (M3 dialog maximum). */
val ReadableWidth: Dp = 560.dp

data class SpringToken(val damping: Float, val stiffness: Float) {
    init {
        require(damping > 0f && damping <= 1f) { "damping $damping outside (0, 1]" }
        require(stiffness > 0f) { "stiffness $stiffness" }
    }

    fun <T> spec(): FiniteAnimationSpec<T> = spring(dampingRatio = damping, stiffness = stiffness)
}

/** The calm scheme: calls, dense desktop lists, and "Expressive motion" off. */
object QxCalmMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = MotionTokens.StandardDefaultSpatial.spec()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = MotionTokens.StandardFastSpatial.spec()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = MotionTokens.StandardSlowSpatial.spec()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = MotionTokens.DefaultEffects.spec()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = MotionTokens.FastEffects.spec()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = MotionTokens.SlowEffects.spec()
}

/**
 * Expressive springs for navigation, sheets and hero moments. Things that
 * happen many times a minute (a message joining the list) use
 * [MotionTokens.StandardDefaultSpatial] directly so a busy thread does not
 * wobble.
 */
object QxMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = MotionTokens.ExpressiveDefaultSpatial.spec()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = MotionTokens.ExpressiveFastSpatial.spec()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = MotionTokens.ExpressiveSlowSpatial.spec()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = MotionTokens.DefaultEffects.spec()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = MotionTokens.FastEffects.spec()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = MotionTokens.SlowEffects.spec()
}
