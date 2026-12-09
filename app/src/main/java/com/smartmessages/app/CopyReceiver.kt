package com.smartmessages.app

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat

/** Handles the COPY OTP button on a message notification. */
class CopyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val code = intent.getStringExtra(EXTRA_CODE) ?: return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("OTP", code))
        NotificationManagerCompat.from(context).cancel(intent.getIntExtra(DismissReceiver.EXTRA_ID, 0))
    }

    companion object { const val EXTRA_CODE = "code" }
}
