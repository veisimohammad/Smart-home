package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.RelayChannelUi
import com.example.model.RelayState
import com.example.model.toPersianDigits
import com.example.ui.theme.MidnightBorder
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MidnightSurfaceElevated
import com.example.ui.theme.StatusRelayOff
import com.example.ui.theme.StatusRelayOn
import com.example.ui.theme.SwitchDisabledThumb
import com.example.ui.theme.SwitchDisabledTrack
import com.example.ui.theme.SwitchOffThumb
import com.example.ui.theme.SwitchOffTrack
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.toColor

@Composable
fun RelayCard(
    relay: RelayChannelUi,
    isConnected: Boolean,
    onToggle: (Boolean) -> Unit,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accentColor = relay.accent.toColor()
    val isOn = isConnected && relay.confirmedState == RelayState.ON
    val isInteractive = isConnected && !relay.isPending && relay.confirmedState != RelayState.UNKNOWN
    val relayName = relayNameForChannel(relay.channel)
    val channelLabel = stringResource(R.string.channel_label_format, relay.channel.toPersianDigits())

    val glowAlpha by animateFloatAsState(
        targetValue = if (isOn) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "relay_glow_${relay.channel}",
    )

    val cardAlpha by animateFloatAsState(
        targetValue = if (isConnected) 1f else 0.72f,
        animationSpec = tween(durationMillis = 240),
        label = "relay_alpha_${relay.channel}",
    )

    val borderColor by animateColorAsState(
        targetValue = when {
            relay.isPending && isConnected -> accentColor.copy(alpha = 0.55f)
            isOn -> accentColor.copy(alpha = 0.50f)
            else -> MidnightBorder.copy(alpha = 0.75f)
        },
        animationSpec = tween(durationMillis = 250),
        label = "relay_border_${relay.channel}",
    )

    val iconBgColor by animateColorAsState(
        targetValue = if (isOn) accentColor.copy(alpha = 0.18f) else MidnightSurfaceElevated,
        animationSpec = tween(durationMillis = 240),
        label = "relay_icon_bg_${relay.channel}",
    )

    val iconTint by animateColorAsState(
        targetValue = if (isOn) accentColor else TextSecondary,
        animationSpec = tween(durationMillis = 240),
        label = "relay_icon_tint_${relay.channel}",
    )

    val cardShape = RoundedCornerShape(24.dp)

    Surface(
        modifier = modifier
            .alpha(cardAlpha)
            .shadow(
                elevation = if (isOn) 12.dp else 4.dp,
                shape = cardShape,
                ambientColor = if (isOn) accentColor.copy(alpha = 0.35f) else Color.Black,
                spotColor = if (isOn) accentColor.copy(alpha = 0.35f) else Color.Black,
            )
            .clip(cardShape)
            .clickable(
                enabled = isInteractive,
                role = Role.Switch,
                onClickLabel = relayName,
                onClick = onCardClick,
            )
            .testTag("relay_card_${relay.channel}"),
        shape = cardShape,
        color = MidnightSurface,
        border = BorderStroke(width = if (isOn || relay.isPending) 1.25.dp else 1.dp, color = borderColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 186.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MidnightSurfaceElevated.copy(alpha = if (isOn) 0.95f else 0.72f),
                            MidnightSurface,
                        ),
                    ),
                )
                .drawBehind {
                    if (glowAlpha > 0.01f) {
                        // Controlled radial glow near the illuminated bulb icon (top-right in RTL)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.22f * glowAlpha),
                                    accentColor.copy(alpha = 0.06f * glowAlpha),
                                    Color.Transparent,
                                ),
                                center = Offset(x = size.width * 0.78f, y = size.height * 0.22f),
                                radius = size.maxDimension * 0.75f,
                            ),
                            radius = size.maxDimension * 0.75f,
                            center = Offset(x = size.width * 0.78f, y = size.height * 0.22f),
                        )
                    }
                }
                .padding(16.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Top Row: Bulb Icon + Modern Toggle Switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(iconBgColor)
                            .drawBehind {
                                if (glowAlpha > 0.01f) {
                                    drawCircle(
                                        color = accentColor.copy(alpha = 0.14f * glowAlpha),
                                        radius = size.minDimension * 0.52f,
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isOn) Icons.Rounded.Lightbulb else Icons.Outlined.Lightbulb,
                            contentDescription = stringResource(R.string.cd_relay_bulb, relayName),
                            tint = iconTint,
                            modifier = Modifier.size(26.dp),
                        )
                    }

                    val toggleCd = stringResource(R.string.cd_relay_toggle, relayName)
                    Switch(
                        checked = isOn,
                        onCheckedChange = { requested -> onToggle(requested) },
                        enabled = isInteractive,
                        modifier = Modifier
                            .semantics { contentDescription = toggleCd }
                            .testTag("relay_toggle_${relay.channel}"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = accentColor,
                            checkedBorderColor = accentColor,
                            uncheckedThumbColor = SwitchOffThumb,
                            uncheckedTrackColor = SwitchOffTrack,
                            uncheckedBorderColor = MidnightBorder,
                            disabledCheckedThumbColor = Color.White.copy(alpha = 0.75f),
                            disabledCheckedTrackColor = accentColor.copy(alpha = 0.45f),
                            disabledCheckedBorderColor = Color.Transparent,
                            disabledUncheckedThumbColor = SwitchDisabledThumb,
                            disabledUncheckedTrackColor = SwitchDisabledTrack,
                            disabledUncheckedBorderColor = MidnightBorder.copy(alpha = 0.4f),
                        ),
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Channel Number Badge + Relay Title
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = channelLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOn) accentColor.copy(alpha = 0.92f) else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = relayName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (isConnected) TextPrimary else TextPrimary.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Bottom Status Row: Confirmed State or Pending Indicator
                RelayStatusRow(
                    state = if (isConnected) relay.confirmedState else RelayState.UNKNOWN,
                    isPending = isConnected && relay.isPending,
                    accentColor = accentColor,
                )
            }
        }
    }
}

@Composable
private fun RelayStatusRow(
    state: RelayState,
    isPending: Boolean,
    accentColor: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    isPending -> accentColor.copy(alpha = 0.12f)
                    state == RelayState.ON -> StatusRelayOn.copy(alpha = 0.12f)
                    else -> Color.White.copy(alpha = 0.04f)
                },
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isPending) {
            CircularProgressIndicator(
                modifier = Modifier.size(13.dp),
                strokeWidth = 2.dp,
                color = accentColor,
                trackColor = accentColor.copy(alpha = 0.25f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.relay_state_pending),
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            val (dotColor, textColor, label) = when (state) {
                RelayState.ON -> Triple(
                    StatusRelayOn,
                    StatusRelayOn,
                    stringResource(R.string.relay_state_on),
                )
                RelayState.OFF -> Triple(
                    StatusRelayOff.copy(alpha = 0.65f),
                    StatusRelayOff,
                    stringResource(R.string.relay_state_off),
                )
                RelayState.UNKNOWN -> Triple(
                    TextMuted.copy(alpha = 0.7f),
                    TextMuted,
                    stringResource(R.string.relay_state_unknown),
                )
            }

            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (state == RelayState.ON) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun relayNameForChannel(channel: Int): String = when (channel) {
    1 -> stringResource(R.string.relay_name_1)
    2 -> stringResource(R.string.relay_name_2)
    3 -> stringResource(R.string.relay_name_3)
    4 -> stringResource(R.string.relay_name_4)
    else -> stringResource(R.string.channel_label_format, channel.toPersianDigits())
}
