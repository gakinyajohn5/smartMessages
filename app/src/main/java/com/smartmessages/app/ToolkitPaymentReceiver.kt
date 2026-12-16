package com.smartmessages.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Receives a finished payment from the Toolkit app. Only apps holding the signature permission can reach it
 * (see the manifest). Anything malformed, or a reference already stored, is ignored silently.
 */
class ToolkitPaymentReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ToolkitContract.ACTION) return
        val extras = intent.extras ?: return
        val payment = ToolkitContract.decode { key -> extras.get(key) } ?: return
        if (!PaymentStore.addToolkit(context, payment)) return      // already stored
        PaymentStore.notifyChanged()                                  // adds the message to the M-PESA slot
        runCatching { PaymentAlerts.show(context.applicationContext, payment) }
    }
}
