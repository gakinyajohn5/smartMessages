package com.smartmessages.toolkit

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.smartmessages.toolkit.flow.Dlg
import com.smartmessages.toolkit.flow.Screen
import com.smartmessages.toolkit.flow.ToolkitFlow.Action
import com.smartmessages.toolkit.flow.ToolkitViewModel
import com.smartmessages.toolkit.ui.ContactsScreen
import com.smartmessages.toolkit.ui.MenuRow
import com.smartmessages.toolkit.ui.MenuScreen
import com.smartmessages.toolkit.ui.Sim
import com.smartmessages.toolkit.ui.SimAskDialog
import com.smartmessages.toolkit.ui.SimBusyDialog
import com.smartmessages.toolkit.ui.SimInfoDialog
import com.smartmessages.toolkit.ui.SimInputDialog
import com.smartmessages.toolkit.ui.SimPickDialog

class ToolkitActivity : ComponentActivity() {
    private val vm: ToolkitViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ToolkitApp(vm) { finish() } }
    }

    override fun onResume() {
        super.onResume()
        vm.recheck()     // Messages decides every time the Toolkit comes to the front
    }
}

@Composable
private fun ToolkitApp(vm: ToolkitViewModel, close: () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(vm.closedMessage) {
        vm.closedMessage?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show(); close() }
    }
    BackHandler(enabled = vm.screen != Screen.MAIN) { vm.back() }

    Box(Modifier.fillMaxSize().background(Sim.bg)) {
        when (vm.screen) {
            Screen.MAIN -> MenuScreen(
                subheader = "SIM Toolkit",
                rows = listOf(
                    MenuRow("Send Money") { vm.start(Action.SEND) },
                    MenuRow("Withdraw Cash") { vm.unavailable() },
                    MenuRow("Buy Airtime") { vm.unavailable() },
                    MenuRow("Loans and Savings") { vm.unavailable() },
                    MenuRow("Lipa na M-PESA") { vm.openLipa() },
                    MenuRow("My Account") { vm.unavailable() },
                ),
                onReset = { vm.askReset() },
                onTripleTap = { vm.openContacts() },
            )
            Screen.LIPA -> MenuScreen(
                subheader = "SIM Toolkit",
                rows = listOf(
                    MenuRow("Pay Bill") { vm.start(Action.PAYBILL) },
                    MenuRow("Buy Goods") { vm.start(Action.TILL) },
                    MenuRow("Pochi la Biashara") { vm.start(Action.POCHI) },
                ),
                onReset = { vm.askReset() },
            )
            Screen.CONTACTS -> ContactsScreen(vm.saved) { vm.contactTapped(it) }
        }

        key(vm.version) {
            when (val d = vm.dialog) {
                null -> {}
                is Dlg.Info -> SimInfoDialog(d.message, d.onOk)
                is Dlg.Ask -> SimAskDialog(d.message, d.onOk, d.onCancel)
                is Dlg.Pick -> SimPickDialog(d.items, d.onPick, d.onCancel)
                is Dlg.Input -> SimInputDialog(d.prompt, d.kind, d.initial, d.onSubmit, d.onCancel)
                Dlg.Busy -> SimBusyDialog()
            }
        }
    }
}
