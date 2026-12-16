package com.smartmessages.app

import org.junit.Assert.*
import org.junit.Test

class ToolkitContractTest {
    private fun p(kind: PayKind = PayKind.SEND, number: String = "0712345678", account: String = "") =
        DemoPayment("TEST-048213", kind, "JOHN", number, account, 500.0, 0.0, 49_500.0, 1_700_000_000_000L)

    private fun roundTrip(x: DemoPayment) = ToolkitContract.decode(ToolkitContract.encode(x)::get)

    @Test fun everyKindRoundTrips() {
        assertEquals(p(), roundTrip(p()))
        assertEquals(p(PayKind.POCHI), roundTrip(p(PayKind.POCHI)))
        assertEquals(p(PayKind.PAYBILL, "888880", "ABC1"), roundTrip(p(PayKind.PAYBILL, "888880", "ABC1")))
        assertEquals(p(PayKind.TILL, "123456"), roundTrip(p(PayKind.TILL, "123456")))
    }

    @Test fun feeIsAlwaysSentAsZero() {
        assertEquals(0.0, ToolkitContract.encode(p().copy(fee = 7.0))[ToolkitContract.K_FEE])
    }

    @Test fun extrasUseTheExactKeysAndTypes() {
        val m = ToolkitContract.encode(p())
        assertEquals(setOf("ref", "kind", "recipient", "number", "account", "amount", "fee", "balance_after", "timestamp", "version"), m.keys)
        assertTrue(m["amount"] is Double && m["timestamp"] is Long && m["version"] is Int && m["ref"] is String)
        assertFalse(m.keys.any { it.contains("pin", ignoreCase = true) })
    }

    private fun bad(key: String, value: Any?) {
        val m = ToolkitContract.encode(p()).toMutableMap()
        if (value == null) m.remove(key) else m[key] = value
        assertNull("$key=$value", ToolkitContract.decode(m::get))
    }

    @Test fun malformedBroadcastsAreRejected() {
        ToolkitContract.encode(p()).keys.forEach { bad(it, null) }                 // any missing key
        bad("ref", "UL5A2BC3D4"); bad("ref", "TEST-12345"); bad("ref", "SM4K2L9X")   // not our format
        bad("kind", "LOAN"); bad("kind", 3)
        bad("amount", 0.0); bad("amount", -5.0); bad("amount", 250_001.0); bad("amount", Double.NaN); bad("amount", "500")
        bad("number", "12"); bad("number", "0612345678")
        bad("timestamp", 0L); bad("timestamp", 5)                                  // Int instead of Long
        bad("version", 2); bad("version", "1")
        bad("balance_after", -1.0); bad("fee", -1.0)
        bad("recipient", "X".repeat(61)); bad("account", "A".repeat(41))
        assertNull(ToolkitContract.decode { null })
    }
}
