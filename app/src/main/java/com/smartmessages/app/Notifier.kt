package com.smartmessages.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Heads-up alerts at the top of the screen, with the phone's notification sound. */
object Notifier {
    private const val MESSAGES = "incoming_v1"
    private const val PAYMENTS = "payments_v1"
    private const val QUIET = "incoming_quiet_v1"
    private const val PAYMENTS_QUIET = "payments_quiet_v1"

    private fun canNotify(c: Context) =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun channel(c: Context, id: String, name: String, importance: Int = NotificationManager.IMPORTANCE_HIGH) {
        if (Build.VERSION.SDK_INT >= 26) {
            c.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(id, name, importance))
        }
    }

    private fun openApp(c: Context, address: String? = null) = PendingIntent.getActivity(
        c,
        address?.hashCode() ?: 0,   // different sender = different PendingIntent, so the extra is not reused
        if (address != null) MainActivity.openIntent(c, address) else Intent(c, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    @SuppressLint("MissingPermission")
    fun showIncoming(context: Context, address: String, body: String, quiet: Boolean = false) {
        if (!canNotify(context)) return
        val channelId = if (quiet) QUIET else MESSAGES
        if (quiet) channel(context, QUIET, "Message log (quiet)", NotificationManager.IMPORTANCE_LOW)
        else channel(context, MESSAGES, "Incoming messages")

        val (name, category) = SenderDirectory.identify(address)
        val badge = if (SenderDirectory.isVerified(address)) "Verified sender" else "Unknown sender"
        val code = Otp.find(body)
        val id = System.currentTimeMillis().toInt()

        val b = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF0087FF.toInt())
            .setContentTitle(name)
            .setSubText("${category.label} · $badge")
            .setContentText(code ?: body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (code != null) "$code\n\n$body" else body))
            .setPriority(if (quiet) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setDefaults(if (quiet) 0 else NotificationCompat.DEFAULT_ALL)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(openApp(context, address.trim()))

        if (code != null) {
            val copy = PendingIntent.getBroadcast(
                context, id,
                Intent(context, CopyReceiver::class.java)
                    .putExtra(CopyReceiver.EXTRA_CODE, code)
                    .putExtra(DismissReceiver.EXTRA_ID, id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            b.addAction(0, "COPY OTP", copy)
        }
        NotificationManagerCompat.from(context).notify(id, b.build())
    }

    /**
     * Payment alert: pops at the top with sound and then stays in the notification bar until the
     * person taps it (read) or presses Dismiss. Returns false if notifications are not allowed.
     */
    @SuppressLint("MissingPermission")
    fun showPayment(context: Context, p: DemoPayment, quiet: Boolean = false): Boolean {
        if (!canNotify(context)) return false
        val channelId = if (quiet) PAYMENTS_QUIET else PAYMENTS
        if (quiet) channel(context, PAYMENTS_QUIET, "Payments (quiet)", NotificationManager.IMPORTANCE_LOW)
        else channel(context, PAYMENTS, "Payments")

        val id = p.ref.hashCode()
        val message = PaymentMessage.styled(p)

        val dismiss = PendingIntent.getBroadcast(
            context, id,
            Intent(context, DismissReceiver::class.java).putExtra(DismissReceiver.EXTRA_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(PaymentStore.SENDER)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(if (quiet) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setDefaults(if (quiet) 0 else NotificationCompat.DEFAULT_ALL)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOngoing(true)            // stays until read or dismissed
            .setAutoCancel(true)         // tapping it counts as read
            .setContentIntent(openApp(context, PaymentStore.SENDER))
            .addAction(0, "Dismiss", dismiss)
            .build()
        NotificationManagerCompat.from(context).notify(id, n)
        return true
    }
}
