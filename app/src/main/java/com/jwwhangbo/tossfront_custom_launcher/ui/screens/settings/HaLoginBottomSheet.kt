package com.jwwhangbo.tossfront_custom_launcher.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.R
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsBadgeTone
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButtonVariant
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCircleIconButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsComponentPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconAsset
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsStatusBadge
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsTextField
import com.jwwhangbo.tossfront_custom_launcher.ui.model.WireframeSampleData
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tdsPressable

/**
 * 2-step Home Assistant connection ModalBottomSheet (mDNS / URL input -> OAuth2 authorize mock).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HaLoginBottomSheet(
    initialServerUrl: String,
    onDismiss: () -> Unit,
    onCompleteLogin: (serverUrl: String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = TdsTheme.shapes.sheet,
        containerColor = TdsTheme.colors.surfaceElevated,
        scrimColor = TdsTheme.colors.scrim,
        dragHandle = null,
    ) {
        HaLoginSheetContent(
            initialServerUrl = initialServerUrl,
            onDismiss = onDismiss,
            onCompleteLogin = onCompleteLogin,
            modifier = Modifier.navigationBarsPadding(),
        )
    }
}

@Composable
internal fun HaLoginSheetContent(
    initialServerUrl: String,
    onDismiss: () -> Unit,
    onCompleteLogin: (serverUrl: String) -> Unit,
    modifier: Modifier = Modifier,
    initialStep: Int = 1,
) {
    var step by rememberSaveable { mutableIntStateOf(initialStep) }
    var serverUrl by rememberSaveable { mutableStateOf(initialServerUrl) }
    var username by rememberSaveable { mutableStateOf("lg") }
    var password by rememberSaveable { mutableStateOf("password1234") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(TdsTheme.colors.surfaceElevated)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Drag handle (40x5dp)
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(5.dp)
                .clip(TdsTheme.shapes.pill)
                .background(TdsTheme.colors.chip)
                .align(Alignment.CenterHorizontally),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(
                        if (step == 1) R.string.ha_login_step1_label else R.string.ha_login_step2_label,
                    ),
                    style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = TdsTheme.colors.brand,
                )
                Text(
                    text = stringResource(
                        if (step == 1) R.string.ha_login_step1_title else R.string.ha_login_step2_title,
                    ),
                    style = TdsTheme.typography.t4,
                    color = TdsTheme.colors.inkPrimary,
                )
            }

            TdsCircleIconButton(
                icon = TdsIconAsset.Close,
                contentDescription = stringResource(R.string.action_close),
                onClick = onDismiss,
                size = 32.dp,
                iconSize = 16.dp,
                containerColor = TdsTheme.colors.chip,
                contentColor = TdsTheme.colors.inkSecondary,
            )
        }

        if (step == 1) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = stringResource(R.string.ha_login_discovered_caption),
                    style = TdsTheme.typography.t7,
                    color = TdsTheme.colors.inkMuted,
                )

                // Discovered Server (mDNS) card
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tdsPressable(role = Role.Button) {
                            serverUrl = WireframeSampleData.DefaultServerUrl
                        }
                        .clip(TdsTheme.shapes.lg)
                        .background(TdsTheme.colors.surfaceSubtle)
                        .border(
                            width = 1.5.dp,
                            color = TdsTheme.colors.brand,
                            shape = TdsTheme.shapes.lg,
                        )
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = WireframeSampleData.DefaultServerName,
                            style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                            color = TdsTheme.colors.inkPrimary,
                        )
                        Text(
                            text = WireframeSampleData.DefaultServerUrl,
                            style = TdsTheme.typography.t7.copy(
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = TdsTheme.colors.inkMuted,
                        )
                    }
                    TdsStatusBadge(
                        text = stringResource(R.string.ha_login_discovered_badge),
                        tone = TdsBadgeTone.Brand,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.ha_login_manual_url_label),
                        style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.SemiBold),
                        color = TdsTheme.colors.inkSecondary,
                    )
                    TdsTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        placeholder = stringResource(R.string.ha_login_manual_url_placeholder),
                        monospace = true,
                    )
                }

                TdsButton(
                    text = stringResource(R.string.ha_login_continue_cta),
                    onClick = { step = 2 },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(TdsTheme.shapes.lg)
                        .background(TdsTheme.colors.surfaceSubtle)
                        .border(1.dp, TdsTheme.colors.divider, TdsTheme.shapes.lg)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.ha_login_oauth_header),
                        style = TdsTheme.typography.t7.copy(
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = TdsTheme.colors.inkMuted,
                    )
                    HorizontalDivider(thickness = 1.dp, color = TdsTheme.colors.divider)
                    Text(
                        text = stringResource(R.string.ha_login_oauth_prompt),
                        style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.SemiBold),
                        color = TdsTheme.colors.inkPrimary,
                    )
                    TdsTextField(
                        value = username,
                        onValueChange = { username = it },
                        placeholder = stringResource(R.string.ha_login_username_placeholder),
                        containerColor = TdsTheme.colors.surface,
                    )
                    TdsTextField(
                        value = password,
                        onValueChange = { password = it },
                        placeholder = stringResource(R.string.ha_login_password_placeholder),
                        containerColor = TdsTheme.colors.surface,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TdsButton(
                        text = stringResource(R.string.action_previous),
                        onClick = { step = 1 },
                        variant = TdsButtonVariant.Weak,
                        modifier = Modifier.weight(1f),
                    )
                    TdsButton(
                        text = stringResource(R.string.ha_login_approve_cta),
                        onClick = { onCompleteLogin(serverUrl) },
                        variant = TdsButtonVariant.Fill,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
    }
}

@TdsComponentPreview
@Composable
private fun HaLoginStep1Preview() {
    TdsTheme {
        HaLoginSheetContent(
            initialServerUrl = WireframeSampleData.DefaultServerUrl,
            onDismiss = {},
            onCompleteLogin = {},
            initialStep = 1,
        )
    }
}

@TdsComponentPreview
@Composable
private fun HaLoginStep2Preview() {
    TdsTheme {
        HaLoginSheetContent(
            initialServerUrl = WireframeSampleData.DefaultServerUrl,
            onDismiss = {},
            onCompleteLogin = {},
            initialStep = 2,
        )
    }
}
