package com.smartmessages.toolkit.deliver

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.smartmessages.app.DemoPayment
import com.smartmessages.app.ToolkitContract

enum class GateStatus { ALLOWED, LOCKED, UNAVAILABLE }
enum class DeliveryResult { SENT, NOT_INSTALLED, NO_PERMISSION }

/** Everything the Toolkit says to, or asks of, the Messages app. */
object MessagesLink {
    private val gateUri: Uri = Uri.parse("content://${ToolkitContract.GATE_AUTHORITY}")

    private fun call(c: Context, method: String) =
        try { c.contentResolver.call(gateUri, method, null, null) } catch (e: Exception) { null }

    /** Messages decides: ALLOWED when it is not locked, LOCKED otherwise, UNAVAILABLE if it is missing or refuses us. */
    fun status(c: Context): GateStatus {
        val r = call(c, ToolkitContract.METHOD_STATUS) ?: return GateStatus.UNAVAILABLE
        return if (r.getBoolean(ToolkitContract.KEY_ALLOWED, false)) GateStatus.ALLOWED else GateStatus.LOCKED
    }

    /** Money added by a redeemed access code that the wallet has not picked up yet. */
    fun takeCredit(c: Context): Double = call(c, ToolkitContract.METHOD_TAKE_CREDIT)?.getDouble(ToolkitContract.KEY_CREDIT, 0.0) ?: 0.0

    /** The wallet is empty: Messages locks until a new code is entered. */
    fun reportDepleted(c: Context) { call(c, ToolkitContract.METHOD_DEPLETED) }

    private fun messagesInstalled(c: Context) =
        try { c.packageManager.getPackageInfo(ToolkitContract.MESSAGES_PACKAGE, 0); true } catch (e: Exception) { false }

    /** Sends the finished payment to the Messages app. Never includes the PIN or any contact. */
    fun deliver(c: Context, p: DemoPayment): DeliveryResult {
        if (!messagesInstalled(c)) return DeliveryResult.NOT_INSTALLED
        // Not granted when the Toolkit was installed before the Messages app (Android only grants it in that order).
        if (c.checkSelfPermission(ToolkitContract.PERMISSION) != PackageManager.PERMISSION_GRANTED) return DeliveryResult.NO_PERMISSION
        val i = Intent(ToolkitContract.ACTION)
            .setComponent(ComponentName(ToolkitContract.MESSAGES_PACKAGE, ToolkitContract.RECEIVER_CLASS))
            .setPackage(ToolkitContract.MESSAGES_PACKAGE)
            .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
        for ((k, v) in ToolkitContract.encode(p)) {
            when (v) {
                is String -> i.putExtra(k, v)
                is Double -> i.putExtra(k, v)
                is Long -> i.putExtra(k, v)
                is Int -> i.putExtra(k, v)
            }
        }
        // No receiver-permission argument: the receiver's own manifest permission already makes Android check that THIS app
        // (the sender) holds it. Passing it here would instead require the Messages app to hold it, and it silently drops delivery.
        c.sendBroadcast(i)
        return DeliveryResult.SENT
    }
}
