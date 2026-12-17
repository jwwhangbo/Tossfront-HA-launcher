package com.jwwhangbo.tossfront_custom_launcher.ui.components

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Preview

/**
 * Multi-preview locked to Toss Front 1st Gen's 5:8 portrait aspect ratio (800x1280 -> 400x640dp)
 * in both Light and Dark themes.
 */
@Preview(
    name = "Light (Toss Front)",
    showBackground = true,
    widthDp = 400,
    heightDp = 640,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "Dark (Toss Front)",
    showBackground = true,
    widthDp = 400,
    heightDp = 640,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
annotation class TossFrontScreenPreview

/**
 * Multi-preview for standalone TDS components in Light and Dark themes.
 */
@Preview(
    name = "Light",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
annotation class TdsComponentPreview
