package com.smartmessages.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Green = Color(0xFF0B7A4B)

private val colors = lightColorScheme(
    primary = Green,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6F0E2),
    onPrimaryContainer = Color(0xFF053D26),
    secondaryContainer = Color(0xFFE3EDE7),
    background = Color(0xFFF8FAF9),
    surface = Color.White,
)

@Composable
fun SmartTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}
