package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ObsidianDarkScheme = darkColorScheme(
    primary = SignalEmerald,
    onPrimary = VoidBlack,
    primaryContainer = DeepEmerald,
    onPrimaryContainer = InkLight,
    secondary = SkyCyan,
    onSecondary = VoidBlack,
    secondaryContainer = DeepCyan,
    onSecondaryContainer = InkLight,
    tertiary = WarmAmber,
    onTertiary = VoidBlack,
    error = CoralAlert,
    onError = VoidBlack,
    background = VoidBlack,
    onBackground = InkLight,
    surface = ObsidianSurface,
    onSurface = InkLight,
    surfaceVariant = SlateSurface,
    onSurfaceVariant = InkMuted,
    surfaceContainerHigh = SlateElevated,
    outline = BorderSubtle
)

private val DaylightLightScheme = lightColorScheme(
    primary = DaylightEmerald,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1F7DF),
    onPrimaryContainer = Color(0xFF062E14),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF082F49),
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    error = Color(0xFFDC2626),
    onError = Color.White,
    background = DaylightBg,
    onBackground = DaylightInk,
    surface = DaylightSurface,
    onSurface = DaylightInk,
    surfaceVariant = DaylightSurfaceVariant,
    onSurfaceVariant = DaylightInkMuted,
    outline = Color(0xFFC8D3D0)
)

@Composable
fun PrimeWaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ObsidianDarkScheme else DaylightLightScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = PrimeWaTypography,
        content = content
    )
}
