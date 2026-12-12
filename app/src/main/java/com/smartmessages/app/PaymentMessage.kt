package com.smartmessages.app

import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The text of a payment confirmation, laid out like an M-Pesa message:
 *
 *   CODE Confirmed. -Ksh500.00 sent to NAME 0712345678 on 12/12/26 at 5:36 PM.
 *   New balance is Ksh49,493.00. Transaction cost, Ksh7.00.
 *   Amount you can transact within the day is 499,845.00.
 *
 * The amount is shown with a minus in front, and in red where colours are supported.
 */
object PaymentMessage {

    /** The "you can transact up to" figure shown at the end of every confirmation. */
    const val DAILY_LIMIT = "499,845.00"

    private const val RED = 0xFFD93025.toInt()
    private val money = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))

    private fun ksh(v: Double) = "Ksh${money.format(v)}"

    /** e.g. "-Ksh500.00" */
    fun amountText(p: DemoPayment) = "-${ksh(p.amount)}"

    private fun destination(p: DemoPayment): String {
        val who = p.recipient.ifBlank { p.number }
        return when (p.kind) {
            PayKind.SEND ->
                "sent to " + if (p.recipient.isBlank()) p.number else "${p.recipient} ${p.number}"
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

    /** The message with a red, bold amount. */
    fun styled(p: DemoPayment, red: Int = RED): CharSequence {
        val sb = SpannableStringBuilder()
        sb.append("${p.ref} Confirmed. ")
        val start = sb.length
        sb.append(amountText(p))
        sb.setSpan(ForegroundColorSpan(red), start, sb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(StyleSpan(android.graphics.Typeface.BOLD), start, sb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.append(" ${destination(p)} ${whenText(p)}. ")
        sb.append("New balance is ${ksh(p.balanceAfter)}. ")
        sb.append("Transaction cost, ${ksh(p.fee)}. ")
        sb.append("Amount you can transact within the day is $DAILY_LIMIT.")
        return sb
    }

    /** Same message as plain text, for places that cannot show colour. */
    fun plain(p: DemoPayment): String = styled(p).toString()
}
