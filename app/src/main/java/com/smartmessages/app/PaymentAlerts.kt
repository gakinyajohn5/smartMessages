package com.smartmessages.app

import android.content.Context

/** How a new payment is shown to the person. Used by the Pay tab and by payments arriving from the Toolkit. */
object PaymentAlerts {
    fun show(ctx: Context, p: DemoPayment) {
        // 1) Truecaller-style floating card over any app (needs "Display over other apps").
        //    A quiet copy stays in the notification bar so the payment is not lost.
        // 2) Otherwise a normal heads-up notification that stays until read/dismissed.
        // 3) If notifications are blocked too, an in-app card that stays until dismissed.
        val shown = runCatching { OverlayCard.showPayment(ctx, p) }.getOrDefault(false)
        if (shown) {
            Notifier.showPayment(ctx, p, quiet = true)
        } else if (!Notifier.showPayment(ctx, p)) {
            PopupBus.emit(
                PopupEvent(
                    title = PaymentStore.SENDER,
                    label = "${PaymentMessage.amountText(p)} \u00B7 ${p.kind.label}",
                    preview = PaymentMessage.plain(p),
                    tone = Tone.VERIFIED,
                    sticky = true,
                    blue = true,
                )
            )
        }
    }
}
