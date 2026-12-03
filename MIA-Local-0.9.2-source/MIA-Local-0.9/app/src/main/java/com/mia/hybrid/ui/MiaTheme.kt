package com.mia.hybrid.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val MiaBackground = Color(0xFF070A12)
val MiaSurface = Color(0xFF111827)
val MiaSurfaceAlt = Color(0xFF172235)
val MiaBlue = Color(0xFF426BFF)
val MiaCyan = Color(0xFF4CD9FF)
val MiaText = Color(0xFFF4F7FF)
val MiaMuted = Color(0xFF97A5BA)
val MiaBorder = Color(0xFF26364D)
val MiaGreen = Color(0xFF45D6A0)
val MiaRed = Color(0xFFFF667A)

@Composable
fun MiaTheme(content: @Composable () -> Unit) {
    val colors = darkColorScheme(
        primary = MiaBlue,
        onPrimary = Color.White,
        secondary = MiaCyan,
        background = MiaBackground,
        onBackground = MiaText,
        surface = MiaSurface,
        onSurface = MiaText,
        surfaceVariant = MiaSurfaceAlt,
        onSurfaceVariant = MiaMuted,
        outline = MiaBorder,
        error = MiaRed
    )
    MaterialTheme(colorScheme = colors, content = content)
}
