package com.example.textanimation.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LIGHT = lightColorScheme(
    primary = Color(0xFF3D4FD1),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E3FF),
    onPrimaryContainer = Color(0xFF0B1560),
    secondaryContainer = Color(0xFFE5E6F4),
    onSecondaryContainer = Color(0xFF1A1C2C),
    background = Color(0xFFF7F7FC),
    surface = Color(0xFFF7F7FC),
)

private val DARK = darkColorScheme(
    primary = Color(0xFFBCC3FF),
    onPrimary = Color(0xFF14237A),
    primaryContainer = Color(0xFF2D3C9E),
    onPrimaryContainer = Color(0xFFE0E3FF),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DARK else LIGHT, content = content)
}
