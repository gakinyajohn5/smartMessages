package com.smartmessages.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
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

@Composable
fun SmartTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}
