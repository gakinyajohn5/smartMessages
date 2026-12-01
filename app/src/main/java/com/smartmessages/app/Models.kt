package com.smartmessages.app

enum class Category(val label: String) {
    MPESA("M-Pesa"),
    BANK("Banks"),
    TELCO("Telco"),
    BUSINESS("Business"),
    PERSONAL("Personal"),
}

/** One text message read from the phone. */
data class Sms(
    val id: Long,
    val address: String,
    val body: String,
    val timestamp: Long,
    val sent: Boolean,
)

/** All messages with one sender, newest first. */
data class Conversation(
    val address: String,
    val displayName: String,
    val category: Category,
    val messages: List<Sms>,
) {
    val last: Sms get() = messages.first()
}

enum class TxType(val label: String, val isMoneyIn: Boolean) {
    RECEIVED("Received", true),
    DEPOSIT("Deposit", true),
    SENT("Sent", false),
    PAID("Paid", false),
    WITHDRAWN("Withdrawn", false),
    AIRTIME("Airtime", false),
}

/** A real M-Pesa transaction, extracted from a real confirmation message. */
data class MpesaTransaction(
    val code: String,
    val type: TxType,
    val amount: Double,
    val counterparty: String,
    val balance: Double?,
    val cost: Double?,
    val timestamp: Long,
)
