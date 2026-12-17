package com.jwwhangbo.tossfront_custom_launcher.ui.screens.settings

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.jwwhangbo.tossfront_custom_launcher.R
import com.jwwhangbo.tossfront_custom_launcher.ha.model.DiscoveredServer
import com.jwwhangbo.tossfront_custom_launcher.ha.model.DiscoveryState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaAuthException
import com.jwwhangbo.tossfront_custom_launcher.ha.model.OAuthPrompt
import com.jwwhangbo.tossfront_custom_launcher.ha.model.SavedServer
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsBadgeTone
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButtonVariant
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCircleIconButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsComponentPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconAsset
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsStatusBadge
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsTextField
import com.jwwhangbo.tossfront_custom_launcher.ui.model.WireframeSampleData
import com.jwwhangbo.tossfront_custom_launcher.ui.model.formatAuthError
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tdsPressable
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 2-step Home Assistant connection ModalBottomSheet:
 * 1) mDNS server discovery + manual LAN URL entry
 * 2) In-app OAuth2 WebView with loopback + redirect URI interception
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HaLoginBottomSheet(
    initialServerUrl: String,
    discoveryState: DiscoveryState,
    autoStartDiscovery: Boolean,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onStartOAuthSignIn: suspend (serverUrl: String, mdnsUuid: String?, initialName: String?) -> Result<OAuthPrompt>,
    onAwaitOAuthCompletion: suspend () -> Result<SavedServer>,
    onCompleteOAuthFromCallbackUri: suspend (String) -> Result<SavedServer>,
    onCancelOAuthSignIn: () -> Unit,
    onDismiss: () -> Unit,
    onLoginSuccess: (SavedServer) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    DisposableEffect(Unit) {
        onDispose {
            onStopDiscovery()
            onCancelOAuthSignIn()
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            onCancelOAuthSignIn()
            onStopDiscovery()
            onDismiss()
        },
        sheetState = sheetState,
        shape = TdsTheme.shapes.sheet,
        containerColor = TdsTheme.colors.surfaceElevated,
        scrimColor = TdsTheme.colors.scrim,
        dragHandle = null,
    ) {
        HaLoginSheetContent(
            initialServerUrl = initialServerUrl,
            discoveryState = discoveryState,
            autoStartDiscovery = autoStartDiscovery,
            onStartDiscovery = onStartDiscovery,
            onStopDiscovery = onStopDiscovery,
            onStartOAuthSignIn = onStartOAuthSignIn,
            onAwaitOAuthCompletion = onAwaitOAuthCompletion,
            onCompleteOAuthFromCallbackUri = onCompleteOAuthFromCallbackUri,
            onCancelOAuthSignIn = onCancelOAuthSignIn,
            onDismiss = {
                onCancelOAuthSignIn()
                onStopDiscovery()
                onDismiss()
            },
            onLoginSuccess = onLoginSuccess,
            modifier = Modifier.navigationBarsPadding(),
        )
    }
}

@Composable
internal fun HaLoginSheetContent(
    initialServerUrl: String,
    discoveryState: DiscoveryState,
    autoStartDiscovery: Boolean,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onStartOAuthSignIn: suspend (serverUrl: String, mdnsUuid: String?, initialName: String?) -> Result<OAuthPrompt>,
    onAwaitOAuthCompletion: suspend () -> Result<SavedServer>,
    onCompleteOAuthFromCallbackUri: suspend (String) -> Result<SavedServer>,
    onCancelOAuthSignIn: () -> Unit,
    onDismiss: () -> Unit,
    onLoginSuccess: (SavedServer) -> Unit,
    modifier: Modifier = Modifier,
) {
    val coroutineScope = rememberCoroutineScope()
    var serverUrl by rememberSaveable { mutableStateOf(initialServerUrl) }
    var selectedDiscovered by remember { mutableStateOf<DiscoveredServer?>(null) }
    var activePrompt by remember { mutableStateOf<OAuthPrompt?>(null) }
    var isStartingOAuth by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var awaitJob by remember { mutableStateOf<Job?>(null) }
    var completed by remember { mutableStateOf(false) }

    LaunchedEffect(autoStartDiscovery) {
        if (autoStartDiscovery) {
            onStartDiscovery()
        }
    }

    fun handleOAuthResult(result: Result<SavedServer>) {
        if (completed) return
        result.onSuccess { server ->
            completed = true
            awaitJob?.cancel()
            awaitJob = null
            activePrompt = null
            errorMessage = null
            onLoginSuccess(server)
        }.onFailure { error ->
            if (error is HaAuthException.Cancelled) return@onFailure
            awaitJob?.cancel()
            awaitJob = null
            activePrompt = null
            errorMessage = formatAuthError(error)
        }
    }

    fun beginSignIn(url: String, mdnsUuid: String?, initialName: String?) {
        if (isStartingOAuth) return
        val trimmed = url.trim()
        if (trimmed.isEmpty()) {
            errorMessage = "서버 주소를 입력하거나 검색된 서버를 선택해 주세요."
            return
        }
        errorMessage = null
        completed = false
        isStartingOAuth = true
        onStopDiscovery()

        coroutineScope.launch {
            val promptResult = onStartOAuthSignIn(trimmed, mdnsUuid, initialName)
            isStartingOAuth = false
            promptResult.onSuccess { prompt ->
                activePrompt = prompt
                awaitJob?.cancel()
                awaitJob = coroutineScope.launch {
                    val completionResult = onAwaitOAuthCompletion()
                    handleOAuthResult(completionResult)
                }
            }.onFailure { error ->
                errorMessage = formatAuthError(error)
            }
        }
    }

    val isStep2 = activePrompt != null
    val discoveredServers = when (discoveryState) {
        is DiscoveryState.Scanning -> discoveryState.servers
        is DiscoveryState.Completed -> discoveryState.servers
        else -> emptyList()
    }
    val isScanning = discoveryState is DiscoveryState.Scanning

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
                        if (!isStep2) R.string.ha_login_step1_label else R.string.ha_login_step2_label,
                    ),
                    style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = TdsTheme.colors.brand,
                )
                Text(
                    text = stringResource(
                        if (!isStep2) R.string.ha_login_step1_title else R.string.ha_login_step2_title,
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

        if (errorMessage != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(TdsTheme.colors.redSoft)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = TdsTheme.typography.t7.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = TdsTheme.colors.red,
                )
            }
        }

        if (!isStep2) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.ha_login_discovered_caption),
                            style = TdsTheme.typography.t7,
                            color = TdsTheme.colors.inkMuted,
                        )
                        if (isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = TdsTheme.colors.brand,
                            )
                        }
                    }

                    Text(
                        text = stringResource(
                            if (isScanning) R.string.ha_login_scanning_action else R.string.ha_login_scan_again,
                        ),
                        style = TdsTheme.typography.t7.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = if (isScanning) TdsTheme.colors.inkMuted else TdsTheme.colors.brand,
                        modifier = Modifier
                            .clip(TdsTheme.shapes.sm)
                            .tdsPressable(enabled = !isScanning, role = Role.Button, onClick = onStartDiscovery)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }

                when {
                    discoveredServers.isNotEmpty() -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            discoveredServers.forEach { server ->
                                val isSelected = selectedDiscovered?.serverId == server.serverId ||
                                    serverUrl.trim() == server.baseUrl
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .tdsPressable(role = Role.Button) {
                                            selectedDiscovered = server
                                            serverUrl = server.baseUrl
                                            beginSignIn(
                                                url = server.baseUrl,
                                                mdnsUuid = server.mdnsUuid,
                                                initialName = server.locationName,
                                            )
                                        }
                                        .clip(TdsTheme.shapes.lg)
                                        .background(TdsTheme.colors.surfaceSubtle)
                                        .border(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) TdsTheme.colors.brand else TdsTheme.colors.divider,
                                            shape = TdsTheme.shapes.lg,
                                        )
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = server.locationName,
                                            style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                                            color = TdsTheme.colors.inkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = buildString {
                                                append(server.baseUrl)
                                                server.version?.takeIf { it.isNotBlank() }?.let {
                                                    append(" · v")
                                                    append(it)
                                                }
                                            },
                                            style = TdsTheme.typography.t7.copy(
                                                fontSize = 12.sp,
                                                fontFamily = FontFamily.Monospace,
                                            ),
                                            color = TdsTheme.colors.inkMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    TdsStatusBadge(
                                        text = stringResource(R.string.ha_login_discovered_badge),
                                        tone = TdsBadgeTone.Brand,
                                        modifier = Modifier.padding(start = 8.dp),
                                    )
                                }
                            }
                        }
                    }

                    discoveryState is DiscoveryState.Failed -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(TdsTheme.shapes.lg)
                                .background(TdsTheme.colors.surfaceSubtle)
                                .padding(14.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.ha_login_discovery_failed_format, discoveryState.reason),
                                style = TdsTheme.typography.t7,
                                color = TdsTheme.colors.inkMuted,
                            )
                        }
                    }

                    else -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(TdsTheme.shapes.lg)
                                .background(TdsTheme.colors.surfaceSubtle)
                                .padding(14.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    if (isScanning) R.string.ha_login_scanning_caption else R.string.ha_login_no_servers_found,
                                ),
                                style = TdsTheme.typography.t7,
                                color = TdsTheme.colors.inkMuted,
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.ha_login_manual_url_label),
                        style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.SemiBold),
                        color = TdsTheme.colors.inkSecondary,
                    )
                    TdsTextField(
                        value = serverUrl,
                        onValueChange = {
                            serverUrl = it
                            if (selectedDiscovered?.baseUrl != it.trim()) {
                                selectedDiscovered = null
                            }
                        },
                        placeholder = stringResource(R.string.ha_login_manual_url_placeholder),
                        monospace = true,
                    )
                }

                TdsButton(
                    text = stringResource(
                        if (isStartingOAuth) R.string.ha_login_starting_cta else R.string.ha_login_continue_cta,
                    ),
                    onClick = {
                        beginSignIn(
                            url = serverUrl,
                            mdnsUuid = selectedDiscovered?.mdnsUuid,
                            initialName = selectedDiscovered?.locationName,
                        )
                    },
                    enabled = !isStartingOAuth && serverUrl.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            val prompt = activePrompt!!
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = prompt.authorizeUrl.substringBefore('?'),
                    style = TdsTheme.typography.t7.copy(
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = TdsTheme.colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                OAuthWebViewBox(
                    authorizeUrl = prompt.authorizeUrl,
                    redirectUriPrefix = prompt.redirectUri,
                    onInterceptCallbackUri = { callbackUri ->
                        coroutineScope.launch {
                            val result = onCompleteOAuthFromCallbackUri(callbackUri)
                            handleOAuthResult(result)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp)
                        .clip(TdsTheme.shapes.lg)
                        .border(1.dp, TdsTheme.colors.divider, TdsTheme.shapes.lg),
                )

                TdsButton(
                    text = stringResource(R.string.action_previous),
                    onClick = {
                        awaitJob?.cancel()
                        awaitJob = null
                        onCancelOAuthSignIn()
                        activePrompt = null
                    },
                    variant = TdsButtonVariant.Weak,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun OAuthWebViewBox(
    authorizeUrl: String,
    redirectUriPrefix: String,
    onInterceptCallbackUri: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean {
                        val url = request?.url?.toString() ?: return false
                        if (url.startsWith(redirectUriPrefix) || url.startsWith("http://127.0.0.1")) {
                            onInterceptCallbackUri(url)
                            return true
                        }
                        return false
                    }
                }
                loadUrl(authorizeUrl)
            }
        },
        update = { webView ->
            if (webView.url == null) {
                webView.loadUrl(authorizeUrl)
            }
        },
    )
}

@TdsComponentPreview
@Composable
private fun HaLoginStep1Preview() {
    TdsTheme {
        HaLoginSheetContent(
            initialServerUrl = WireframeSampleData.DefaultServerUrl,
            discoveryState = DiscoveryState.Completed(
                servers = listOf(
                    DiscoveredServer(
                        serverId = "preview-1",
                        mdnsUuid = "uuid-1",
                        locationName = WireframeSampleData.DefaultServerName,
                        baseUrl = WireframeSampleData.DefaultServerUrl,
                        version = "2026.2.0",
                    ),
                ),
            ),
            autoStartDiscovery = false,
            onStartDiscovery = {},
            onStopDiscovery = {},
            onStartOAuthSignIn = { _, _, _ -> Result.failure(IllegalStateException()) },
            onAwaitOAuthCompletion = { Result.failure(IllegalStateException()) },
            onCompleteOAuthFromCallbackUri = { Result.failure(IllegalStateException()) },
            onCancelOAuthSignIn = {},
            onDismiss = {},
            onLoginSuccess = {},
        )
    }
}

@TdsComponentPreview
@Composable
private fun HaLoginScanningPreview() {
    TdsTheme {
        HaLoginSheetContent(
            initialServerUrl = "",
            discoveryState = DiscoveryState.Scanning(servers = emptyList()),
            autoStartDiscovery = false,
            onStartDiscovery = {},
            onStopDiscovery = {},
            onStartOAuthSignIn = { _, _, _ -> Result.failure(IllegalStateException()) },
            onAwaitOAuthCompletion = { Result.failure(IllegalStateException()) },
            onCompleteOAuthFromCallbackUri = { Result.failure(IllegalStateException()) },
            onCancelOAuthSignIn = {},
            onDismiss = {},
            onLoginSuccess = {},
        )
    }
}

@TdsComponentPreview
@Composable
private fun HaLoginDiscoveryFailedPreview() {
    TdsTheme {
        HaLoginSheetContent(
            initialServerUrl = "http://192.168.0.10:8123",
            discoveryState = DiscoveryState.Failed(reason = "로컬 네트워크 검색 시간 초과"),
            autoStartDiscovery = false,
            onStartDiscovery = {},
            onStopDiscovery = {},
            onStartOAuthSignIn = { _, _, _ -> Result.failure(IllegalStateException()) },
            onAwaitOAuthCompletion = { Result.failure(IllegalStateException()) },
            onCompleteOAuthFromCallbackUri = { Result.failure(IllegalStateException()) },
            onCancelOAuthSignIn = {},
            onDismiss = {},
            onLoginSuccess = {},
        )
    }
}
