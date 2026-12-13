package com.smartmessages.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

/**
 * Runs when a real text message arrives. Identifies the sender and shows the floating blue card
 * over other apps. If "Display over other apps" is not allowed, it shows a normal notification.
 * When the card is shown, a quiet notification is also posted so the message is not lost.
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val address = parts.firstOrNull()?.originatingAddress ?: return
        val body = parts.joinToString("") { it.messageBody.orEmpty() }

        // The new text is saved a moment after it arrives; then ask the inbox (if open) to reload.
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ InboxEvents.request() }, 2500)

        // Keep the receiver alive while the card is on screen.
        val pending = goAsync()
        val shown = runCatching {
            OverlayCard.show(context, address, body) { runCatching { pending.finish() } }
        }.getOrDefault(false)

        if (shown) {
            Notifier.showIncoming(context, address, body, quiet = true)
        } else {
            Notifier.showIncoming(context, address, body)
            runCatching { pending.finish() }
        }
    }
}
