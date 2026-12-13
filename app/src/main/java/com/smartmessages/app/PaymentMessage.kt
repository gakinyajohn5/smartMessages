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
 *   UL5A2BC3D4 Confirmed. Ksh500.00 sent to NAME 0712345678 on 12/12/26 at 5:36 PM.
 *   New M-PESA balance is Ksh49,493.00. Transaction cost, Ksh7.00.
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

    /** The message with a bold amount. */
    fun styled(p: DemoPayment): CharSequence {
        val sb = SpannableStringBuilder()
        sb.append("${p.ref} Confirmed. ")
        val start = sb.length
        sb.append(amountText(p))
        sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.append(" ${destination(p)} ${whenText(p)}. ")
        sb.append("New M-PESA balance is ${ksh(p.balanceAfter)}. ")
        sb.append("Transaction cost, ${ksh(p.fee)}. ")
        sb.append("Amount you can transact within the day is $DAILY_LIMIT.")
        return sb
    }

    /** Same message as plain text (this is what is stored in the M-PESA message thread). */
    fun plain(p: DemoPayment): String = styled(p).toString()
}
