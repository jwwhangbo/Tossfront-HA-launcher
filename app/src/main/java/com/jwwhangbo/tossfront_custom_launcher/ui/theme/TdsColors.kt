package com.jwwhangbo.tossfront_custom_launcher.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Toss Design System (TDS) primitive color palette.
 * Prefer semantic tokens via [TdsTheme.colors] in UI composables.
 */
object TdsPalette {
    // Grey scale
    val White = Color(0xFFFFFFFF)
    val Grey50 = Color(0xFFF9FAFB)
    val Grey100 = Color(0xFFF2F4F6)
    val Grey200 = Color(0xFFE5E8EB)
    val Grey300 = Color(0xFFD1D6DB)
    val Grey400 = Color(0xFFB0B8C1)
    val Grey500 = Color(0xFF8B95A1)
    val Grey600 = Color(0xFF6B7684)
    val Grey700 = Color(0xFF4E5968)
    val Grey800 = Color(0xFF333D4B)
    val Grey900 = Color(0xFF191F28)

    // Dark surface ladder (cool charcoal, not pure black inversion)
    val DarkCanvas = Color(0xFF101013)
    val DarkSurface = Color(0xFF17171C)
    val DarkSurfaceElevated = Color(0xFF202027)
    val DarkSurfaceSubtle = Color(0xFF25252D)
    val DarkChip = Color(0xFF2C2C35)
    val DarkDivider = Color(0x14FFFFFF)

    // Toss Blue
    val Blue50 = Color(0xFFE8F3FF)
    val Blue100 = Color(0xFFC9E2FF)
    val Blue200 = Color(0xFF90C2FF)
    val Blue300 = Color(0xFF64A8FF)
    val Blue400 = Color(0xFF4593FC)
    val Blue500 = Color(0xFF3182F6)
    val Blue600 = Color(0xFF2272EB)
    val Blue700 = Color(0xFF1B64DA)
    val Blue800 = Color(0xFF1957C2)
    val Blue900 = Color(0xFF194AA6)

    // Red
    val Red50 = Color(0xFFFFEEEE)
    val Red100 = Color(0xFFFFD4D6)
    val Red200 = Color(0xFFFEAFB4)
    val Red300 = Color(0xFFFB8890)
    val Red400 = Color(0xFFF66570)
    val Red500 = Color(0xFFF04452)
    val Red600 = Color(0xFFE42939)
    val Red700 = Color(0xFFD22030)
    val Red800 = Color(0xFFBC1B2A)
    val Red900 = Color(0xFFA51926)

    // Orange
    val Orange50 = Color(0xFFFFF3E0)
    val Orange100 = Color(0xFFFFE0B0)
    val Orange200 = Color(0xFFFFCD80)
    val Orange300 = Color(0xFFFFBD51)
    val Orange400 = Color(0xFFFFA927)
    val Orange500 = Color(0xFFFE9800)
    val Orange600 = Color(0xFFFB8800)
    val Orange700 = Color(0xFFF57800)
    val Orange800 = Color(0xFFED6700)
    val Orange900 = Color(0xFFE45600)

    // Green & Teal
    val Green500 = Color(0xFF03B26C)
    val Teal500 = Color(0xFF18A5A5)
}

@Immutable
data class TdsColorScheme(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceSubtle: Color,
    val chip: Color,
    val divider: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val brand: Color,
    val brandPressed: Color,
    val brandSoft: Color,
    val brandSoftInk: Color,
    val onBrand: Color,
    val red: Color,
    val redSoft: Color,
    val orange: Color,
    val orangeSoft: Color,
    val green: Color,
    val teal: Color,
    val scrim: Color,
)

val LightTdsColors = TdsColorScheme(
    isDark = false,
    canvas = TdsPalette.Grey100,
    surface = TdsPalette.White,
    surfaceElevated = TdsPalette.White,
    surfaceSubtle = TdsPalette.Grey50,
    chip = TdsPalette.Grey200,
    divider = TdsPalette.Grey200,
    inkPrimary = TdsPalette.Grey900,
    inkSecondary = TdsPalette.Grey700,
    inkMuted = TdsPalette.Grey500,
    brand = TdsPalette.Blue500,
    brandPressed = TdsPalette.Blue600,
    brandSoft = TdsPalette.Blue50,
    brandSoftInk = TdsPalette.Blue700,
    onBrand = TdsPalette.White,
    red = TdsPalette.Red500,
    redSoft = TdsPalette.Red50,
    orange = TdsPalette.Orange500,
    orangeSoft = TdsPalette.Orange50,
    green = TdsPalette.Green500,
    teal = TdsPalette.Teal500,
    scrim = Color(0x7A000000),
)

val DarkTdsColors = TdsColorScheme(
    isDark = true,
    canvas = TdsPalette.DarkCanvas,
    surface = TdsPalette.DarkSurface,
    surfaceElevated = TdsPalette.DarkSurfaceElevated,
    surfaceSubtle = TdsPalette.DarkSurfaceSubtle,
    chip = TdsPalette.DarkChip,
    divider = TdsPalette.DarkDivider,
    inkPrimary = TdsPalette.Grey50,
    inkSecondary = TdsPalette.Grey400,
    inkMuted = TdsPalette.Grey600,
    brand = TdsPalette.Blue500,
    brandPressed = TdsPalette.Blue600,
    brandSoft = Color(0x2E3182F6),
    brandSoftInk = TdsPalette.Blue300,
    onBrand = TdsPalette.White,
    red = TdsPalette.Red500,
    redSoft = Color(0x2EF04452),
    orange = TdsPalette.Orange400,
    orangeSoft = Color(0x2EFE9800),
    green = TdsPalette.Green500,
    teal = TdsPalette.Teal500,
    scrim = Color(0x99000000),
)

val LocalTdsColors = staticCompositionLocalOf { LightTdsColors }
