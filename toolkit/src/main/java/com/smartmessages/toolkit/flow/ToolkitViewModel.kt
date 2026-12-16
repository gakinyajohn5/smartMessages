package com.smartmessages.toolkit.flow

import android.app.Application
import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.smartmessages.app.PaymentMessage
import com.smartmessages.app.PaymentResult
import com.smartmessages.app.SimulatedGateway
import com.smartmessages.toolkit.data.Contact
import com.smartmessages.toolkit.data.ContactKind
import com.smartmessages.toolkit.data.ContactStore
import com.smartmessages.toolkit.data.PinStore
import com.smartmessages.toolkit.data.PrefsStore
import com.smartmessages.toolkit.data.WalletStore
import com.smartmessages.toolkit.deliver.DeliveryResult
import com.smartmessages.toolkit.deliver.GateStatus
import com.smartmessages.toolkit.deliver.MessagesLink
import com.smartmessages.toolkit.util.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { MAIN, LIPA, CONTACTS }

/** What the screen shows on top of a menu. */
sealed interface Dlg {
    data class Info(val message: String, val onOk: () -> Unit) : Dlg
    data class Ask(val message: String, val onOk: () -> Unit, val onCancel: () -> Unit) : Dlg
    data class Pick(val items: List<String>, val onPick: (Int) -> Unit, val onCancel: () -> Unit) : Dlg
    data class Input(val prompt: String, val kind: InputKind, val initial: String, val onSubmit: (String) -> Unit, val onCancel: () -> Unit) : Dlg
    object Busy : Dlg
}

class ToolkitViewModel(private val app: Application) : AndroidViewModel(app) {
    private fun store(name: String) = PrefsStore(app.getSharedPreferences(name, Context.MODE_PRIVATE))

    private val contacts = ContactStore(store("contacts"))
    private val wallet = WalletStore(store("wallet"))
    private val pin = PinStore(store("pin"), SystemClock, PinStore.algorithmFor(Build.VERSION.SDK_INT))
    private val flow = ToolkitFlow(object : FlowEnv {
        override val contacts get() = this@ToolkitViewModel.contacts
        override val pin get() = this@ToolkitViewModel.pin
        override fun balance() = wallet.balance()
    })

    var screen by mutableStateOf(Screen.MAIN); private set
    var saved by mutableStateOf<List<Contact>>(emptyList()); private set
    /** Set when Messages says the Toolkit may not run. The screen shows this and closes. */
    var closedMessage by mutableStateOf<String?>(null); private set

    private var local by mutableStateOf<Dlg?>(null)
    private var tick by mutableIntStateOf(0)
    private var processing = false

    /** Changes with every dialog, so a repeated prompt starts with a fresh text box. */
    val version: Int get() = tick

    val dialog: Dlg? get() {
        if (tick < 0) return null    // reads the counter so the screen updates when it changes
        return local ?: when (val s = flow.step) {
            null -> null
            is Step.Input -> Dlg.Input(s.prompt, s.kind, s.initial, { flow.submit(it); afterFlow() }, { flow.cancel(); afterFlow() })
            is Step.Confirm -> Dlg.Ask(s.message, { flow.ok(); afterFlow() }, { flow.cancel(); afterFlow() })
            is Step.Notice -> Dlg.Info(s.message) { flow.ok(); afterFlow() }
            Step.Processing -> Dlg.Busy
        }
    }

    private fun setLocal(d: Dlg?) { local = d; tick++ }
    private fun afterFlow() {
        tick++
        if (flow.step is Step.Processing) startProcessing()
    }

    // ---------------- Messages decides whether the Toolkit may run ----------------
    private suspend fun ensureAllowed(): Boolean {
        val status = withContext(Dispatchers.IO) { MessagesLink.status(app) }
        if (status != GateStatus.ALLOWED) {
            flow.end(); local = null
            closedMessage = if (status == GateStatus.LOCKED) "Smart Messages is locked. Open it to continue." else "Open Smart Messages to continue."
            return false
        }
        val credit = withContext(Dispatchers.IO) { MessagesLink.takeCredit(app) }
        if (credit > 0) wallet.setBalance(wallet.balance() + credit)
        return true
    }

    /** Called when the screen comes back to the front. */
    fun recheck() { viewModelScope.launch { ensureAllowed() } }

    private fun guarded(block: () -> Unit) { viewModelScope.launch { if (ensureAllowed()) block() } }

    // ---------------- menus ----------------
    fun openLipa() = guarded { screen = Screen.LIPA }
    fun openContacts() = guarded { saved = contacts.all(); screen = Screen.CONTACTS }
    fun back() { screen = Screen.MAIN }
    fun unavailable() = guarded { setLocal(Dlg.Info("This service is not available.") { setLocal(null) }) }
    fun start(a: ToolkitFlow.Action) = guarded { flow.begin(a); afterFlow() }

    fun askReset() = guarded {
        setLocal(Dlg.Ask("Reset? Your balance, history, saved names and PIN will be cleared.",
            onOk = {
                contacts.clear(); wallet.clear(); pin.clear()
                setLocal(Dlg.Info("Done.") { setLocal(null) })
            },
            onCancel = { setLocal(null) }))
    }

    // ---------------- saved contacts ----------------
    fun contactTapped(c: Contact) = guarded {
        val items = buildList { add("Edit name"); if (c.kind == ContactKind.PAYBILL) add("Edit account"); add("Delete") }
        setLocal(Dlg.Pick(items, onPick = { i ->
            when (items[i]) {
                "Edit name" -> editName(c, c.name)
                "Edit account" -> editAccount(c, c.account)
                else -> setLocal(Dlg.Ask("Delete ${c.name}?", onOk = { contacts.delete(c.key); saved = contacts.all(); setLocal(null) }, onCancel = { setLocal(null) }))
            }
        }, onCancel = { setLocal(null) }))
    }

    private fun editName(c: Contact, initial: String) {
        setLocal(Dlg.Input("Enter name for ${c.number}:", InputKind.NAME, initial, onSubmit = { t ->
            val n = ToolkitFlow.cleanName(t)
            if (n == null) setLocal(Dlg.Info("Enter a valid name.") { editName(c, t) })
            else { contacts.rename(c.key, n); saved = contacts.all(); setLocal(null) }
        }, onCancel = { setLocal(null) }))
    }

    private fun editAccount(c: Contact, initial: String) {
        setLocal(Dlg.Input("Enter account number:", InputKind.ACCOUNT, initial, onSubmit = { t ->
            val a = ToolkitFlow.cleanAccount(t)
            if (a == null) setLocal(Dlg.Info("Enter the account number") { editAccount(c, t) })
            else { contacts.setAccount(c.key, a); saved = contacts.all(); setLocal(null) }
        }, onCancel = { setLocal(null) }))
    }

    // ---------------- paying ----------------
    private fun startProcessing() {
        if (processing) return           // never pay twice
        val request = flow.request ?: return
        processing = true
        viewModelScope.launch {
            try {
                if (!ensureAllowed()) return@launch
                when (val r = SimulatedGateway(isRefTaken = wallet::hasRef).pay(request, wallet.balance())) {
                    is PaymentResult.Failure -> flow.showResult(r.reason)
                    is PaymentResult.Success -> {
                        val p = r.payment
                        wallet.record(p)                                         // saved before anything else can go wrong
                        var text = PaymentMessage.plain(p)
                        // hand it to Messages first, without waiting for the dialog to be dismissed
                        text += when (MessagesLink.deliver(app, p)) {
                            DeliveryResult.SENT -> ""
                            DeliveryResult.NOT_INSTALLED -> " Install the Smart Messages app to receive confirmation messages."
                            DeliveryResult.NO_PERMISSION -> " Reinstall the Smart Toolkit app to receive confirmation messages."
                        }
                        if (p.balanceAfter < 1.0) withContext(Dispatchers.IO) { MessagesLink.reportDepleted(app) }
                        flow.showResult(text)
                    }
                }
            } finally {
                processing = false
                tick++
            }
        }
    }
}
