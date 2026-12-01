package com.smartmessages.app

import kotlinx.coroutines.delay
import kotlin.random.Random

enum class PayKind(val label: String) {
    SEND("Send money"),
    PAYBILL("Paybill"),
    TILL("Buy goods"),
}

data class PaymentRequest(
    val kind: PayKind,
    val recipient: String,
    val number: String,
    val account: String,
    val amount: Double,
)

/** A simulated payment. [ref] starts with SIM- so it can never be mistaken for a real M-Pesa code. */
data class DemoPayment(
    val ref: String,
    val kind: PayKind,
    val recipient: String,
    val number: String,
    val account: String,
    val amount: Double,
    val fee: Double,
    val balanceAfter: Double,
    val timestamp: Long,
)

sealed interface PaymentResult {
    data class Success(val payment: DemoPayment) : PaymentResult
    data class Failure(val reason: String) : PaymentResult
}

/**
 * The single seam between the app and a payment provider.
 * Today: [SimulatedGateway]. For production: a class that calls Safaricom Daraja
 * (e.g. STK Push / B2C) and implements this same interface. Nothing else in the app changes.
 */
interface PaymentGateway {
    suspend fun pay(request: PaymentRequest, currentBalance: Double): PaymentResult
}

class SimulatedGateway : PaymentGateway {

    override suspend fun pay(request: PaymentRequest, currentBalance: Double): PaymentResult {
        validate(request)?.let { return PaymentResult.Failure(it) }

        delay(1200) // pretend to talk to a server

        val fee = if (request.kind == PayKind.SEND && request.amount > 100) 7.0 else 0.0
        if (request.amount + fee > currentBalance) {
            return PaymentResult.Failure("Not enough demo balance")
        }
        return PaymentResult.Success(
            DemoPayment(
                ref = newRef(),
                kind = request.kind,
                recipient = request.recipient.trim().uppercase(),
                number = request.number.trim(),
                account = request.account.trim().uppercase(),
                amount = request.amount,
                fee = fee,
                balanceAfter = currentBalance - request.amount - fee,
                timestamp = System.currentTimeMillis(),
            )
        )
    }

    private fun validate(r: PaymentRequest): String? {
        val number = r.number.trim()
        when (r.kind) {
            PayKind.SEND ->
                if (!number.matches(Regex("0[17]\\d{8}"))) return "Enter a valid 10-digit phone number (07… or 01…)"
            PayKind.PAYBILL -> {
                if (!number.matches(Regex("\\d{5,7}"))) return "Enter a 5 to 7 digit paybill number"
                if (r.account.isBlank()) return "Enter the account number"
            }
            PayKind.TILL ->
                if (!number.matches(Regex("\\d{5,7}"))) return "Enter a 5 to 7 digit till number"
        }
        if (r.amount <= 0) return "Enter an amount greater than 0"
        if (r.amount > 250_000) return "Amount is above the demo limit of Ksh 250,000"
        return null
    }

    private fun newRef(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return "SIM-" + (1..6).map { alphabet[Random.nextInt(alphabet.length)] }.joinToString("")
    }
}
