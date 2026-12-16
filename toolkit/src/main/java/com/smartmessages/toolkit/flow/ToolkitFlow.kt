package com.smartmessages.toolkit.flow

import com.smartmessages.app.PayKind
import com.smartmessages.app.PaymentRequest
import com.smartmessages.toolkit.data.ContactStore
import com.smartmessages.toolkit.data.PinCheck
import com.smartmessages.toolkit.data.PinStore
import com.smartmessages.toolkit.util.PhoneNumber
import java.util.Locale

enum class InputKind { PHONE, BUSINESS, TILL, ACCOUNT, NAME, AMOUNT, PIN }

/** What the screen should show on top of the menu. null means no dialog. */
sealed interface Step {
    data class Input(val prompt: String, val kind: InputKind, val initial: String = "") : Step
    data class Confirm(val message: String) : Step
    data class Notice(val message: String) : Step
    object Processing : Step
}

/** What the flow needs from the outside world. */
interface FlowEnv {
    val contacts: ContactStore
    val pin: PinStore
    fun balance(): Double
}

/**
 * The payment dialogs as a plain state machine (no Android). The screen shows [step], and calls
 * [submit] (typed value), [ok] (OK button) or [cancel] (Cancel, tap outside, or back).
 * When [step] is Processing the caller makes the payment and then calls [showResult].
 */
class ToolkitFlow(private val env: FlowEnv) {
    enum class Action { SEND, PAYBILL, TILL, POCHI }
    private enum class Phase { IDLE, PHONE, BUSINESS, TILL, NAME, ACCOUNT, AMOUNT, CONFIRM, PIN_ENTER, PIN_CREATE, PIN_CONFIRM, PROCESS, NOTICE }

    var step: Step? = null; private set
    /** Set while [step] is Processing. */
    var request: PaymentRequest? = null; private set

    private var phase = Phase.IDLE
    private var action = Action.SEND
    private var number = ""
    private var name = ""
    private var account = ""
    private var amount = 0.0
    private var newPin = ""
    private var afterNotice: (() -> Unit)? = null

    val active: Boolean get() = step != null

    companion object {
        const val MAX_AMOUNT = 250_000.0
        fun money(v: Double) = String.format(Locale.US, "Ksh%,.2f", v)

        /** A valid name in capitals, or null. */
        fun cleanName(text: String): String? {
            val t = text.trim()
            return if (t.length in 1..30 && Regex("[\\p{L} '.\\-]+").matches(t) && t.any { it.isLetter() }) t.uppercase() else null
        }

        /** A valid account in capitals, or null. */
        fun cleanAccount(text: String): String? {
            val t = text.trim()
            return if (t.length in 1..20 && Regex("[A-Za-z0-9 _.\\-]+").matches(t)) t.uppercase() else null
        }
    }

    // ---------------- entry points ----------------
    fun begin(a: Action) {
        end()
        action = a
        when (a) {
            Action.SEND, Action.POCHI -> askPhone()
            Action.PAYBILL -> askBusiness()
            Action.TILL -> askTill()
        }
    }

    fun submit(text: String) {
        when (phase) {
            Phase.PHONE -> onPhone(text)
            Phase.BUSINESS -> onBusiness(text)
            Phase.TILL -> onTill(text)
            Phase.NAME -> onName(text)
            Phase.ACCOUNT -> onAccount(text)
            Phase.AMOUNT -> onAmount(text)
            Phase.PIN_CREATE -> onPinCreate(text)
            Phase.PIN_CONFIRM -> onPinConfirm(text)
            Phase.PIN_ENTER -> onPinEnter(text)
            else -> {}
        }
    }

    fun ok() {
        when (phase) {
            Phase.NOTICE -> { val next = afterNotice; afterNotice = null; step = null; if (next == null) end() else next() }
            Phase.CONFIRM -> startPin()
            else -> {}
        }
    }

    /** Cancel button, tapping outside, or the back gesture. */
    fun cancel() {
        when (phase) {
            Phase.NOTICE -> ok()
            Phase.PROCESS, Phase.IDLE -> {}
            else -> end()
        }
    }

    /** The caller's answer after processing: the final confirmation text, or the reason for a failure. */
    fun showResult(message: String) { notice(message) { end() } }

    fun end() {
        step = null; request = null; phase = Phase.IDLE
        number = ""; name = ""; account = ""; amount = 0.0; newPin = ""; afterNotice = null
    }

    // ---------------- helpers ----------------
    private fun notice(msg: String, next: (() -> Unit)? = null) {
        phase = Phase.NOTICE; step = Step.Notice(msg); afterNotice = next
    }
    private fun input(p: Phase, prompt: String, kind: InputKind, initial: String = "") {
        phase = p; step = Step.Input(prompt, kind, initial)
    }
    private val isPhone get() = action == Action.SEND || action == Action.POCHI

    // ---------------- phone ----------------
    private fun askPhone(initial: String = "") = input(Phase.PHONE, "Enter phone number:", InputKind.PHONE, initial)

    private fun onPhone(text: String) {
        val n = PhoneNumber.normalize(text)
        if (n == null) { notice("Enter a valid 10-digit phone number (07\u2026 or 01\u2026)") { askPhone(text) }; return }
        number = n
        val saved = env.contacts.phone(n)
        if (saved != null) { name = saved.name; askAmount() } else askName()
    }

    // ---------------- paybill and till ----------------
    private fun askBusiness(initial: String = "") = input(Phase.BUSINESS, "Enter business number:", InputKind.BUSINESS, initial)
    private fun askTill(initial: String = "") = input(Phase.TILL, "Enter till number:", InputKind.TILL, initial)

    private fun onBusiness(text: String) {
        val n = text.trim()
        if (!Regex("\\d{5,7}").matches(n)) { notice("Enter a 5 to 7 digit paybill number") { askBusiness(text) }; return }
        number = n
        val saved = env.contacts.paybill(n)
        if (saved != null) { name = saved.name; askAccount(saved.account) } else askName()
    }

    private fun onTill(text: String) {
        val n = text.trim()
        if (!Regex("\\d{5,7}").matches(n)) { notice("Enter a 5 to 7 digit till number") { askTill(text) }; return }
        number = n
        val saved = env.contacts.till(n)
        if (saved != null) { name = saved.name; askAmount() } else askName()
    }

    private fun askAccount(initial: String = "") = input(Phase.ACCOUNT, "Enter account number:", InputKind.ACCOUNT, initial)

    private fun onAccount(text: String) {
        val a = cleanAccount(text)
        if (a == null) { notice("Enter the account number") { askAccount(text) }; return }
        account = a
        env.contacts.setAccount("P:$number", a)     // remembered for next time
        askAmount()
    }

    // ---------------- name ----------------
    private fun askName(initial: String = "") = input(Phase.NAME, "Enter name for $number:", InputKind.NAME, initial)

    private fun onName(text: String) {
        val n = cleanName(text)
        if (n == null) { notice("Enter a valid name.") { askName(text) }; return }
        name = n
        when (action) {
            Action.SEND, Action.POCHI -> { env.contacts.putPhone(number, n); askAmount() }
            Action.PAYBILL -> { env.contacts.putPaybill(number, n, ""); askAccount() }
            Action.TILL -> { env.contacts.putTill(number, n); askAmount() }
        }
    }

    // ---------------- amount and confirmation ----------------
    private fun askAmount(initial: String = "") = input(Phase.AMOUNT, "Enter amount:", InputKind.AMOUNT, initial)

    private fun onAmount(text: String) {
        val t = text.trim()
        val v = if (Regex("\\d+(\\.\\d{1,2})?").matches(t)) t.toDouble() else 0.0
        when {
            v <= 0.0 -> notice("Enter an amount greater than 0") { askAmount(text) }
            v > MAX_AMOUNT -> notice("Amount is above the limit of Ksh 250,000") { askAmount(text) }
            v > env.balance() -> notice("Not enough balance.") { askAmount(text) }
            else -> { amount = v; confirm() }
        }
    }

    private fun confirm() {
        val a = money(amount)
        val msg = when (action) {
            Action.SEND -> "Send $a to $name $number?"
            Action.POCHI -> "Send $a to $name $number (Pochi la Biashara)?"
            Action.PAYBILL -> "Pay $a to $name $number account $account?"
            Action.TILL -> "Pay $a to $name till $number?"
        }
        phase = Phase.CONFIRM; step = Step.Confirm(msg)
    }

    // ---------------- PIN ----------------
    private fun lockedNotice(mins: Int) =
        notice("Your PIN is locked. Try again in $mins ${if (mins == 1) "minute" else "minutes"}.") { end() }

    private fun startPin() {
        val mins = env.pin.lockMinutesLeft()
        when {
            mins > 0 -> lockedNotice(mins)
            !env.pin.hasPin() -> input(Phase.PIN_CREATE, "Create a 4-digit PIN:", InputKind.PIN)
            else -> input(Phase.PIN_ENTER, "Enter PIN:", InputKind.PIN)
        }
    }

    private fun onPinCreate(text: String) {
        if (!Regex("\\d{4}").matches(text)) { notice("PIN must be exactly 4 digits.") { startPin() }; return }
        newPin = text
        input(Phase.PIN_CONFIRM, "Confirm your PIN:", InputKind.PIN)
    }

    private fun onPinConfirm(text: String) {
        val first = newPin
        newPin = ""
        if (text != first) { notice("PINs do not match. Try again.") { startPin() }; return }
        env.pin.create(first)
        startProcessing()                 // the PIN is not asked a second time in this payment
    }

    private fun onPinEnter(text: String) {
        when (val r = env.pin.verify(text)) {
            PinCheck.Ok -> startProcessing()
            is PinCheck.Wrong -> notice("Wrong PIN. ${r.attemptsLeft} ${if (r.attemptsLeft == 1) "attempt" else "attempts"} left.") { startPin() }
            is PinCheck.Locked -> lockedNotice(r.minutesLeft)
        }
    }

    // ---------------- processing ----------------
    private fun startProcessing() {
        if (amount > env.balance()) { notice("Not enough balance.") { end() }; return }   // checked again right before paying
        val kind = when (action) { Action.SEND -> PayKind.SEND; Action.POCHI -> PayKind.POCHI; Action.PAYBILL -> PayKind.PAYBILL; Action.TILL -> PayKind.TILL }
        request = PaymentRequest(kind, name, number, if (action == Action.PAYBILL) account else "", amount)
        phase = Phase.PROCESS; step = Step.Processing
    }
}
