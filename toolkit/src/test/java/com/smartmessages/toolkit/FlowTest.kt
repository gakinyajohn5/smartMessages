package com.smartmessages.toolkit

import com.smartmessages.app.PayKind
import com.smartmessages.toolkit.data.*
import com.smartmessages.toolkit.flow.*
import com.smartmessages.toolkit.flow.ToolkitFlow.Action
import com.smartmessages.toolkit.util.Clock
import org.junit.Assert.*
import org.junit.Test

class FlowTest {
    private class Clk(var t: Long = 5_000_000L) : Clock { override fun now() = t }
    private class Env(val clock: Clk = Clk(), var bal: Double = 50_000.0) : FlowEnv {
        val kv = MemoryStore()
        override val contacts = ContactStore(kv)
        override val pin = PinStore(MemoryStore(), clock, iterations = 1000)
        override fun balance() = bal
    }

    private fun ToolkitFlow.prompt() = (step as Step.Input).prompt
    private fun ToolkitFlow.note() = (step as Step.Notice).message
    private fun ToolkitFlow.ask() = (step as Step.Confirm).message

    // Walk a Send Money payment up to the PIN dialog.
    private fun sendTo(env: Env, f: ToolkitFlow = ToolkitFlow(env), phone: String = "0712345678", name: String? = "John Mwangi"): ToolkitFlow {
        f.begin(Action.SEND)
        f.submit(phone)
        if (name != null && (f.step as? Step.Input)?.kind == InputKind.NAME) f.submit(name)   // skipped for a saved number
        f.submit("500")
        f.ok()
        return f
    }

    // ---- Send Money ----
    @Test fun sendNewContactAsksNameAndSaves() {
        val env = Env(); val f = ToolkitFlow(env)
        f.begin(Action.SEND)
        assertEquals("Enter phone number:", f.prompt())
        f.submit("712345678")                                   // 9-digit form is normalised
        assertEquals("Enter name for 0712345678:", f.prompt())
        f.submit("john mwangi")
        assertEquals("JOHN MWANGI", env.contacts.phone("0712345678")?.name)   // saved immediately
        assertEquals("Enter amount:", f.prompt())
        f.submit("500")
        assertEquals("Send Ksh500.00 to JOHN MWANGI 0712345678?", f.ask())
    }

    @Test fun savedContactSkipsNameStep() {
        val env = Env(); env.contacts.putPhone("0712345678", "JANE")
        val f = ToolkitFlow(env); f.begin(Action.SEND); f.submit("+254712345678")
        assertEquals("Enter amount:", f.prompt())
    }

    @Test fun invalidPhoneKeepsTextAndReturns() {
        val f = ToolkitFlow(Env()); f.begin(Action.SEND); f.submit("0612345678")
        assertEquals("Enter a valid 10-digit phone number (07\u2026 or 01\u2026)", f.note())
        f.ok()
        assertEquals("0612345678", (f.step as Step.Input).initial)
    }

    @Test fun invalidNames() {
        val env = Env(); val f = ToolkitFlow(env); f.begin(Action.SEND); f.submit("0712345678")
        listOf("", "   ", "J0hn", "A".repeat(31), "john_mwangi", "...").forEach {
            f.submit(it); assertEquals("Enter a valid name.", f.note()); f.ok(); assertEquals("Enter name for 0712345678:", f.prompt())
        }
        assertNull(env.contacts.phone("0712345678"))
        f.submit("O'Neil-Smith Jr."); assertEquals("Enter amount:", f.prompt())
    }

    @Test fun amountRules() {
        val env = Env(bal = 1000.0); val f = ToolkitFlow(env); f.begin(Action.SEND); f.submit("0712345678"); f.submit("Amos")
        mapOf("0" to "Enter an amount greater than 0", "abc" to "Enter an amount greater than 0", "1.234" to "Enter an amount greater than 0",
            "250001" to "Amount is above the limit of Ksh 250,000", "1000.01" to "Not enough balance.").forEach { (input, msg) ->
            f.submit(input); assertEquals(input, msg, f.note()); f.ok(); assertEquals("Enter amount:", f.prompt())
        }
        f.submit("1000"); assertEquals("Send Ksh1,000.00 to AMOS 0712345678?", f.ask())
    }

    // ---- other flows ----
    @Test fun pochi() {
        val env = Env(); val f = ToolkitFlow(env); f.begin(Action.POCHI); f.submit("0112345678"); f.submit("Zawadi"); f.submit("250")
        assertEquals("Send Ksh250.00 to ZAWADI 0112345678 (Pochi la Biashara)?", f.ask())
        f.ok(); f.submit("1234"); f.submit("1234")
        assertEquals(PayKind.POCHI, f.request!!.kind)
    }

    @Test fun payBillNewThenSaved() {
        val env = Env(); val f = ToolkitFlow(env); f.begin(Action.PAYBILL)
        assertEquals("Enter business number:", f.prompt())
        f.submit("1234"); assertEquals("Enter a 5 to 7 digit paybill number", f.note()); f.ok()
        f.submit("888880"); assertEquals("Enter name for 888880:", f.prompt())
        f.submit("kplc"); assertEquals("Enter account number:", f.prompt())
        f.submit("!!"); assertEquals("Enter the account number", f.note()); f.ok()
        f.submit("abc123"); f.submit("500")
        assertEquals("Pay Ksh500.00 to KPLC 888880 account ABC123?", f.ask())
        assertEquals("ABC123", env.contacts.paybill("888880")?.account)
        // second time: name skipped, account pre-filled
        f.cancel(); f.begin(Action.PAYBILL); f.submit("888880")
        assertEquals("Enter account number:", f.prompt()); assertEquals("ABC123", (f.step as Step.Input).initial)
    }

    @Test fun buyGoods() {
        val env = Env(); val f = ToolkitFlow(env); f.begin(Action.TILL)
        f.submit("123"); assertEquals("Enter a 5 to 7 digit till number", f.note()); f.ok()
        f.submit("123456"); f.submit("Mama Mboga"); f.submit("75.5")
        assertEquals("Pay Ksh75.50 to MAMA MBOGA till 123456?", f.ask())
        f.cancel(); f.begin(Action.TILL); f.submit("123456")
        assertEquals("Enter amount:", f.prompt())                 // saved till skips the name
    }

    // ---- cancel everywhere ----
    @Test fun cancelAtEveryStepEndsTheFlow() {
        val steps = listOf<(ToolkitFlow) -> Unit>(
            { }, { it.submit("0712345678") }, { it.submit("0712345678"); it.submit("Bob") },
            { it.submit("0712345678"); it.submit("Bob"); it.submit("100") },
            { it.submit("0712345678"); it.submit("Bob"); it.submit("100"); it.ok() },
            { it.submit("0712345678"); it.submit("Bob"); it.submit("100"); it.ok(); it.submit("1234") },
        )
        steps.forEach { drive ->
            val f = ToolkitFlow(Env()); f.begin(Action.SEND); drive(f)
            assertNotNull(f.step); f.cancel(); assertNull(f.step); assertFalse(f.active)
        }
    }

    @Test fun cancelKeepsOnlyAlreadySavedName() {
        val env = Env(); val f = ToolkitFlow(env); f.begin(Action.SEND); f.submit("0712345678"); f.submit("Bob"); f.cancel()
        assertEquals("BOB", env.contacts.phone("0712345678")?.name)
    }

    // ---- balance checked again before paying ----
    @Test fun balanceCheckedAgainRightBeforePaying() {
        val env = Env(); val f = sendTo(env); f.submit("1234"); f.submit("1234")
        assertTrue(f.step is Step.Processing)
        env.bal = 100.0
        val g = ToolkitFlow(env); g.begin(Action.SEND); g.submit("0712345678"); g.submit("500"); g.ok()  // saved PIN path
        env.bal = 100.0
        g.submit("1234")
        assertEquals("Not enough balance.", g.note())
    }

    // ---- PIN ----
    @Test fun firstPaymentCreatesPinAndDoesNotAskTwice() {
        val env = Env(); val f = sendTo(env)
        assertEquals("Create a 4-digit PIN:", f.prompt()); f.submit("1234")
        assertEquals("Confirm your PIN:", f.prompt()); f.submit("1234")
        assertTrue(f.step is Step.Processing)                     // straight to processing, no "Enter PIN:"
        assertTrue(env.pin.hasPin())
        assertEquals(500.0, f.request!!.amount, 0.0); assertEquals("JOHN MWANGI", f.request!!.recipient)
    }

    @Test fun pinMismatchRestartsBoth() {
        val f = sendTo(Env()); f.submit("1234"); f.submit("4321")
        assertEquals("PINs do not match. Try again.", f.note()); f.ok()
        assertEquals("Create a 4-digit PIN:", f.prompt())
        f.submit("12"); assertEquals("PIN must be exactly 4 digits.", f.note())
    }

    @Test fun laterPaymentsAskForPin() {
        val env = Env(); env.pin.create("1234")
        val f = sendTo(env); assertEquals("Enter PIN:", f.prompt())
        f.submit("1234"); assertTrue(f.step is Step.Processing)
    }

    @Test fun wrongPinThreeTimesLocksThenExpires() {
        val env = Env(); env.pin.create("1234")
        val f = sendTo(env)
        f.submit("0000"); assertEquals("Wrong PIN. 2 attempts left.", f.note()); f.ok(); assertEquals("Enter PIN:", f.prompt())
        f.submit("0000"); assertEquals("Wrong PIN. 1 attempt left.", f.note()); f.ok()
        f.submit("0000"); assertEquals("Your PIN is locked. Try again in 30 minutes.", f.note()); f.ok()
        assertNull(f.step)                                        // the flow ended, no payment

        env.clock.t += 3 * 60_000
        val g = sendTo(env)                                       // reaching the PIN step while locked
        assertEquals("Your PIN is locked. Try again in 27 minutes.", g.note()); g.ok(); assertNull(g.step)

        env.clock.t += 27 * 60_000
        val h = sendTo(env); assertEquals("Enter PIN:", h.prompt()); h.submit("1234"); assertTrue(h.step is Step.Processing)
    }

    @Test fun correctPinResetsCounter() {
        val env = Env(); env.pin.create("1234")
        var f = sendTo(env); f.submit("1"); f.ok(); f.submit("2"); f.ok(); f.submit("1234")
        assertTrue(f.step is Step.Processing)
        f = sendTo(env); f.submit("0"); assertEquals("Wrong PIN. 2 attempts left.", f.note())
    }

    // ---- result ----
    @Test fun resultShownThenFlowEnds() {
        val env = Env(); val f = sendTo(env); f.submit("1234"); f.submit("1234")
        f.showResult("SM4K2L9X Confirmed. Ksh500.00 sent to ...")
        assertTrue(f.note().startsWith("SM4K2L9X Confirmed.")); f.ok()
        assertNull(f.step); assertNull(f.request)
    }

    @Test fun cancelDuringProcessingIsIgnored() {
        val f = sendTo(Env()); f.submit("1234"); f.submit("1234"); f.cancel()
        assertTrue(f.step is Step.Processing)
    }
}
