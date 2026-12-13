package com.smartmessages.app

import androidx.compose.foundation.background
import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.mutableLongStateOf
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val moneyFmt = DecimalFormat("#,##0.00")
private fun ksh(v: Double) = "Ksh ${moneyFmt.format(v)}"
private fun time(ts: Long) = SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(ts))

// ---------------------------------------------------------------- Home (Chats | Money)

/** Whether the Pay tab is showing. It starts hidden and hides again whenever the app leaves the screen. */
object PayVisibility {
    val visible = MutableStateFlow(false)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: InboxViewModel, payVm: PayViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val payVisible by PayVisibility.visible.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    // The Pay tab is hidden. Tap the word "Messages" three times quickly to show or hide it.
    val current = if (tab == 2 && !payVisible) 0 else tab
    var taps by remember { mutableIntStateOf(0) }
    var lastTap by remember { mutableLongStateOf(0L) }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            "Messages", fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                val now = SystemClock.elapsedRealtime()
                                taps = if (now - lastTap > 1500) 1 else taps + 1
                                lastTap = now
                                if (taps >= 3) {
                                    taps = 0
                                    PayVisibility.visible.value = !PayVisibility.visible.value
                                    if (tab == 2) tab = 0
                                }
                            },
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
                TabRow(
                    selectedTabIndex = current,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    Tab(selected = current == 0, onClick = { tab = 0 }, text = { Text("Chats") })
                    Tab(selected = current == 1, onClick = { tab = 1 }, text = { Text("Money") })
                    if (payVisible) Tab(selected = current == 2, onClick = { tab = 2 }, text = { Text("Pay") })
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (current) {
                0 -> ChatsTab(state, filter, vm)
                1 -> MoneyTab(state)
                else -> PayScreen(payVm)
            }
        }
    }
}

@Composable
private fun ChatsTab(state: InboxState, filter: Category?, vm: InboxViewModel) {
    val showDeleted by vm.showDeleted.collectAsStateWithLifecycle()
    var target by remember { mutableStateOf<Conversation?>(null) }
    val source = if (showDeleted) state.deleted else state.conversations
    val shown = source.filter { showDeleted || filter == null || it.category == filter }
    val deletedCount = state.deleted.sumOf { it.messages.size }

    Column(Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { FilterChip(selected = !showDeleted && filter == null, onClick = { vm.setFilter(null) }, label = { Text("All") }) }
            items(Category.entries) { c ->
                FilterChip(selected = !showDeleted && filter == c, onClick = { vm.setFilter(c) }, label = { Text(c.label) })
            }
            if (deletedCount > 0 || showDeleted) {
                item {
                    FilterChip(
                        selected = showDeleted,
                        onClick = { vm.setShowDeleted(!showDeleted) },
                        label = { Text("Deleted ($deletedCount)") },
                    )
                }
            }
        }
        if (state.loading && source.isEmpty()) {
            Text("Loading messages…", Modifier.padding(16.dp))
        } else if (shown.isEmpty()) {
            Text(if (showDeleted) "Nothing deleted." else "No messages here.", Modifier.padding(16.dp))
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(shown, key = { it.address }) { c ->
                    ConversationRow(c, onLongClick = { target = c }) { vm.open(c.address.trim()) }
                }
            }
        }
    }

    target?.let { c ->
        val count = c.messages.size
        AlertDialog(
            onDismissRequest = { target = null },
            title = { Text(if (showDeleted) "Restore this chat?" else "Delete this chat?") },
            text = {
                Text(
                    if (showDeleted) "$count message${if (count == 1) "" else "s"} from ${c.displayName} will come back to your chats."
                    else "$count message${if (count == 1) "" else "s"} from ${c.displayName} will move to Deleted. You can restore them any time."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (showDeleted) DeletedStore.restore(c.messages) else DeletedStore.delete(c.messages)
                    target = null
                }) { Text(if (showDeleted) "Restore" else "Delete") }
            },
            dismissButton = { TextButton(onClick = { target = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ConversationRow(c: Conversation, onLongClick: () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures(onTap = { onClick() }, onLongPress = { onLongClick() }) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(c.displayName, c.category)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    c.displayName, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                if (c.category != Category.PERSONAL) {
                    Text(
                        "  ${c.category.label}", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Text(
                c.last.body.replace('\n', ' '), maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            )
        }
        Text(time(c.last.timestamp), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun Avatar(name: String, category: Category) {
    val bg = when (category) {
        Category.MPESA -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val fg = if (category == Category.MPESA) MaterialTheme.colorScheme.onPrimary
    else MaterialTheme.colorScheme.onPrimaryContainer
    Box(Modifier.size(44.dp).background(bg, CircleShape), contentAlignment = Alignment.Center) {
        Text(name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "#", color = fg, fontWeight = FontWeight.Bold)
    }
}

// ---------------------------------------------------------------- Money tab

@Composable
private fun MoneyTab(state: InboxState) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("This month", style = MaterialTheme.typography.labelLarge)
                    Text("In: ${ksh(state.moneyInThisMonth)}", style = MaterialTheme.typography.titleMedium)
                    Text("Out: ${ksh(state.moneyOutThisMonth)}", style = MaterialTheme.typography.titleMedium)
                    state.transactions.firstOrNull { it.balance != null }?.let {
                        Text("M-Pesa balance: ${ksh(it.balance!!)}", Modifier.padding(top = 6.dp))
                    }
                    Text(
                        "Built from your real M-Pesa messages.",
                        style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
        if (state.transactions.isEmpty()) {
            item { Text("No M-Pesa transactions found yet.", Modifier.padding(top = 16.dp)) }
        }
        items(state.transactions, key = { it.code }) { t -> TransactionRow(t) }
    }
}

@Composable
private fun TransactionRow(t: MpesaTransaction) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${t.type.label} · ${t.counterparty}", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${t.code} · ${time(t.timestamp)}", style = MaterialTheme.typography.labelSmall)
        }
        Text(
            (if (t.type.isMoneyIn) "+ " else "- ") + ksh(t.amount),
            fontWeight = FontWeight.Bold,
            color = if (t.type.isMoneyIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
    }
}

// ---------------------------------------------------------------- Thread

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadScreen(
    c: Conversation,
    deletedView: Boolean,
    onDelete: (List<Sms>) -> Unit,
    onRestore: (List<Sms>) -> Unit,
    onBack: () -> Unit,
) {
    var pressed by remember { mutableStateOf<Sms?>(null) }

    pressed?.let { m ->
        AlertDialog(
            onDismissRequest = { pressed = null },
            title = { Text(if (deletedView) "Restore this message?" else "Delete this message?") },
            text = {
                Text(
                    if (deletedView) "It will come back to your chats."
                    else "It will move to Deleted. You can restore it any time from the Deleted list on the Chats tab."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (deletedView) onRestore(listOf(m)) else onDelete(listOf(m))
                    pressed = null
                }) { Text(if (deletedView) "Restore" else "Delete") }
            },
            dismissButton = { TextButton(onClick = { pressed = null }) { Text("Cancel") } },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(c.displayName, fontWeight = FontWeight.Bold)
                        Text(
                            if (deletedView) "${c.category.label} \u00B7 Deleted" else c.category.label,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
            )
        },
    ) { padding ->
        // Messages are stored newest first, so reverseLayout keeps the newest at the bottom.
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            reverseLayout = true,
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(c.messages, key = { it.id }) { m -> Bubble(m, onLongPress = { pressed = m }) }
        }
    }
}

@Composable
private fun Bubble(m: Sms, onLongPress: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.sent) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .pointerInput(Unit) { detectTapGestures(onLongPress = { onLongPress() }) }
                .background(
                    if (m.sent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                    RoundedCornerShape(14.dp),
                )
                .padding(10.dp),
        ) {
            Text(m.body)
            Text(time(m.timestamp), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
