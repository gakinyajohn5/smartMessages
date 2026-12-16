package com.smartmessages.toolkit

import com.smartmessages.app.DemoPayment
import com.smartmessages.app.PayKind
import com.smartmessages.toolkit.data.*
import com.smartmessages.toolkit.util.Clock
import com.smartmessages.toolkit.util.PhoneNumber
import org.junit.Assert.*
import org.junit.Test

class PhoneNumberTest {
    @Test fun acceptedForms() {
        listOf("0712345678", "712345678", "254712345678", "+254712345678", "07 12-34 56(78)").forEach {
            assertEquals(it, "0712345678", PhoneNumber.normalize(it))
        }
        listOf("0112345678", "112345678", "254112345678", "+254112345678").forEach {
            assertEquals(it, "0112345678", PhoneNumber.normalize(it))
        }
    }

    @Test fun rejected() {
        listOf("", "abc", "07123abc78", "071234567", "07123456789", "0612345678", "0812345678",
            "2546123456789", "25471234567", "+25461234567", "++254712345678", "0712 345 67x").forEach {
            assertNull(it, PhoneNumber.normalize(it))
        }
    }
}

class ContactStoreTest {
    private val store = ContactStore(MemoryStore())

    @Test fun phoneAddUpdateDelete() {
        assertNull(store.phone("0712345678"))
        store.putPhone("0712345678", "JOHN MWANGI")
        assertEquals("JOHN MWANGI", store.phone("0712345678")?.name)
        store.rename("0712345678", "JOHN M")
        assertEquals("JOHN M", store.phone("0712345678")?.name)
        store.delete("0712345678")
        assertNull(store.phone("0712345678"))
    }

    @Test fun paybillKeepsAccountAndTillsAreSeparate() {
        store.putPaybill("888880", "KPLC", "ABC123")
        store.putTill("888880", "MAMA MBOGA")
        assertEquals("ABC123", store.paybill("888880")?.account)
        assertEquals("MAMA MBOGA", store.till("888880")?.name)
        store.setAccount("P:888880", "XYZ9")
        assertEquals("XYZ9", store.paybill("888880")?.account)
        assertEquals("KPLC", store.paybill("888880")?.name)
    }

    @Test fun sortedByNameAndKinds() {
        store.putPhone("0722000000", "ZAWADI")
        store.putPaybill("123456", "airtel", "A1")
        store.putTill("55555", "Mama")
        val all = store.all()
        assertEquals(listOf("airtel", "Mama", "ZAWADI"), all.map { it.name })
        assertEquals(listOf(ContactKind.PAYBILL, ContactKind.TILL, ContactKind.PHONE), all.map { it.kind })
        assertEquals("123456", all[0].number)
    }

    @Test fun clearAndPersistence() {
        val kv = MemoryStore()
        ContactStore(kv).putPhone("0712345678", "A")
        assertEquals("A", ContactStore(kv).phone("0712345678")?.name)   // a new instance sees saved data
        ContactStore(kv).clear()
        assertTrue(ContactStore(kv).all().isEmpty())
    }
}

class PinStoreTest {
    private class FakeClock(var t: Long = 1_000_000L) : Clock { override fun now() = t }

    private fun pin(kv: KeyValueStore = MemoryStore(), c: FakeClock = FakeClock()) =
        PinStore(kv, c, iterations = 1000)

    @Test fun createAndVerify() {
        val p = pin()
        assertFalse(p.hasPin())
        p.create("1234")
        assertTrue(p.hasPin())
        assertEquals(PinCheck.Ok, p.verify("1234"))
        assertEquals(PinCheck.Wrong(2), p.verify("0000"))
    }

    @Test fun neverStoresThePin() {
        val kv = MemoryStore()
        pin(kv).create("4821")
        listOf("pin_salt", "pin_hash", "pin_fails", "pin_lock_until").forEach { assertFalse(kv.get(it)?.contains("4821") == true) }
    }

    @Test fun hashDiffersPerSalt() {
        val a = MemoryStore(); val b = MemoryStore()
        pin(a).create("1234"); pin(b).create("1234")
        assertNotEquals(a.get("pin_salt"), b.get("pin_salt"))
        assertNotEquals(a.get("pin_hash"), b.get("pin_hash"))
    }

    @Test fun threeWrongLocksForThirtyMinutesAndSurvivesRestart() {
        val kv = MemoryStore(); val c = FakeClock()
        val p = pin(kv, c); p.create("1234")
        assertEquals(PinCheck.Wrong(2), p.verify("1111"))
        assertEquals(PinCheck.Wrong(1), p.verify("1111"))
        assertEquals(PinCheck.Locked(30), p.verify("1111"))
        c.t += 3 * 60_000
        val again = pin(kv, c)                                   // "app restarted"
        assertEquals(27, again.lockMinutesLeft())
        assertEquals(PinCheck.Locked(27), again.verify("1234"))  // even the right PIN is refused while locked
    }

    @Test fun lockExpires() {
        val kv = MemoryStore(); val c = FakeClock()
        val p = pin(kv, c); p.create("1234")
        repeat(3) { p.verify("9999") }
        c.t += 30 * 60_000
        assertEquals(0, p.lockMinutesLeft())
        assertEquals(PinCheck.Ok, p.verify("1234"))
    }

    @Test fun correctPinResetsCounter() {
        val p = pin(); p.create("1234")
        p.verify("1"); p.verify("2")
        assertEquals(PinCheck.Ok, p.verify("1234"))
        assertEquals(PinCheck.Wrong(2), p.verify("0"))           // counter started again from zero
    }

    @Test fun clearRemovesPinAndLock() {
        val c = FakeClock(); val p = pin(c = c); p.create("1234")
        repeat(3) { p.verify("0") }
        p.clear()
        assertFalse(p.hasPin()); assertEquals(0, p.lockMinutesLeft())
    }

    @Test fun realSettingsWork() {
        val p = PinStore(MemoryStore(), FakeClock())              // 120,000 iterations, SHA-256
        p.create("2468"); assertEquals(PinCheck.Ok, p.verify("2468"))
        assertEquals("PBKDF2WithHmacSHA1", PinStore.algorithmFor(24))
        assertEquals("PBKDF2WithHmacSHA256", PinStore.algorithmFor(26))
    }

    @Test(expected = IllegalArgumentException::class) fun rejectsBadPin() { pin().create("12a4") }
}

class WalletStoreTest {
    private fun pay(ref: String, bal: Double, t: Long) = DemoPayment(ref, PayKind.TILL, "SHOP", "12345", "", 100.0, 0.0, bal, t)

    @Test fun startsAtFiftyThousand() = assertEquals(50_000.0, WalletStore(MemoryStore()).balance(), 0.0)

    @Test fun recordKeepsNewestFirstAndSetsBalance() {
        val w = WalletStore(MemoryStore())
        w.record(pay("SM222222", 49_900.0, 1)); w.record(pay("SM333333", 49_800.0, 2))
        assertEquals(49_800.0, w.balance(), 0.0)
        assertEquals(listOf("SM333333", "SM222222"), w.payments().map { it.ref })
        assertTrue(w.hasRef("SM222222")); assertFalse(w.hasRef("SM999999"))
    }

    @Test fun keepsLast200() {
        val w = WalletStore(MemoryStore())
        repeat(205) { w.record(pay("SM%06d".format(it), 1.0, it.toLong())) }
        assertEquals(200, w.payments().size)
        assertEquals("SM000204", w.payments().first().ref)
    }

    @Test fun clearResets() {
        val w = WalletStore(MemoryStore()); w.record(pay("SM222222", 10.0, 1)); w.clear()
        assertEquals(50_000.0, w.balance(), 0.0); assertTrue(w.payments().isEmpty())
    }
}
