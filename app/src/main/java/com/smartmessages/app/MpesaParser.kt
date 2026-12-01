package com.smartmessages.app

/**
 * Reads REAL M-Pesa confirmation messages and extracts the transaction details.
 * It never creates messages; it only understands ones that Safaricom already sent.
 * Pure Kotlin (no Android classes) so it can be unit tested on a laptop.
 */
object MpesaParser {

    private const val AMT = "Ksh\\s?([\\d,]+(?:\\.\\d{1,2})?)"
    private val opts = setOf(RegexOption.IGNORE_CASE)

    private val code = Regex("^\\s*([A-Z0-9]{10})\\s+Confirmed", opts)
    private val received = Regex("received\\s+$AMT\\s+from\\s+(.+?)\\s+on\\s", opts)
    private val sent = Regex("$AMT\\s+sent\\s+to\\s+(.+?)\\s+on\\s", opts)
    private val paid = Regex("$AMT\\s+paid\\s+to\\s+(.+?)\\.?\\s+on\\s", opts)
    private val withdrawn = Regex("$AMT\\s+withdrawn\\s+from\\s+(.+?)\\s+on\\s", opts)
    private val airtime = Regex("bought\\s+$AMT\\s+of\\s+airtime", opts)
    private val balance = Regex("balance\\s+is\\s+$AMT", opts)
    private val cost = Regex("Transaction\\s+cost,?\\s+$AMT", opts)

    fun parse(body: String, timestamp: Long): MpesaTransaction? {
        val text = body.replace('\n', ' ')
        val txCode = code.find(text)?.groupValues?.get(1)?.uppercase() ?: return null

        fun build(type: TxType, amount: String, who: String) = MpesaTransaction(
            code = txCode,
            type = type,
            amount = money(amount),
            counterparty = who.trim().trimEnd('.'),
            balance = balance.find(text)?.groupValues?.get(1)?.let(::money),
            cost = cost.find(text)?.groupValues?.get(1)?.let(::money),
            timestamp = timestamp,
        )

        received.find(text)?.let { return build(TxType.RECEIVED, it.groupValues[1], it.groupValues[2]) }
        sent.find(text)?.let { return build(TxType.SENT, it.groupValues[1], it.groupValues[2]) }
        paid.find(text)?.let { return build(TxType.PAID, it.groupValues[1], it.groupValues[2]) }
        withdrawn.find(text)?.let { return build(TxType.WITHDRAWN, it.groupValues[1], it.groupValues[2]) }
        airtime.find(text)?.let { return build(TxType.AIRTIME, it.groupValues[1], "Airtime") }
        return null
    }

    private fun money(s: String): Double = s.replace(",", "").toDouble()
}
