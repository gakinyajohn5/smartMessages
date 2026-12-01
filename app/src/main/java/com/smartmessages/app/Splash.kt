package com.smartmessages.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SplashScreen() {
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(CallerBlue, CallerPurple))).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("SMART MESSAGES", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.titleMedium, letterSpacing = 4.sp)
        Text(
            "SIMULATION",
            color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp,
            modifier = Modifier.padding(vertical = 16.dp),
        )
        Text(
            "Demo version · know who is messaging you\nPayments here are a demo, no real money moves",
            color = Color.White.copy(alpha = 0.9f), textAlign = TextAlign.Center,
        )
    }
}
