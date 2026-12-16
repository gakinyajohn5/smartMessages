package com.smartmessages.app

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class PaymentsTest {

    private fun req(kind: PayKind, number: String, account: String = "", amount: Double = 500.0, who: String = "") =
        PaymentRequest(kind, who, number, account, amount)

    // ---- validatePayment ----
    @Test fun phoneRules() {
        assertNull(validatePayment(req(PayKind.SEND, "0712345678")))
        assertNull(validatePayment(req(PayKind.POCHI, "0112345678")))
        assertEquals("Enter a valid 10-digit phone number (07\u2026 or 01\u2026)", validatePayment(req(PayKind.SEND, "0612345678")))
        assertEquals("Enter a valid 10-digit phone number (07\u2026 or 01\u2026)", validatePayment(req(PayKind.SEND, "071234567")))
    }

    @Test fun paybillAndTillRules() {
        assertNull(validatePayment(req(PayKind.PAYBILL, "123456", "ABC")))
        assertEquals("Enter a 5 to 7 digit paybill number", validatePayment(req(PayKind.PAYBILL, "1234", "ABC")))
        assertEquals("Enter the account number", validatePayment(req(PayKind.PAYBILL, "123456", " ")))
        assertNull(validatePayment(req(PayKind.TILL, "12345")))
        assertEquals("Enter a 5 to 7 digit till number", validatePayment(req(PayKind.TILL, "12345678")))
    }

    @Test fun amountRules() {
        assertEquals("Enter an amount greater than 0", validatePayment(req(PayKind.TILL, "12345", amount = 0.0)))
        assertEquals("Amount is above the limit of Ksh 250,000", validatePayment(req(PayKind.TILL, "12345", amount = 250_000.01)))
        assertNull(validatePayment(req(PayKind.TILL, "12345", amount = 250_000.0)))
    }

    // ---- fee ----
    @Test fun feeIsAlwaysZero() {
        PayKind.values().forEach {
            assertEquals(0.0, feeFor(it, 1.0), 0.0)
            assertEquals(0.0, feeFor(it, 200_000.0), 0.0)
        }
    }

    // ---- references ----
    @Test fun refFormatAndUniqueness() {
        val g = SimulatedGateway()
        val re = Regex("^TEST-[0-9]{6}$")
        val seen = HashSet<String>()
        repeat(10_000) {
            val r = g.newRef()
            assertTrue(r, re.matches(r))
            seen.add(r)
        }
        assertTrue("only ${seen.size} unique", seen.size > 9_900)
    }

    @Test fun refAvoidsTakenOnes() {
        var calls = 0
        val g = SimulatedGateway(isRefTaken = { calls++ < 3 })
        g.newRef()
        assertEquals(4, calls) // three taken, the fourth is accepted
    }

    @Test fun refGivesUpAfter20Tries() {
        var calls = 0
        val g = SimulatedGateway(isRefTaken = { calls++; true })
        val r = g.newRef()
        assertEquals(20, calls)
        assertTrue(Regex("^TEST-[0-9]{6}$").matches(r))
    }

    // ---- gateway ----
    @Test fun gatewaySuccessAndBalance() = runBlocking {
        val r = SimulatedGateway().pay(req(PayKind.SEND, "0712345678", who = "john mwangi"), 50_000.0)
        val p = (r as PaymentResult.Success).payment
        assertEquals("JOHN MWANGI", p.recipient)
        assertEquals(0.0, p.fee, 0.0)
        assertEquals(49_500.0, p.balanceAfter, 0.0)
    }

    @Test fun gatewayNotEnoughBalance() = runBlocking {
        val r = SimulatedGateway().pay(req(PayKind.SEND, "0712345678", amount = 600.0), 500.0)
        assertEquals(PaymentResult.Failure("Not enough balance"), r)
    }

    // ---- message text ----
    private fun pay(kind: PayKind, who: String, number: String, account: String = "", fee: Double = 0.0): DemoPayment {
        val ts = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 16, 21, 5, 0) }.timeInMillis
        return DemoPayment("TEST-048213", kind, who, number, account, 500.0, fee, 49_500.0, ts)
    }

    @Test fun sendMessage() {
        assertEquals(
            "SIMULATION \u2014 NOT A REAL PAYMENT\nTEST-048213 simulated. Ksh500.00 sent to JOHN MWANGI 07******78 on 16/12/26 at 9:05 PM. " +
                "Test balance is Ksh49,500.00.",
            PaymentMessage.plain(pay(PayKind.SEND, "JOHN MWANGI", "0712345678"))
        )
    }

    @Test fun pochiMessage() {
        val t = PaymentMessage.plain(pay(PayKind.POCHI, "JANE", "0112345678"))
        assertTrue(t, t.contains("sent to JANE 01******78 on "))
    }

    @Test fun paybillMessage() {
        assertTrue(PaymentMessage.plain(pay(PayKind.PAYBILL, "KPLC", "888880", "ABC123")).contains("sent to KPLC for account ABC123 on "))
        assertTrue(PaymentMessage.plain(pay(PayKind.PAYBILL, "", "888880", "ABC123")).contains("sent to 888880 for account ABC123 on "))
    }

    @Test fun tillMessage() {
        assertTrue(PaymentMessage.plain(pay(PayKind.TILL, "MAMA MBOGA", "123456")).contains("paid to MAMA MBOGA on "))
        assertTrue(PaymentMessage.plain(pay(PayKind.TILL, "", "123456")).contains("paid to 123456 on "))
    }

    @Test fun noTransactionCostWhenFeeIsZero() {
        PayKind.values().forEach {
            assertFalse(PaymentMessage.plain(pay(it, "X", "0712345678", "A")).contains("Transaction cost"))
        }
    }

    @Test fun everyMessageIsMarkedAsSimulation() {
        PayKind.values().forEach {
            val t = PaymentMessage.plain(pay(it, "X", "0712345678", "A"))
            assertTrue(t, t.startsWith(PaymentMessage.BANNER + "\n"))
            assertFalse(t, t.contains("M-PESA") || t.contains("Confirmed") || t.contains("http"))
        }
    }

    @Test fun maskKeepsOtherNumbers() {
        assertEquals("07******78", PaymentMessage.maskPhone("0712345678"))
        assertEquals("123456", PaymentMessage.maskPhone("123456"))
    }
}
