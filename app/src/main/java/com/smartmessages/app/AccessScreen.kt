package com.smartmessages.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

/** Shown instead of the app while it is locked (first install, or balance finished). */
@Composable
fun AccessScreen() {
    val state by AccessGate.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }

    // Trial not started yet: start it. Trial over / balance finished: ask the server to prepare a code.
    LaunchedEffect(state.locked, state.reason) {
        if (!state.locked) return@LaunchedEffect
        if (state.reason == LockReason.TRIAL_PENDING) AccessGate.syncTrial() else AccessGate.requestCode()
    }

    val starting = state.reason == LockReason.TRIAL_PENDING
    val depleted = state.reason == LockReason.DEPLETED
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            when {
                starting -> "Starting your free trial"
                depleted -> "Balance finished"
                else -> "Your free trial has ended"
            },
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            when {
                starting -> "Connect to the internet to start your 3-day free trial."
                depleted -> "Your balance has run out. Enter a new access code from the admin to top up and continue."
                else -> "Enter the access code from the admin to keep using Smart Messages."
            },
            Modifier.padding(vertical = 16.dp),
            textAlign = TextAlign.Center,
        )
        if (starting) {
            state.message?.let {
                Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }
            Button(
                onClick = { scope.launch { AccessGate.syncTrial() } },
                enabled = !state.busy,
                modifier = Modifier.padding(top = 16.dp).fillMaxWidth(),
            ) { Text(if (state.busy) "Starting…" else "Try again") }
            return@Column
        }
        OutlinedTextField(
            value = code,
            onValueChange = { v -> code = v.uppercase().filter { it.isLetterOrDigit() || it == '-' }.take(9) },
            label = { Text("Access code") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier.fillMaxWidth(),
        )
        state.message?.let {
            Text(it, Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        Button(
            onClick = { scope.launch { AccessGate.redeem(code) } },
            enabled = code.isNotBlank() && !state.busy,
            modifier = Modifier.padding(top = 16.dp).fillMaxWidth(),
        ) { Text(if (state.busy) "Checking…" else "Unlock") }
        TextButton(onClick = { scope.launch { AccessGate.requestCode() } }, enabled = !state.busy) {
            Text("Request a code again")
        }
        Text("Device ${state.deviceTag}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
    }
}
