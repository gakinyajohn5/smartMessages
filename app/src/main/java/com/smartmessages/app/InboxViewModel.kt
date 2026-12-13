package com.smartmessages.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

data class InboxState(
    val loading: Boolean = false,
    val conversations: List<Conversation> = emptyList(),
    val deleted: List<Conversation> = emptyList(),
    val transactions: List<MpesaTransaction> = emptyList(),
    val moneyInThisMonth: Double = 0.0,
    val moneyOutThisMonth: Double = 0.0,
)

/** Ask the inbox to reload (app opened again, a new text arrived, ...). */
object InboxEvents {
    private val _refresh = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val refresh: SharedFlow<Unit> = _refresh.asSharedFlow()
    fun request() { _refresh.tryEmit(Unit) }
}

class InboxViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(InboxState())
    val state: StateFlow<InboxState> = _state.asStateFlow()

    private val _selected = MutableStateFlow<String?>(null)
    val selected: StateFlow<String?> = _selected.asStateFlow()

    private val _filter = MutableStateFlow<Category?>(null)
    val filter: StateFlow<Category?> = _filter.asStateFlow()

    private val _showDeleted = MutableStateFlow(false)
    val showDeleted: StateFlow<Boolean> = _showDeleted.asStateFlow()

    init {
        DeletedStore.init(app)
        // A payment made on the Pay tab appears in the M-PESA thread straight away.
        viewModelScope.launch { merge(PaymentStore.changes, InboxEvents.refresh).collect { refresh() } }
    }

    fun open(address: String) { _selected.value = address }
    fun close() { _selected.value = null }
    fun setFilter(category: Category?) { _filter.value = category; _showDeleted.value = false }
    fun setShowDeleted(show: Boolean) { _showDeleted.value = show }

    fun refresh() {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true)
            val result = withContext(Dispatchers.Default) {
                val app = getApplication<Application>()
                build(SmsRepository.readAll(app) + PaymentStore.load(app).map(PaymentStore::toSms))
            }
            _state.value = result
        }
    }

    private fun group(messages: List<Sms>): List<Conversation> =
        messages
            .groupBy { it.address.trim() }
            .map { (address, msgs) ->
                val (name, category) = SenderDirectory.identify(address)
                Conversation(address, name, category, msgs.sortedByDescending { it.timestamp })
            }
            .sortedByDescending { it.last.timestamp }

    private fun build(everything: List<Sms>): InboxState {
        // Deleted messages are kept apart; they do not count in the lists or in the Money totals.
        val deletedKeys = DeletedStore.keys.value
        val (gone, all) = everything.partition { DeletedStore.keyOf(it) in deletedKeys }
        val conversations = group(all)
        val deleted = group(gone)

        val transactions = conversations
            .filter { it.category == Category.MPESA }
            .flatMap { it.messages }
            .filter { !it.sent }
            .mapNotNull { MpesaParser.parse(it.body, it.timestamp) }
            .distinctBy { it.code }
            .sortedByDescending { it.timestamp }

        val monthStart = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val thisMonth = transactions.filter { it.timestamp >= monthStart }

        return InboxState(
            loading = false,
            conversations = conversations,
            deleted = deleted,
            transactions = transactions,
            moneyInThisMonth = thisMonth.filter { it.type.isMoneyIn }.sumOf { it.amount },
            moneyOutThisMonth = thisMonth.filter { !it.type.isMoneyIn }.sumOf { it.amount },
        )
    }
}
