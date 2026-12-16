package com.smartmessages.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val GREEN = Color(0xFF1B9E4B)
private val GREEN_DARK = Color(0xFF0E7A37)
private val fmt = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))
private fun ksh(v: Double) = "Ksh ${fmt.format(v)}"
private fun stamp(ts: Long) = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault()).format(Date(ts))
private fun shown(name: String, number: String) = name.trim().uppercase().ifBlank { number }
/** Same, but a phone number is masked (07******78). Used on the receipt and in the list. */
private fun shownMasked(kind: PayKind, name: String, number: String) =
    name.trim().uppercase().ifBlank { PaymentMessage.displayNumber(kind, number) }

@Composable
fun PayScreen(vm: PayViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()

    var kind by remember { mutableStateOf(PayKind.SEND) }
    var name by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var account by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<PaymentRequest?>(null) }

    LazyColumn(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { BalanceCard(state.balance) }

        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PayKind.entries.forEach { k ->
                    FilterChip(
                        selected = kind == k,
                        onClick = { kind = k; formError = null },
                        label = { Text(k.label, maxLines = 1) },
                    )
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("How much?", style = MaterialTheme.typography.labelLarge)
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { v -> if (Regex("^\\d{0,7}(\\.\\d{0,2})?$").matches(v)) { amount = v; formError = null } },
                        singleLine = true,
                        prefix = { Text("Ksh ", fontWeight = FontWeight.Bold) },
                        textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(100, 500, 1000, 2000).forEach { v ->
                            FilterChip(
                                selected = amount == v.toString(),
                                onClick = { amount = v.toString(); formError = null },
                                label = { Text("%,d".format(v)) },
                            )
                        }
                    }

                    Text(
                        when (kind) {
                            PayKind.SEND -> "Who are you sending to?"
                            PayKind.PAYBILL -> "Which business?"
                            PayKind.TILL -> "Which shop?"
                            PayKind.POCHI -> "Which Pochi la Biashara?"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    OutlinedTextField(
                        value = number,
                        onValueChange = { number = it.filter(Char::isDigit).take(10); formError = null },
                        singleLine = true,
                        label = {
                            Text(
                                when (kind) {
                                    PayKind.SEND, PayKind.POCHI -> "Phone number"
                                    PayKind.PAYBILL -> "Paybill number"
                                    PayKind.TILL -> "Till number"
                                }
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (kind == PayKind.PAYBILL) {
                        OutlinedTextField(
                            value = account, onValueChange = { account = it; formError = null }, singleLine = true,
                            label = { Text("Account number") },
                            shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    OutlinedTextField(
                        value = name, onValueChange = { name = it }, singleLine = true,
                        label = { Text(if (kind == PayKind.SEND) "Name (optional)" else "Business name (optional)") },
                        shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item {
            val error = formError ?: state.error
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                Button(
                    enabled = !state.busy,
                    onClick = {
                        vm.clearError()
                        val req = PaymentRequest(kind, name, number, account, amount.toDoubleOrNull() ?: 0.0)
                        val problem = validatePayment(req)
                            ?: if (req.amount + feeFor(req.kind, req.amount) > state.balance) "Not enough balance" else null
                        if (problem != null) formError = problem else { formError = null; confirm = req }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GREEN),
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                ) { Text(if (state.busy) "Processing\u2026" else "Review payment", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            }
        }

        item {
            Text(
                "Recent payments",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (state.payments.isEmpty()) {
            item { Text("No payments yet.", style = MaterialTheme.typography.bodyMedium) }
        }
        items(state.payments, key = { it.ref }) { p -> PaymentRow(p) }

        // With access codes on, the balance can only be topped up by a code from the admin.
        if (!AccessGate.enabled) item { TextButton(onClick = vm::resetDemo) { Text("Reset balance") } }
    }

    confirm?.let { req ->
        ConfirmDialog(
            req = req,
            balance = state.balance,
            onConfirm = { vm.pay(req); confirm = null },
            onCancel = { confirm = null },
        )
    }

    state.receipt?.let { p -> ReceiptDialog(p, onDone = vm::dismissReceipt) }
}

@Composable
private fun BalanceCard(balance: Double) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(GREEN_DARK, GREEN)))
            .padding(22.dp)
    ) {
        Column {
            Text("TEST BALANCE", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
            Text(
                ksh(balance), color = Color.White, fontWeight = FontWeight.Bold,
                fontSize = 30.sp, modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                "Available to send, pay bills and buy goods",
                color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun PaymentRow(p: DemoPayment) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(GREEN.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(shownMasked(p.kind, p.recipient, p.number).take(1), color = GREEN, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(shownMasked(p.kind, p.recipient, p.number), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${p.kind.label} \u00B7 ${stamp(p.timestamp)}", style = MaterialTheme.typography.labelSmall)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(ksh(p.amount), fontWeight = FontWeight.Bold)
            Text(p.ref, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value, style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.End, modifier = Modifier.padding(start = 16.dp),
        )
    }
}

@Composable
private fun ConfirmDialog(req: PaymentRequest, balance: Double, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val fee = feeFor(req.kind, req.amount)
    Dialog(onDismissRequest = onCancel) {
        Surface(shape = RoundedCornerShape(26.dp), tonalElevation = 6.dp) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Confirm payment", style = MaterialTheme.typography.labelLarge)
                Text(
                    ksh(req.amount), fontWeight = FontWeight.Bold, fontSize = 34.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Text(
                    "to ${shown(req.recipient, req.number)}",
                    style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 2.dp, bottom = 14.dp),
                )
                HorizontalDivider()
                Column(Modifier.padding(vertical = 8.dp)) {
                    DetailRow("Type", req.kind.label)
                    DetailRow(
                        when (req.kind) {
                            PayKind.SEND, PayKind.POCHI -> "Phone number"
                            PayKind.PAYBILL -> "Paybill number"
                            PayKind.TILL -> "Till number"
                        },
                        req.number,
                    )
                    if (req.account.isNotBlank()) DetailRow("Account", req.account.trim().uppercase())
                    DetailRow("Transaction cost", ksh(fee))
                    DetailRow("Total", ksh(req.amount + fee), bold = true)
                    DetailRow("Balance after", ksh(balance - req.amount - fee))
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onCancel, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f)) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = onConfirm, shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GREEN),
                        modifier = Modifier.weight(1f),
                    ) { Text("Pay", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun ReceiptDialog(p: DemoPayment, onDone: () -> Unit) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDone) {
        Surface(shape = RoundedCornerShape(26.dp), tonalElevation = 6.dp) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(GREEN), contentAlignment = Alignment.Center) {
                    Text("\u2713", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Payment successful", style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 14.dp),
                )
                Text(
                    ksh(p.amount), fontWeight = FontWeight.Bold, fontSize = 34.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(
                    "to ${shownMasked(p.kind, p.recipient, p.number)}",
                    style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                )
                Text(
                    "Simulation only. See the SMART TOOLKIT (test) messages.",
                    style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
                )
                HorizontalDivider()
                Column(Modifier.padding(vertical = 8.dp)) {
                    DetailRow("Reference", p.ref, bold = true)
                    DetailRow("Date & time", stamp(p.timestamp))
                    DetailRow("Transaction cost", ksh(p.fee))
                    DetailRow("New balance", ksh(p.balanceAfter), bold = true)
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Reference", p.ref))
                        },
                        shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f),
                    ) { Text("Copy ref") }
                    Button(
                        onClick = onDone, shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GREEN),
                        modifier = Modifier.weight(1f),
                    ) { Text("Done", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
