package com.jwwhangbo.tossfront_custom_launcher.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * TDS squircle-inspired rounding scale.
 */
@Immutable
data class TdsShapes(
    val xs: RoundedCornerShape = RoundedCornerShape(6.dp),
    val sm: RoundedCornerShape = RoundedCornerShape(8.dp),
    val md: RoundedCornerShape = RoundedCornerShape(12.dp),
    val lg: RoundedCornerShape = RoundedCornerShape(16.dp),
    val card: RoundedCornerShape = RoundedCornerShape(22.dp),
    val sheet: RoundedCornerShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    val navBar: RoundedCornerShape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
    val pill: RoundedCornerShape = CircleShape,
)

val DefaultTdsShapes = TdsShapes()

val LocalTdsShapes = staticCompositionLocalOf { DefaultTdsShapes }

internal fun TdsShapes.toMaterialShapes(): Shapes = Shapes(
    extraSmall = xs,
    small = sm,
    medium = md,
    large = lg,
    extraLarge = card,
)

/**
 * TDS 4dp spacing grid with countertop ergonomics defaults for Toss Front 1st Gen.
 */
@Immutable
data class TdsSpacing(
    val s1: Dp = 4.dp,
    val s2: Dp = 8.dp,
    val s3: Dp = 12.dp,
    val s4: Dp = 16.dp,
    val s5: Dp = 20.dp,
    val s6: Dp = 24.dp,
    val s8: Dp = 32.dp,
    val screenHorizontal: Dp = 16.dp,
    val cardPadding: Dp = 18.dp,
    val gridGutter: Dp = 12.dp,
    val sectionGap: Dp = 24.dp,
)

val DefaultTdsSpacing = TdsSpacing()

val LocalTdsSpacing = staticCompositionLocalOf { DefaultTdsSpacing }
