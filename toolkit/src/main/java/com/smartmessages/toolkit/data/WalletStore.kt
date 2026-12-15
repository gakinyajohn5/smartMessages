package com.smartmessages.toolkit.data

import com.smartmessages.app.DemoPayment
import com.smartmessages.app.PayKind
import org.json.JSONArray
import org.json.JSONObject

const val TOOLKIT_START_BALANCE = 50_000.0

/** The Toolkit's own wallet: balance plus the last 200 payments (newest first). */
class WalletStore(private val kv: KeyValueStore) {
    fun balance(): Double = kv.get("balance")?.toDoubleOrNull() ?: TOOLKIT_START_BALANCE

    fun payments(): List<DemoPayment> {
        val a = try { JSONArray(kv.get("payments") ?: "[]") } catch (e: Exception) { JSONArray() }
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            runCatching {
                DemoPayment(
                    ref = o.getString("ref"), kind = PayKind.valueOf(o.getString("kind")),
                    recipient = o.optString("recipient"), number = o.optString("number"), account = o.optString("account"),
                    amount = o.getDouble("amount"), fee = o.optDouble("fee", 0.0),
                    balanceAfter = o.getDouble("balanceAfter"), timestamp = o.getLong("timestamp"),
                )
            }.getOrNull()
        }
    }

    fun hasRef(ref: String) = payments().any { it.ref == ref }

    /** Saves a finished payment and sets the balance to what it says. */
    fun record(p: DemoPayment) {
        val list = (listOf(p) + payments()).take(200)
        val a = JSONArray()
        list.forEach {
            a.put(
                JSONObject().put("ref", it.ref).put("kind", it.kind.name).put("recipient", it.recipient)
                    .put("number", it.number).put("account", it.account).put("amount", it.amount)
                    .put("fee", it.fee).put("balanceAfter", it.balanceAfter).put("timestamp", it.timestamp)
            )
        }
        kv.put("payments", a.toString())
        kv.put("balance", p.balanceAfter.toString())
    }

    fun setBalance(v: Double) = kv.put("balance", (Math.round(v * 100) / 100.0).toString())

    fun clear() { kv.remove("balance"); kv.remove("payments") }
}
