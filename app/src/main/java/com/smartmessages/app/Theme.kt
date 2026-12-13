package com.smartmessages.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val CallerBlue = Color(0xFF0087FF)
val CallerPurple = Color(0xFF5B2EFF)
val ToneGreen = Color(0xFF1B9E4B)
val ToneOrange = Color(0xFFF59E0B)
val ToneRed = Color(0xFFD93025)

private val colors = lightColorScheme(
    primary = CallerBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6EBFF),
    onPrimaryContainer = Color(0xFF00305C),
    secondaryContainer = Color(0xFFEAF1FA),
    tertiaryContainer = Color(0xFFFFF0B3),
    onTertiaryContainer = Color(0xFF3D3000),
    background = Color(0xFFF6F9FD),
    surface = Color.White,
)

private val darkColors = darkColorScheme(
    primary = CallerBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0B3B6B),
    onPrimaryContainer = Color(0xFFD6EBFF),
    secondaryContainer = Color(0xFF23303F),
    onSecondaryContainer = Color(0xFFDCE6F2),
    tertiaryContainer = Color(0xFF4A3F10),
    onTertiaryContainer = Color(0xFFFFE9A6),
    background = Color(0xFF0F1318),
    onBackground = Color(0xFFE6EAF0),
    surface = Color(0xFF161B22),
    onSurface = Color(0xFFE6EAF0),
    surfaceVariant = Color(0xFF222A33),
    onSurfaceVariant = Color(0xFFB6BEC8),
    outline = Color(0xFF5B6673),
)

/** Light or dark, following the phone's setting. */
@Composable
fun SmartTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColors else colors, content = content)
}
