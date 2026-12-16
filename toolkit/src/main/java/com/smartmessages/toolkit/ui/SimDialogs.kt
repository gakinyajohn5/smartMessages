package com.smartmessages.toolkit.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.smartmessages.toolkit.flow.InputKind

/** Small, compact, rounded, dark: like the dialogs of the phone's SIM Toolkit. */
@Composable
private fun Frame(dismissible: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = dismissible, dismissOnClickOutside = dismissible, usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 360.dp).fillMaxWidth(0.85f)
                    .clip(RoundedCornerShape(12.dp)).background(Sim.dialog)
            ) { content() }
        }
    }
}

@Composable
private fun Message(text: String) {
    if (text.isNotEmpty()) Text(text, color = Sim.text, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 14.dp))
}

@Composable
private fun Buttons(labels: List<String>, actions: List<() -> Unit>) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Sim.line))
    Row(Modifier.fillMaxWidth().height(48.dp)) {
        labels.forEachIndexed { i, label ->
            if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(Sim.line))
            Box(Modifier.weight(1f).fillMaxHeight().clickable(onClick = actions[i]), contentAlignment = Alignment.Center) {
                Text(label, color = Sim.text, fontSize = 14.sp)
            }
        }
    }
}

/** A message with one OK button (notices, errors, the final confirmation). */
@Composable
fun SimInfoDialog(message: String, onOk: () -> Unit) = Frame(true, onOk) {
    Message(message)
    Buttons(listOf("OK"), listOf(onOk))
}

/** A question with Cancel and OK. */
@Composable
fun SimAskDialog(message: String, onOk: () -> Unit, onCancel: () -> Unit) = Frame(true, onCancel) {
    Message(message)
    Buttons(listOf("Cancel", "OK"), listOf(onCancel, onOk))
}

/** A list of choices (no title). */
@Composable
fun SimPickDialog(items: List<String>, onPick: (Int) -> Unit, onCancel: () -> Unit) = Frame(true, onCancel) {
    Box(Modifier.height(6.dp))
    items.forEachIndexed { i, t ->
        Box(Modifier.fillMaxWidth().clickable { onPick(i) }.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(t, color = Sim.text, fontSize = 15.sp)
        }
    }
    Box(Modifier.height(6.dp))
}

/** "Processing…" with no buttons; cannot be dismissed. */
@Composable
fun SimBusyDialog(message: String = "Processing\u2026") = Frame(false, {}) { Message(message) }

private fun filter(kind: InputKind, s: String): String = when (kind) {
    InputKind.PHONE -> s.filter { it.isDigit() || it in "+ -()" }
    InputKind.BUSINESS, InputKind.TILL -> s.filter { it.isDigit() }.take(7)
    InputKind.AMOUNT -> s.filter { it.isDigit() || it == '.' }
    InputKind.PIN -> s.filter { it.isDigit() }.take(4)
    else -> s
}

/** One typed value: just an underline, a visible cursor, and Cancel / Send. Back and tapping outside act like Cancel. */
@Composable
fun SimInputDialog(prompt: String, kind: InputKind, initial: String, onSubmit: (String) -> Unit, onCancel: () -> Unit) = Frame(true, onCancel) {
    var field by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focus.requestFocus(); keyboard?.show() }

    Message(prompt)
    BasicTextField(
        value = field,
        onValueChange = { v -> val f = filter(kind, v.text); field = if (f == v.text) v else TextFieldValue(f, TextRange(f.length)) },
        singleLine = true,
        textStyle = TextStyle(color = Sim.text, fontSize = 16.sp),
        cursorBrush = SolidColor(Sim.text),
        visualTransformation = if (kind == InputKind.PIN) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = when (kind) {
                InputKind.PHONE -> KeyboardType.Phone
                InputKind.BUSINESS, InputKind.TILL, InputKind.PIN -> KeyboardType.NumberPassword.takeIf { kind == InputKind.PIN } ?: KeyboardType.Number
                InputKind.AMOUNT -> KeyboardType.Decimal
                else -> KeyboardType.Text
            },
            capitalization = if (kind == InputKind.NAME) KeyboardCapitalization.Words else KeyboardCapitalization.None,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onSubmit(field.text) }),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).focusRequester(focus),
    )
    Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp).fillMaxWidth().height(2.dp).background(Sim.teal))
    Buttons(listOf("Cancel", "Send"), listOf(onCancel, { onSubmit(field.text) }))
}
