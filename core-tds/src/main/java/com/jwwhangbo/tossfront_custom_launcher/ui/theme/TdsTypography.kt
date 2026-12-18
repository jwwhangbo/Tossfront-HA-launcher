package com.jwwhangbo.tossfront_custom_launcher.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.core.tds.R

@OptIn(ExperimentalTextApi::class)
val PretendardFontFamily = FontFamily(
    Font(
        resId = R.font.pretendard_variable,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(FontWeight.Normal.weight)),
    ),
    Font(
        resId = R.font.pretendard_variable,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(FontWeight.Medium.weight)),
    ),
    Font(
        resId = R.font.pretendard_variable,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(FontWeight.SemiBold.weight)),
    ),
    Font(
        resId = R.font.pretendard_variable,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(FontWeight.Bold.weight)),
    ),
    Font(
        resId = R.font.pretendard_variable,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(FontWeight.ExtraBold.weight)),
    ),
)

val TossfaceFontFamily = FontFamily(
    Font(
        resId = R.font.tossface,
        weight = FontWeight.Normal,
    ),
)

/**
 * Enables tabular numerals so live clocks, temperatures, and arrival countdowns
 * do not shift horizontally on update.
 */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/**
 * TDS Mobile semantic typography scale (t1-t7).
 */
@Immutable
data class TdsTypography(
    val t1: TextStyle = TextStyle(
        fontFamily = PretendardFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp,
    ),
    val t2: TextStyle = TextStyle(
        fontFamily = PretendardFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 35.sp,
        letterSpacing = (-0.4).sp,
    ),
    val t3: TextStyle = TextStyle(
        fontFamily = PretendardFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.3).sp,
    ),
    val t4: TextStyle = TextStyle(
        fontFamily = PretendardFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.2).sp,
    ),
    val t5: TextStyle = TextStyle(
        fontFamily = PretendardFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 25.5.sp,
        letterSpacing = (-0.1).sp,
    ),
    val t6: TextStyle = TextStyle(
        fontFamily = PretendardFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 22.5.sp,
    ),
    val t7: TextStyle = TextStyle(
        fontFamily = PretendardFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 19.5.sp,
    ),
    val emoji: TextStyle = TextStyle(
        fontFamily = TossfaceFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 24.sp,
        lineHeight = 28.sp,
    ),
)

val DefaultTdsTypography = TdsTypography()

val LocalTdsTypography = staticCompositionLocalOf { DefaultTdsTypography }

internal fun TdsTypography.toMaterialTypography(): Typography = Typography(
    displayLarge = t1,
    displayMedium = t2,
    headlineLarge = t2,
    headlineMedium = t3,
    headlineSmall = t4,
    titleLarge = t4,
    titleMedium = t5,
    titleSmall = t6,
    bodyLarge = t5.copy(fontWeight = FontWeight.Normal),
    bodyMedium = t6.copy(fontWeight = FontWeight.Normal),
    bodySmall = t7.copy(fontWeight = FontWeight.Normal),
    labelLarge = t6,
    labelMedium = t7,
    labelSmall = t7.copy(fontSize = 12.sp, lineHeight = 16.sp),
)
