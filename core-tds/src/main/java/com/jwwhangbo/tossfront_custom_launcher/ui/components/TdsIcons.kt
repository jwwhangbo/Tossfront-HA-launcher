package com.jwwhangbo.tossfront_custom_launcher.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jwwhangbo.tossfront_custom_launcher.core.tds.R
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme

/**
 * Wireframe stroke SVG icons imported as Android vector drawables.
 */
enum class TdsIconAsset(@param:DrawableRes val drawableRes: Int) {
    Home(R.drawable.ic_tds_home),
    Bolt(R.drawable.ic_tds_bolt),
    Settings(R.drawable.ic_tds_settings),
    Bulb(R.drawable.ic_tds_bulb),
    Sun(R.drawable.ic_tds_sun),
    Moon(R.drawable.ic_tds_moon),
    Generic(R.drawable.ic_tds_generic),
    Fan(R.drawable.ic_tds_fan),
    Plug(R.drawable.ic_tds_plug),
    Power(R.drawable.ic_tds_power),
    Plus(R.drawable.ic_tds_plus),
    ChevronLeft(R.drawable.ic_tds_chevron_left),
    Edit(R.drawable.ic_tds_edit),
    Search(R.drawable.ic_tds_search),
    Check(R.drawable.ic_tds_check),
    Close(R.drawable.ic_tds_close),
}

@Composable
fun TdsIcon(
    icon: TdsIconAsset,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = TdsTheme.colors.inkPrimary,
) {
    TdsIcon(
        painter = painterResource(icon.drawableRes),
        contentDescription = contentDescription,
        modifier = modifier,
        size = size,
        tint = tint,
    )
}

@Composable
fun TdsIcon(
    painter: Painter,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = TdsTheme.colors.inkPrimary,
) {
    Icon(
        painter = painter,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size),
    )
}

@Composable
fun TdsIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = TdsTheme.colors.inkPrimary,
) {
    Icon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@TdsComponentPreview
@Composable
private fun TdsIconsGalleryPreview() {
    TdsTheme {
        FlowRow(
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TdsIconAsset.entries.forEach { asset ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .background(TdsTheme.colors.surface, TdsTheme.shapes.md)
                        .padding(10.dp),
                ) {
                    TdsIcon(
                        icon = asset,
                        contentDescription = asset.name,
                        tint = TdsTheme.colors.inkPrimary,
                    )
                    Text(
                        text = asset.name,
                        style = TdsTheme.typography.t7,
                        color = TdsTheme.colors.inkMuted,
                    )
                }
            }
        }
    }
}
