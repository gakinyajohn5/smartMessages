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
 * The text of a payment confirmation, laid out like an M-Pesa message:
 *
 *   SM4K2L9X Confirmed. Ksh500.00 sent to NAME 0712345678 on 12/12/26 at 5:36 PM.
 *   New M-PESA balance is Ksh49,500.00.
 *   Amount you can transact within the day is 499,845.00.
 *
 * The amount is shown in bold.
 */
object PaymentMessage {

    /** The "you can transact up to" figure shown at the end of every confirmation. */
    const val DAILY_LIMIT = "499,845.00"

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
        tail.append("New M-PESA balance is ${ksh(p.balanceAfter)}. ")
        if (p.fee > 0.0) tail.append("Transaction cost, ${ksh(p.fee)}. ")
        tail.append("Amount you can transact within the day is $DAILY_LIMIT.")
        return Parts("${p.ref} Confirmed. ", amountText(p), tail.toString())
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

    /** Same message as plain text (this is what is stored in the M-PESA message thread). */
    fun plain(p: DemoPayment): String = parts(p).let { it.head + it.amount + it.tail }
}
