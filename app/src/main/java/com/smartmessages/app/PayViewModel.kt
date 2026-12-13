package com.smartmessages.app

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PayState(
    val balance: Double = START_BALANCE,
    val payments: List<DemoPayment> = emptyList(), // newest first
    val busy: Boolean = false,
    val error: String? = null,
    val receipt: DemoPayment? = null,
)

const val START_BALANCE = 50_000.0

class PayViewModel(app: Application) : AndroidViewModel(app) {

    // Swap this for a DarajaGateway when integrating with Safaricom.
    private val gateway: PaymentGateway = SimulatedGateway()

    private val prefs = app.getSharedPreferences("demo_wallet", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<PayState> = _state.asStateFlow()

    init {
        AccessGate.init(app)
        applyPendingCredit()
        // A redeemed access code can top up the balance while this screen is alive.
        viewModelScope.launch { AccessGate.credits.collect { applyPendingCredit() } }
        // Balance already finished (e.g. the app was closed before the lock screen appeared).
        if (_state.value.balance < 1.0) AccessGate.lockDepleted(app)
    }

    private fun applyPendingCredit() {
        val credit = AccessGate.takePendingCredit()
        if (credit > 0) {
            _state.value = _state.value.copy(balance = _state.value.balance + credit)
            save()
        }
    }

    fun pay(request: PaymentRequest) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true, error = null, receipt = null)
        viewModelScope.launch {
            when (val result = gateway.pay(request, _state.value.balance)) {
                is PaymentResult.Failure ->
                    _state.value = _state.value.copy(busy = false, error = result.reason)
                is PaymentResult.Success -> {
                    val p = result.payment
                    _state.value = _state.value.copy(
                        busy = false,
                        balance = p.balanceAfter,
                        payments = listOf(p) + _state.value.payments,
                        receipt = p,
                    )
                    save()
                    PaymentStore.notifyChanged()   // adds the message to the M-PESA slot in the inbox
                    // 1) Truecaller-style floating card over any app (needs "Display over other apps").
                    //    A quiet copy stays in the notification bar so the payment is not lost.
                    // 2) Otherwise a normal heads-up notification that stays until read/dismissed.
                    // 3) If notifications are blocked too, an in-app card that stays until dismissed.
                    val ctx = getApplication<Application>()
                    val shown = runCatching { OverlayCard.showPayment(ctx, p) }.getOrDefault(false)
                    if (shown) {
                        Notifier.showPayment(ctx, p, quiet = true)
                    } else if (!Notifier.showPayment(ctx, p)) {
                        PopupBus.emit(
                            PopupEvent(
                                title = "M-PESA",
                                label = "${PaymentMessage.amountText(p)} \u00B7 ${p.kind.label}",
                                preview = PaymentMessage.plain(p),
                                tone = Tone.VERIFIED,
                                sticky = true,
                                blue = true,
                            )
                        )
                    }
                }
            }
        }
    }

    fun dismissReceipt() {
        _state.value = _state.value.copy(receipt = null)
        // Balance finished: lock the app until a new access code is entered.
        if (_state.value.balance < 1.0) AccessGate.lockDepleted(getApplication())
    }
    fun clearError() { _state.value = _state.value.copy(error = null) }

    fun resetDemo() {
        _state.value = PayState()
        save()
        PaymentStore.notifyChanged()
    }

    private fun save() {
        prefs.edit()
            .putString("balance", _state.value.balance.toString())
            .putString("payments", PaymentStore.toJson(_state.value.payments))
            .apply()
    }

    private fun load(): PayState {
        val balance = prefs.getString("balance", null)?.toDoubleOrNull() ?: START_BALANCE
        val payments = PaymentStore.fromJson(prefs.getString("payments", "[]"))
        return PayState(balance = balance, payments = payments)
    }
}
