package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.model.ConnectionStatus
import com.example.model.FeedbackMessageKey
import com.example.model.FeedbackType
import com.example.model.RelayChannelUi
import com.example.model.toPersianDigits
import com.example.ui.theme.DeepNavyBase
import com.example.ui.theme.DeepNavyBottom
import com.example.ui.theme.DeepNavyTop
import com.example.ui.theme.MidnightBorder
import com.example.ui.theme.MidnightBorderSubtle
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MidnightSurfaceElevated
import com.example.ui.theme.RelayElectricBlue
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusConnecting
import com.example.ui.theme.StatusDisconnected
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun RelayControlScreen(
    viewModel: RelayViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var lastFeedbackType by remember { mutableStateOf(FeedbackType.INFO) }
    val context = LocalContext.current

    LaunchedEffect(viewModel.feedback) {
        viewModel.feedback.collect { message ->
            lastFeedbackType = message.type
            val textRes = when (message.key) {
                FeedbackMessageKey.COMMAND_SUCCESS -> R.string.feedback_command_success
                FeedbackMessageKey.COMMAND_FAILED -> R.string.feedback_command_failed
                FeedbackMessageKey.NOT_CONNECTED -> R.string.feedback_not_connected
                FeedbackMessageKey.STATUS_FAILED -> R.string.feedback_status_failed
            }
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = context.getString(textRes),
                duration = SnackbarDuration.Short,
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(DeepNavyTop, DeepNavyBase, DeepNavyBottom),
                ),
            )
            .drawBehind {
                // Subtle architectural radial highlight near top center
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            RelayElectricBlue.copy(alpha = 0.11f),
                            Color.Transparent,
                        ),
                        center = Offset(x = size.width * 0.5f, y = 0f),
                        radius = size.maxDimension * 0.55f,
                    ),
                    radius = size.maxDimension * 0.55f,
                    center = Offset(x = size.width * 0.5f, y = 0f),
                )
            },
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) { data ->
                    SmartHomeSnackbar(
                        message = data.visuals.message,
                        type = lastFeedbackType,
                    )
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 640.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                ) {
                    SmartHomeHeader(connectionStatus = uiState.connectionStatus)

                    Spacer(modifier = Modifier.height(22.dp))

                    ConnectionStatusCard(
                        status = uiState.connectionStatus,
                        hasConfirmedStates = uiState.hasAnyConfirmedState,
                        activeCount = uiState.activeConfirmedCount,
                        onReconnectClick = viewModel::onReconnectClick,
                    )

                    Spacer(modifier = Modifier.height(28.dp))

                    SectionHeader(title = stringResource(R.string.section_relays_title))

                    Spacer(modifier = Modifier.height(14.dp))

                    RelayTwoColumnGrid(
                        relays = uiState.relays,
                        isConnected = uiState.isConnected,
                        onSetRelay = viewModel::onSetRelay,
                        onToggleRelay = viewModel::onToggleRelay,
                    )

                    Spacer(modifier = Modifier.weight(1f, fill = true))
                    Spacer(modifier = Modifier.height(28.dp))

                    AppVersionFooter()
                }
            }
        }
    }
}

@Composable
private fun SmartHomeHeader(
    connectionStatus: ConnectionStatus,
) {
    val dotColor by animateColorAsState(
        targetValue = connectionStatus.indicatorColor(),
        animationSpec = tween(260),
        label = "header_dot_color",
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(52.dp),
            shape = RoundedCornerShape(16.dp),
            color = MidnightSurfaceElevated,
            border = BorderStroke(1.dp, MidnightBorder),
            shadowElevation = 6.dp,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                RelayElectricBlue.copy(alpha = 0.24f),
                                MidnightSurface,
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Home,
                    contentDescription = stringResource(R.string.cd_app_logo),
                    tint = TextPrimary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_title),
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.app_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Minimal live indicator badge mirroring Raspberry Pi link state
        Surface(
            shape = CircleShape,
            color = dotColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, dotColor.copy(alpha = 0.4f)),
        ) {
            Box(
                modifier = Modifier
                    .padding(10.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }
    }
}

@Composable
private fun ConnectionStatusCard(
    status: ConnectionStatus,
    hasConfirmedStates: Boolean,
    activeCount: Int,
    onReconnectClick: () -> Unit,
) {
    val accentColor by animateColorAsState(
        targetValue = status.indicatorColor(),
        animationSpec = tween(280),
        label = "conn_accent_color",
    )

    val isPulsing = status == ConnectionStatus.CONNECTING || status == ConnectionStatus.RECONNECTING
    val infiniteTransition = rememberInfiniteTransition(label = "conn_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "conn_pulse_scale",
    )

    val statusText = when (status) {
        ConnectionStatus.CONNECTED -> stringResource(R.string.connection_connected)
        ConnectionStatus.CONNECTING -> stringResource(R.string.connection_connecting)
        ConnectionStatus.DISCONNECTED -> stringResource(R.string.connection_disconnected)
        ConnectionStatus.RECONNECTING -> stringResource(R.string.connection_reconnecting)
    }

    val statusIcon = when (status) {
        ConnectionStatus.CONNECTED -> Icons.Rounded.Wifi
        ConnectionStatus.DISCONNECTED -> Icons.Rounded.WifiOff
        ConnectionStatus.CONNECTING, ConnectionStatus.RECONNECTING -> Icons.Rounded.Sync
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("connection_status_card"),
        shape = RoundedCornerShape(20.dp),
        color = MidnightSurface,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.30f)),
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.10f),
                            MidnightSurface,
                        ),
                    ),
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(42.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isPulsing) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.16f)),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = stringResource(R.string.cd_connection_status),
                        tint = accentColor,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (status == ConnectionStatus.CONNECTED) {
                    val subtitle = if (hasConfirmedStates) {
                        stringResource(R.string.active_channels_summary, activeCount.toPersianDigits())
                    } else {
                        stringResource(R.string.active_channels_unknown)
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.connection_card_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            AnimatedVisibility(
                visible = status == ConnectionStatus.DISCONNECTED || status == ConnectionStatus.RECONNECTING,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(150)),
            ) {
                FilledTonalButton(
                    onClick = onReconnectClick,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .testTag("reconnect_button"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = accentColor.copy(alpha = 0.16f),
                        contentColor = TextPrimary,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_reconnect),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = TextSecondary,
        )
        Spacer(modifier = Modifier.width(12.dp))
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.dp,
            color = MidnightBorderSubtle,
        )
    }
}

@Composable
private fun RelayTwoColumnGrid(
    relays: List<RelayChannelUi>,
    isConnected: Boolean,
    onSetRelay: (channel: Int, turnOn: Boolean) -> Unit,
    onToggleRelay: (channel: Int) -> Unit,
) {
    val rows = remember(relays) { relays.chunked(2) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                rowItems.forEach { relay ->
                    RelayCard(
                        relay = relay,
                        isConnected = isConnected,
                        onToggle = { turnOn -> onSetRelay(relay.channel, turnOn) },
                        onCardClick = { onToggleRelay(relay.channel) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AppVersionFooter() {
    val versionPersian = remember { BuildConfig.VERSION_NAME.toPersianDigits() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "${stringResource(R.string.app_version_label)} $versionPersian",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
        )
    }
}

@Composable
private fun SmartHomeSnackbar(
    message: String,
    type: FeedbackType,
) {
    val accent = when (type) {
        FeedbackType.SUCCESS -> StatusConnected
        FeedbackType.ERROR -> StatusDisconnected
        FeedbackType.INFO -> RelayElectricBlue
    }
    val icon = when (type) {
        FeedbackType.SUCCESS -> Icons.Rounded.CheckCircle
        FeedbackType.ERROR -> Icons.Rounded.ErrorOutline
        FeedbackType.INFO -> Icons.Rounded.CheckCircle
    }

    Snackbar(
        shape = RoundedCornerShape(16.dp),
        containerColor = MidnightSurfaceElevated,
        contentColor = TextPrimary,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(19.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
            )
        }
    }
}

private fun ConnectionStatus.indicatorColor(): Color = when (this) {
    ConnectionStatus.CONNECTED -> StatusConnected
    ConnectionStatus.CONNECTING, ConnectionStatus.RECONNECTING -> StatusConnecting
    ConnectionStatus.DISCONNECTED -> StatusDisconnected
}
