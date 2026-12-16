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

    private const val FILE = "demo_wallet"
    private const val TOOLKIT_KEY = "toolkit_payments"   // payments that arrived from the Toolkit app

    /** Pay-tab payments and Toolkit payments together, newest first, no repeated reference. */
    fun load(context: Context): List<DemoPayment> {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return merge(fromJson(prefs.getString("payments", "[]")), fromJson(prefs.getString(TOOLKIT_KEY, "[]")))
    }

    fun merge(a: List<DemoPayment>, b: List<DemoPayment>): List<DemoPayment> =
        (a + b).distinctBy { it.ref }.sortedByDescending { it.timestamp }

    /** Stores a payment from the Toolkit. Returns false (and stores nothing) if this reference is already known. */
    @Synchronized
    fun addToolkit(context: Context, p: DemoPayment): Boolean {
        if (load(context).any { it.ref == p.ref }) return false
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val mine = fromJson(prefs.getString(TOOLKIT_KEY, "[]"))
        prefs.edit().putString(TOOLKIT_KEY, toJson((listOf(p) + mine).take(200))).commit()
        return true
    }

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
