package com.smartmessages.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val fmt = DecimalFormat("#,##0.00")
private fun ksh(v: Double) = "Ksh ${fmt.format(v)}"
private fun stamp(ts: Long) = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault()).format(Date(ts))

@Composable
fun PayScreen(vm: PayViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()

    var kind by remember { mutableStateOf(PayKind.SEND) }
    var name by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var account by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<PaymentRequest?>(null) }

    LazyColumn(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Demo balance", style = MaterialTheme.typography.labelLarge)
                    Text(ksh(state.balance), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Simulation only. No real money moves.", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PayKind.entries.forEach { k ->
                    FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label) })
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    label = { Text(if (kind == PayKind.SEND) "Recipient name (optional)" else "Business name (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = number, onValueChange = { number = it.filter(Char::isDigit).take(10) }, singleLine = true,
                    label = { Text(when (kind) {
                        PayKind.SEND -> "Phone number"
                        PayKind.PAYBILL -> "Paybill number"
                        PayKind.TILL -> "Till number"
                    }) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (kind == PayKind.PAYBILL) {
                    OutlinedTextField(
                        value = account, onValueChange = { account = it }, singleLine = true,
                        label = { Text("Account number") }, modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = amount, onValueChange = { v -> if (Regex("^\\d{0,7}(\\.\\d{0,2})?$").matches(v)) amount = v },
                    singleLine = true, label = { Text("Amount (Ksh)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        vm.clearError()
                        confirm = PaymentRequest(kind, name, number, account, amount.toDoubleOrNull() ?: 0.0)
                    },
                ) { Text(if (state.busy) "Processing…" else "Review payment") }
            }
        }
        item { Text("Recent demo payments", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp)) }
        if (state.payments.isEmpty()) item { Text("None yet.") }
        items(state.payments, key = { it.ref }) { p ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${p.kind.label} · ${p.recipient.ifBlank { p.number }}",
                        fontWeight = FontWeight.SemiBold, maxLines = 1,
                    )
                    Text("${p.ref} · ${stamp(p.timestamp)} · SIMULATION", style = MaterialTheme.typography.labelSmall)
                }
                Text("- ${ksh(p.amount)}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
            }
        }
        item { TextButton(onClick = vm::resetDemo) { Text("Reset demo data") } }
    }

    confirm?.let { req ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Confirm demo payment") },
            text = {
                Text(
                    "${req.kind.label}\nTo: ${req.recipient.ifBlank { req.number }} (${req.number})" +
                        (if (req.account.isNotBlank()) "\nAccount: ${req.account}" else "") +
                        "\nAmount: ${ksh(req.amount)}\n\nThis is a simulation. No real money will move."
                )
            },
            confirmButton = { TextButton(onClick = { vm.pay(req); confirm = null }) { Text("Confirm") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }

    state.receipt?.let { p ->
        AlertDialog(
            onDismissRequest = vm::dismissReceipt,
            title = { Text("SIMULATED PAYMENT SUCCESSFUL") },
            text = {
                Text(
                    "Reference: ${p.ref}\n${p.kind.label} to ${p.recipient.ifBlank { p.number }}\n" +
                        "Amount: ${ksh(p.amount)}\nFee: ${ksh(p.fee)}\nDemo balance: ${ksh(p.balanceAfter)}\n" +
                        "${stamp(p.timestamp)}\n\nDEMO ONLY. Not a real transaction."
                )
            },
            confirmButton = { TextButton(onClick = vm::dismissReceipt) { Text("Done") } },
        )
    }
}
