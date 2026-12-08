package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val SmartHomeDarkColorScheme = darkColorScheme(
    primary = RelayElectricBlue,
    onPrimary = TextPrimary,
    primaryContainer = MidnightSurfaceElevated,
    onPrimaryContainer = TextPrimary,
    secondary = RelayEmerald,
    onSecondary = DeepNavyTop,
    secondaryContainer = MidnightSurfaceElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = RelayAmber,
    onTertiary = DeepNavyTop,
    background = DeepNavyBase,
    onBackground = TextPrimary,
    surface = MidnightSurface,
    onSurface = TextPrimary,
    surfaceVariant = MidnightSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = MidnightBorder,
    outlineVariant = MidnightBorderSubtle,
    error = StatusDisconnected,
    onError = TextPrimary,
)

private val SmartHomeShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SmartHomeProTheme(
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = SmartHomeDarkColorScheme,
            typography = AppTypography,
            shapes = SmartHomeShapes,
            content = content,
        )
    }
}
