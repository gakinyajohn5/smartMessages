package com.smartmessages.app

import android.content.Context
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Payments made in the app, kept on the phone. Each one is also shown in the inbox as a message
 * from M-PESA (see [toSms]), so it sits in the M-Pesa slot next to the real M-Pesa messages.
 */
object PaymentStore {
    const val SENDER = "MPESA"

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Fires whenever the list of payments changes, so the inbox can refresh. */
    val changes: SharedFlow<Unit> = _changes.asSharedFlow()
    fun notifyChanged() { _changes.tryEmit(Unit) }

    fun load(context: Context): List<DemoPayment> =
        fromJson(context.getSharedPreferences("demo_wallet", Context.MODE_PRIVATE).getString("payments", "[]"))

    fun fromJson(json: String?): List<DemoPayment> = runCatching {
        val arr = JSONArray(json ?: "[]")
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            DemoPayment(
                o.getString("ref"), PayKind.valueOf(o.getString("kind")), o.getString("recipient"),
                o.getString("number"), o.getString("account"), o.getDouble("amount"),
                o.getDouble("fee"), o.getDouble("after"), o.getLong("ts"),
            )
        }
    }.getOrDefault(emptyList())

    fun toJson(payments: List<DemoPayment>): String {
        val arr = JSONArray()
        payments.forEach {
            arr.put(
                JSONObject().put("ref", it.ref).put("kind", it.kind.name).put("recipient", it.recipient)
                    .put("number", it.number).put("account", it.account).put("amount", it.amount)
                    .put("fee", it.fee).put("after", it.balanceAfter).put("ts", it.timestamp)
            )
        }
        return arr.toString()
    }

    /** The confirmation as an incoming text from M-PESA. Negative id so it never clashes with a real SMS. */
    fun toSms(p: DemoPayment) = Sms(
        id = -1L - Math.abs(p.ref.hashCode().toLong()),
        address = SENDER,
        body = PaymentMessage.plain(p),
        timestamp = p.timestamp,
        sent = false,
    )
}
