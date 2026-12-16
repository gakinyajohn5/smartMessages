package com.smartmessages.app

/**
 * The agreement between the Toolkit app and the Messages app. Both use this one file, so they cannot drift apart.
 * Nothing secret travels: never the PIN, never the contact list.
 */
object ToolkitContract {
    const val MESSAGES_PACKAGE = "com.smartmessages.app"
    const val TOOLKIT_PACKAGE = "com.smartmessages.toolkit"

    // Payment confirmation: Toolkit -> Messages (broadcast)
    const val ACTION = "com.smartmessages.app.action.TOOLKIT_PAYMENT"
    const val PERMISSION = "com.smartmessages.app.permission.RECEIVE_TOOLKIT_PAYMENT"
    const val RECEIVER_CLASS = "com.smartmessages.app.ToolkitPaymentReceiver"
    const val VERSION = 1

    // Is the Toolkit allowed to run? Toolkit -> Messages (provider call)
    const val GATE_AUTHORITY = "com.smartmessages.app.toolkitgate"
    const val METHOD_STATUS = "status"           // returns allowed:boolean
    const val METHOD_DEPLETED = "depleted"       // the wallet is empty: lock until a new code
    const val METHOD_TAKE_CREDIT = "take_credit" // returns credit:double, money added by a redeemed code
    const val KEY_ALLOWED = "allowed"
    const val KEY_CREDIT = "credit"

    const val K_REF = "ref"
    const val K_KIND = "kind"
    const val K_RECIPIENT = "recipient"
    const val K_NUMBER = "number"
    const val K_ACCOUNT = "account"
    const val K_AMOUNT = "amount"
    const val K_FEE = "fee"
    const val K_BALANCE_AFTER = "balance_after"
    const val K_TIMESTAMP = "timestamp"
    const val K_VERSION = "version"

    private val REF = Regex("^SM[2-9A-HJ-NP-Z]{6}\$")

    /** Values to put in the broadcast, with exactly these types. */
    fun encode(p: DemoPayment): Map<String, Any> = mapOf(
        K_REF to p.ref, K_KIND to p.kind.name, K_RECIPIENT to p.recipient, K_NUMBER to p.number,
        K_ACCOUNT to p.account, K_AMOUNT to p.amount, K_FEE to 0.0, K_BALANCE_AFTER to p.balanceAfter,
        K_TIMESTAMP to p.timestamp, K_VERSION to VERSION,
    )

    /** Reads a broadcast. Returns null for anything malformed, so it can be ignored silently. */
    fun decode(get: (String) -> Any?): DemoPayment? {
        val ref = get(K_REF) as? String ?: return null
        val kindName = get(K_KIND) as? String ?: return null
        val recipient = get(K_RECIPIENT) as? String ?: return null
        val number = get(K_NUMBER) as? String ?: return null
        val account = get(K_ACCOUNT) as? String ?: return null
        val amount = get(K_AMOUNT) as? Double ?: return null
        val fee = get(K_FEE) as? Double ?: return null
        val after = get(K_BALANCE_AFTER) as? Double ?: return null
        val ts = get(K_TIMESTAMP) as? Long ?: return null
        val version = get(K_VERSION) as? Int ?: return null

        if (version != VERSION || !REF.matches(ref)) return null
        val kind = PayKind.values().firstOrNull { it.name == kindName } ?: return null
        if (recipient.length > 60 || account.length > 40) return null
        if (!amount.isFinite() || !fee.isFinite() || !after.isFinite() || fee < 0.0 || after < 0.0 || ts <= 0L) return null
        if (validatePayment(PaymentRequest(kind, recipient, number, account, amount)) != null) return null
        return DemoPayment(ref, kind, recipient, number, account, amount, fee, after, ts)
    }
}
