package com.jwwhangbo.tossfront_custom_launcher.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

object TdsTheme {
    val colors: TdsColorScheme
        @Composable
        @ReadOnlyComposable
        get() = LocalTdsColors.current

    val typography: TdsTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalTdsTypography.current

    val shapes: TdsShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalTdsShapes.current

    val spacing: TdsSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalTdsSpacing.current
}

private fun TdsColorScheme.toMaterialColorScheme() = if (isDark) {
    darkColorScheme(
        primary = brand,
        onPrimary = onBrand,
        primaryContainer = brandSoft,
        onPrimaryContainer = brandSoftInk,
        secondary = teal,
        onSecondary = onBrand,
        background = canvas,
        onBackground = inkPrimary,
        surface = surface,
        onSurface = inkPrimary,
        surfaceVariant = surfaceSubtle,
        onSurfaceVariant = inkSecondary,
        outline = divider,
        error = red,
        onError = onBrand,
        errorContainer = redSoft,
        onErrorContainer = red,
        scrim = scrim,
    )
} else {
    lightColorScheme(
        primary = brand,
        onPrimary = onBrand,
        primaryContainer = brandSoft,
        onPrimaryContainer = brandSoftInk,
        secondary = teal,
        onSecondary = onBrand,
        background = canvas,
        onBackground = inkPrimary,
        surface = surface,
        onSurface = inkPrimary,
        surfaceVariant = surfaceSubtle,
        onSurfaceVariant = inkSecondary,
        outline = divider,
        error = red,
        onError = onBrand,
        errorContainer = redSoft,
        onErrorContainer = red,
        scrim = scrim,
    )
}

@Composable
fun TdsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkTdsColors else LightTdsColors
    val typography = DefaultTdsTypography
    val shapes = DefaultTdsShapes
    val spacing = DefaultTdsSpacing

    CompositionLocalProvider(
        LocalTdsColors provides colors,
        LocalTdsTypography provides typography,
        LocalTdsShapes provides shapes,
        LocalTdsSpacing provides spacing,
    ) {
        MaterialTheme(
            colorScheme = colors.toMaterialColorScheme(),
            typography = typography.toMaterialTypography(),
            shapes = shapes.toMaterialShapes(),
            content = content,
        )
    }
}

@Composable
fun Tossfront_custom_launcherTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    TdsTheme(
        darkTheme = darkTheme,
        content = content,
    )
}
