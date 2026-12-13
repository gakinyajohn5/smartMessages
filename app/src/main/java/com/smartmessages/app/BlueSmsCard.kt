package com.smartmessages.app

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CardBlue = Color(0xFF0087FF)
private val ActionBar = Color(0xFFDCE9F8)

/** Blue "SMS" card: blue header, white body, big code and a copy button. */
@Composable
fun BlueSmsCard(e: PopupEvent, onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val dark = isSystemInDarkTheme()
    val time = remember { SimpleDateFormat("h:mm", Locale.getDefault()).format(Date()) }
    val code = e.code
    val bigText = when {
        code == null -> e.label
        code.length == 8 -> code.chunked(4).joinToString(" ")
        else -> code
    }

    Card(
        modifier = Modifier.fillMaxWidth().padding(10.dp),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        colors = CardDefaults.cardColors(containerColor = CardBlue),
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Messages", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("SMS • $time", color = Color.White, style = MaterialTheme.typography.labelMedium)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
            }
            Column(
                Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (dark) Color(0xFF1C2229) else Color.White),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).background(e.tone.color, CircleShape), contentAlignment = Alignment.Center) {
                        Text(
                            e.title.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "#",
                            color = Color.White, fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(e.title, Modifier.padding(start = 10.dp), fontWeight = FontWeight.Medium, color = if (dark) Color(0xFFECEFF3) else Color(0xFF222222))
                }
                Text(
                    bigText,
                    Modifier.padding(horizontal = 12.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (dark) Color.White else Color.Black,
                )
                Text(
                    e.preview,
                    Modifier.padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (dark) Color(0xFFB6BEC8) else Color(0xFF555555),
                )
                Box(Modifier.fillMaxWidth().background(if (dark) Color(0xFF26323F) else ActionBar), contentAlignment = Alignment.Center) {
                    TextButton(onClick = {
                        if (code != null) clipboard.setText(AnnotatedString(code))
                        onDismiss()
                    }) {
                        Text(if (code != null) "COPY OTP" else "DISMISS", color = if (dark) Color(0xFF5AB0FF) else CardBlue, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
