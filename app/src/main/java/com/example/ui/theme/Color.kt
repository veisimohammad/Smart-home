package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.model.RelayAccent

// Core Deep Navy & Midnight Blue Surfaces
val DeepNavyTop = Color(0xFF060C18)
val DeepNavyBase = Color(0xFF0A1324)
val DeepNavyBottom = Color(0xFF0D192F)
val MidnightSurface = Color(0xFF111E35)
val MidnightSurfaceElevated = Color(0xFF162642)
val MidnightSurfacePressed = Color(0xFF1B2E4E)
val MidnightBorder = Color(0xFF213557)
val MidnightBorderSubtle = Color(0xFF192944)

// Typography Colors
val TextPrimary = Color(0xFFF3F6FC)
val TextSecondary = Color(0xFF94A3B8)
val TextMuted = Color(0xFF64748B)

// Semantic Status Colors
val StatusConnected = Color(0xFF22C55E)
val StatusConnecting = Color(0xFFF59E0B)
val StatusDisconnected = Color(0xFFEF4444)
val StatusRelayOn = Color(0xFF22C55E)
val StatusRelayOff = Color(0xFF8A99B5)

// Four Distinct Relay Accent Colors
val RelayAmber = Color(0xFFF59E0B)
val RelayElectricBlue = Color(0xFF3B82F6)
val RelayViolet = Color(0xFF8B5CF6)
val RelayEmerald = Color(0xFF10B981)

// Switch Neutral Colors
val SwitchOffTrack = Color(0xFF1E2D47)
val SwitchOffThumb = Color(0xFF7B8CA8)
val SwitchDisabledTrack = Color(0xFF152035)
val SwitchDisabledThumb = Color(0xFF475569)

fun RelayAccent.toColor(): Color = when (this) {
    RelayAccent.AMBER -> RelayAmber
    RelayAccent.ELECTRIC_BLUE -> RelayElectricBlue
    RelayAccent.VIOLET -> RelayViolet
    RelayAccent.EMERALD -> RelayEmerald
}
