package com.smartmessages.app

import org.junit.Assert.*
import org.junit.Test

class ToolkitIntegrationTest {
    private fun pay(ref: String, ts: Long) = DemoPayment(ref, PayKind.TILL, "", "12345", "", 10.0, 0.0, 90.0, ts)

    @Test fun installDecision() {
        assertEquals(InstallAction.INSTALL, InstallDecision.decide(null, 5))
        assertEquals(InstallAction.UPDATE, InstallDecision.decide(4, 5))
        assertEquals(InstallAction.NONE, InstallDecision.decide(5, 5))
        assertEquals(InstallAction.NONE, InstallDecision.decide(6, 5))
        assertEquals(InstallAction.NONE, InstallDecision.decide(null, null))   // this build carries no Toolkit
    }

    @Test fun updaterPicksSmartMessagesEvenWhenToolkitIsListedFirst() {
        val assets = listOf("SmartToolkit.apk" to "https://x/toolkit", "SmartMessages.apk" to "https://x/messages", "notes.txt" to "https://x/n")
        assertEquals("https://x/messages", Updater.chooseApk(assets))
        assertNull(Updater.chooseApk(listOf("SmartToolkit.apk" to "https://x/toolkit")))
        assertNull(Updater.chooseApk(emptyList()))
    }

    @Test fun mergeKeepsBothListsNewestFirstWithoutDuplicates() {
        val merged = PaymentStore.merge(
            listOf(pay("SM222222", 100), pay("SM333333", 300)),
            listOf(pay("SM444444", 400), pay("SM333333", 300), pay("SM555555", 200)),
        )
        assertEquals(listOf("SM444444", "SM333333", "SM555555", "SM222222"), merged.map { it.ref })
    }
}
