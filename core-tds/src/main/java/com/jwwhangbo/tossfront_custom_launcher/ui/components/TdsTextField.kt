package com.jwwhangbo.tossfront_custom_launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme

/**
 * TDS rounded text input (single-line, search, or multi-line monospace pattern editor).
 */
@Composable
fun TdsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    monospace: Boolean = false,
    leadingIcon: TdsIconAsset? = null,
    containerColor: Color = TdsTheme.colors.surfaceSubtle,
    showBorder: Boolean = true,
    cornerRadius: Dp = 12.dp,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    TdsTextFieldImpl(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        placeholder = placeholder,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        monospace = monospace,
        leadingIconContent = leadingIcon?.let { asset ->
            {
                TdsIcon(
                    icon = asset,
                    contentDescription = null,
                    size = 18.dp,
                    tint = TdsTheme.colors.inkMuted,
                )
            }
        },
        containerColor = containerColor,
        showBorder = showBorder,
        cornerRadius = cornerRadius,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
    )
}

@Composable
fun TdsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    leadingIcon: Painter,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    monospace: Boolean = false,
    containerColor: Color = TdsTheme.colors.surfaceSubtle,
    showBorder: Boolean = true,
    cornerRadius: Dp = 12.dp,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    TdsTextFieldImpl(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        placeholder = placeholder,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        monospace = monospace,
        leadingIconContent = {
            TdsIcon(
                painter = leadingIcon,
                contentDescription = null,
                size = 18.dp,
                tint = TdsTheme.colors.inkMuted,
            )
        },
        containerColor = containerColor,
        showBorder = showBorder,
        cornerRadius = cornerRadius,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
    )
}

@Composable
fun TdsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    leadingIcon: ImageVector,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    monospace: Boolean = false,
    containerColor: Color = TdsTheme.colors.surfaceSubtle,
    showBorder: Boolean = true,
    cornerRadius: Dp = 12.dp,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    TdsTextFieldImpl(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        placeholder = placeholder,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        monospace = monospace,
        leadingIconContent = {
            TdsIcon(
                imageVector = leadingIcon,
                contentDescription = null,
                size = 18.dp,
                tint = TdsTheme.colors.inkMuted,
            )
        },
        containerColor = containerColor,
        showBorder = showBorder,
        cornerRadius = cornerRadius,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
    )
}

@Composable
private fun TdsTextFieldImpl(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier,
    placeholder: String,
    singleLine: Boolean,
    minLines: Int,
    maxLines: Int,
    monospace: Boolean,
    leadingIconContent: (@Composable () -> Unit)?,
    containerColor: Color,
    showBorder: Boolean,
    cornerRadius: Dp,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    visualTransformation: VisualTransformation,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val baseStyle = if (monospace) {
        TdsTheme.typography.t7.copy(
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            lineHeight = 20.sp,
        )
    } else {
        TdsTheme.typography.t6
    }

    val borderModifier = if (showBorder) {
        Modifier.border(width = 1.dp, color = TdsTheme.colors.divider, shape = shape)
    } else {
        Modifier
    }

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        textStyle = baseStyle.copy(color = TdsTheme.colors.inkPrimary),
        cursorBrush = SolidColor(TdsTheme.colors.brand),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor)
            .then(borderModifier),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (leadingIconContent != null) {
                    leadingIconContent()
                }
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            style = baseStyle,
                            color = TdsTheme.colors.inkMuted,
                        )
                    }
                    innerTextField()
                }
            }
        },
    )
}

@TdsComponentPreview
@Composable
private fun TdsTextFieldPreview() {
    TdsTheme {
        Column(
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TdsTextField(
                value = "거실 조명",
                onValueChange = {},
                placeholder = "예: 거실 조명",
            )
            TdsTextField(
                value = "",
                onValueChange = {},
                placeholder = "기기 이름 또는 방 검색",
                leadingIcon = TdsIconAsset.Search,
                containerColor = TdsTheme.colors.surface,
                showBorder = false,
                cornerRadius = 14.dp,
            )
            TdsTextField(
                value = "light.*\n/^light\\.living_.*/",
                onValueChange = {},
                placeholder = "예: light.*",
                singleLine = false,
                minLines = 3,
                monospace = true,
            )
        }
    }
}
