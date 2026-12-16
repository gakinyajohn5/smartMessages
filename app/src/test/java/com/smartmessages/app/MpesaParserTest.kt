package com.smartmessages.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MpesaParserTest {

    @Test fun received() {
        val t = MpesaParser.parse(
            "QGH7ABC123 Confirmed. You have received Ksh1,000.00 from JOHN DOE 0712345678 on 5/3/24 at 2:15 PM. " +
                "New M-PESA balance is Ksh2,500.50. Transaction cost, Ksh0.00.", 1L
        )
        assertNotNull(t)
        assertEquals(TxType.RECEIVED, t!!.type)
        assertEquals(1000.0, t.amount, 0.001)
        assertEquals("JOHN DOE 0712345678", t.counterparty)
        assertEquals(2500.50, t.balance!!, 0.001)
        assertEquals("QGH7ABC123", t.code)
    }

    @Test fun sent() {
        val t = MpesaParser.parse(
            "QGH7ABC124 Confirmed. Ksh500.00 sent to JANE DOE 0722222222 on 5/3/24 at 2:20 PM. " +
                "New M-PESA balance is Ksh2,000.50. Transaction cost, Ksh7.00.", 1L
        )
        assertEquals(TxType.SENT, t!!.type)
        assertEquals(500.0, t.amount, 0.001)
        assertEquals(7.0, t.cost!!, 0.001)
    }

    @Test fun paid() {
        val t = MpesaParser.parse(
            "QGH7ABC125 Confirmed. Ksh350.00 paid to KPLC PREPAID. on 5/3/24 at 2:30 PM.New M-PESA balance is Ksh1,650.50. " +
                "Transaction cost, Ksh0.00.", 1L
        )
        assertEquals(TxType.PAID, t!!.type)
        assertEquals("KPLC PREPAID", t.counterparty)
    }

    @Test fun airtime() {
        val t = MpesaParser.parse(
            "QGH7ABC126 Confirmed. You bought Ksh50.00 of airtime on 5/3/24 at 3:00 PM. New M-PESA balance is Ksh1,600.50.", 1L
        )
        assertEquals(TxType.AIRTIME, t!!.type)
    }

    @Test fun nonTransactionIsIgnored() {
        assertNull(MpesaParser.parse("Dial *334# to enjoy Fuliza.", 1L))
    }

    @Test fun rejectsEverySimulatedConfirmation() {
        PayKind.values().forEach {
            val p = DemoPayment("TEST-048213", it, "X", "0712345678", "A", 500.0, 0.0, 49_500.0, 1L)
            assertNull(MpesaParser.parse(PaymentMessage.plain(p), 1L))
        }
    }
}
