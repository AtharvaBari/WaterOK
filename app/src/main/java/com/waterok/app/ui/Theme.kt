package com.waterok.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object WaterTokens {
    val Primary = Color(0xFF1FA8C9)
    val PrimaryDark = Color(0xFF0E3354)
    val Ink = Color(0xFF0B1B2B)
    val Muted = Color(0xFF6B7B86)
    val Background = Color(0xFFF7FBFD)
    val Surface = Color.White
    val SurfaceAlt = Color(0xFFEFF6FA)
    val Outline = Color(0xFFDDE7ED)
    val Success = Color(0xFF1FA88B)
    val Warn = Color(0xFFC97A1F)
}

private val LightColors = lightColorScheme(
    primary = WaterTokens.Primary,
    onPrimary = Color.White,
    primaryContainer = WaterTokens.SurfaceAlt,
    onPrimaryContainer = WaterTokens.PrimaryDark,
    secondary = WaterTokens.PrimaryDark,
    onSecondary = Color.White,
    background = WaterTokens.Background,
    onBackground = WaterTokens.Ink,
    surface = WaterTokens.Surface,
    onSurface = WaterTokens.Ink,
    surfaceVariant = WaterTokens.SurfaceAlt,
    onSurfaceVariant = WaterTokens.Muted,
    outline = WaterTokens.Outline,
)

@Composable
fun WaterOkTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LightColors, content = content)
}
