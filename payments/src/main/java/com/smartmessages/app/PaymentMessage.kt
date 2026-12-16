package com.smartmessages.app

import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.StyleSpan
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The text of a simulated payment confirmation. It always starts with [BANNER] on its own line,
 * so it cannot be read as a real payment. The amount is shown in bold.
 */
object PaymentMessage {

    const val BANNER = "SIMULATION \u2014 NOT A REAL PAYMENT"

    private val money = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))

    private fun ksh(v: Double) = "Ksh${money.format(v)}"

    /** e.g. "Ksh500.00" */
    fun amountText(p: DemoPayment) = ksh(p.amount)

    /** 0712345678 -> 07******78 (the middle six digits hidden). Other numbers are returned unchanged. */
    fun maskPhone(number: String): String =
        if (number.length == 10 && number.all(Char::isDigit)) number.take(2) + "******" + number.takeLast(2) else number

    /** A phone number is masked; paybill and till numbers are shown in full. */
    fun displayNumber(kind: PayKind, number: String) = if (kind.isPhone) maskPhone(number) else number

    /** e.g. "sent to JOHN DOE 07******78" */
    fun destination(p: DemoPayment): String {
        val shownNumber = displayNumber(p.kind, p.number)
        val who = p.recipient.ifBlank { shownNumber }
        return when (p.kind) {
            PayKind.SEND, PayKind.POCHI ->
                "sent to " + if (p.recipient.isBlank()) shownNumber else "${p.recipient} $shownNumber"
            PayKind.PAYBILL ->
                "sent to $who" + if (p.account.isNotBlank()) " for account ${p.account}" else ""
            PayKind.TILL -> "paid to $who"
        }
    }

    private fun whenText(p: DemoPayment): String {
        val d = Date(p.timestamp)
        val date = SimpleDateFormat("d/M/yy", Locale.ENGLISH).format(d)
        val time = SimpleDateFormat("h:mm a", Locale.ENGLISH).format(d)
        return "on $date at $time"
    }

    private class Parts(val head: String, val amount: String, val tail: String)

    private fun parts(p: DemoPayment): Parts {
        val tail = StringBuilder(" ${destination(p)} ${whenText(p)}. ")
        tail.append("Test balance is ${ksh(p.balanceAfter)}. ")
        if (p.fee > 0.0) tail.append("Transaction cost, ${ksh(p.fee)}. ")
        return Parts("$BANNER\n${p.ref} simulated. ", amountText(p), tail.toString().trimEnd())
    }

    /** The message with a bold amount. */
    fun styled(p: DemoPayment): CharSequence {
        val x = parts(p)
        val sb = SpannableStringBuilder()
        sb.append(x.head)
        val start = sb.length
        sb.append(x.amount)
        sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.append(x.tail)
        return sb
    }

    /** Same message as plain text (this is what is stored in the test message thread). */
    fun plain(p: DemoPayment): String = parts(p).let { it.head + it.amount + it.tail }
}
