package com.smartmessages.app

import android.content.Context
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

enum class Tone(val color: Color) { VERIFIED(ToneGreen), UNKNOWN(ToneOrange), SPAM(ToneRed) }

data class PopupEvent(
    val title: String,
    val label: String,
    val preview: String,
    val tone: Tone,
    val isCall: Boolean = false,
    val sticky: Boolean = false,   // stays until the person taps Dismiss
        val sticky: Boolean = false,   // stays until the person taps Dismiss
    val blue: Boolean = false,     // true = blue "SMS" card
    val code: String? = null,      // one-time code shown big on the blue card
)

/** Anything in the app can post a popup here; [TopPopupHost] shows it. */
object PopupBus {
    private val _events = MutableSharedFlow<PopupEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<PopupEvent> = _events.asSharedFlow()
    fun emit(e: PopupEvent) { _events.tryEmit(e) }
}

/** Sample alerts. They only appear as popups; nothing is added to the inbox. */
object DemoSamples {
    val list = listOf(
        PopupEvent("M-PESA", "M-Pesa · Verified sender", "New message from M-PESA", Tone.VERIFIED),
        PopupEvent("John Kamau", "Incoming call · Nairobi, KE", "Identified caller", Tone.VERIFIED, isCall = true),
        PopupEvent("KCB Bank", "Banks · Verified sender", "New message from your bank", Tone.VERIFIED),
        PopupEvent("0722 000 000", "Unknown number", "Not in your contacts or our directory", Tone.UNKNOWN),
        PopupEvent("Prize Winner", "Possible spam", "This sender is flagged as a spam risk", Tone.SPAM),
                PopupEvent("M-PESA", "Verified sender", "Your verification code is valid for 10 minutes. Do not share it.", Tone.VERIFIED, sticky = true, blue = true, code = "88171231"),
    )
}

object Sounds {
    fun notification(c: Context) = play(c, RingtoneManager.TYPE_NOTIFICATION, 1500)
    fun ring(c: Context) = play(c, RingtoneManager.TYPE_RINGTONE, 3500)

    private fun play(c: Context, type: Int, stopAfterMs: Long) {
        runCatching {
            val r = RingtoneManager.getRingtone(c, RingtoneManager.getDefaultUri(type))
            r.play()
            Handler(Looper.getMainLooper()).postDelayed({ runCatching { r.stop() } }, stopAfterMs)
        }
    }
}

@Composable
fun TopPopupHost(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var current by remember { mutableStateOf<PopupEvent?>(null) }
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        PopupBus.events.collect { e ->
            current = e
            visible = true
            if (e.isCall) Sounds.ring(context) else Sounds.notification(context)
            if (!e.sticky) {
                delay(4500)
                visible = false
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
    ) {
                current?.let { if (it.blue) BlueSmsCard(it) { visible = false } else PopupCard(it) { visible = false } }
    }
}

@Composable
private fun PopupCard(e: PopupEvent, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(10.dp),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).background(e.tone.color, CircleShape), contentAlignment = Alignment.Center) {
                    Text(
                        e.title.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "#",
                        color = Color.White, fontWeight = FontWeight.Bold,
                    )
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(e.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(e.label, color = e.tone.color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Text(e.preview, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (e.isCall) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Decline", color = ToneRed) }
                    TextButton(onClick = onDismiss) { Text("Answer", color = ToneGreen) }
                }
            } else if (e.sticky) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Dismiss") }
                }
            }
        }
    }
}
