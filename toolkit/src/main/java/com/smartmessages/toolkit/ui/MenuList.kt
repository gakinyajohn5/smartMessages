package com.smartmessages.toolkit.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class MenuRow(
    val title: String,
    val subtitle: String? = null,
    val enabled: Boolean = true,
    val dim: Boolean = false,
    val onClick: () -> Unit = {},
)

/**
 * A SIM Toolkit style screen: a bar with no title and a three-dot menu, a small teal subheader, then plain rows.
 * Touch only. [onTripleTap] is the hidden gesture on the subheader: it uses a plain pointer listener (not a button),
 * so there is no ripple, no click sound and no accessibility "button" announcement.
 */
@Composable
fun MenuScreen(
    subheader: String,
    rows: List<MenuRow>,
    onReset: (() -> Unit)?,
    onTripleTap: (() -> Unit)? = null,
) {
    Column(Modifier.fillMaxSize().background(Sim.bg)) {
        // top bar: no title, only the three dots
        Row(
            Modifier.fillMaxWidth().background(Sim.bar).statusBarsPadding().height(56.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onReset != null) {
                var open by remember { mutableStateOf(false) }
                Box {
                    Box(
                        Modifier.size(48.dp).semantics { contentDescription = "More options" }.clickable { open = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.size(24.dp)) {
                            val r = 2.2.dp.toPx()
                            listOf(0.2f, 0.5f, 0.8f).forEach { drawCircle(Sim.icon, r, Offset(size.width / 2, size.height * it)) }
                        }
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(Sim.dialog)) {
                        DropdownMenuItem(text = { Text("Reset", color = Sim.text, fontSize = 15.sp) }, onClick = { open = false; onReset() })
                    }
                }
            }
        }

        // teal subheader (plain text; hidden triple tap only on the main list)
        var count by remember { mutableIntStateOf(0) }
        var last by remember { mutableLongStateOf(0L) }
        val tripled by rememberUpdatedState(onTripleTap)
        val tapModifier = if (onTripleTap == null) Modifier else Modifier.pointerInput(Unit) {
            detectTapGestures {
                val now = System.currentTimeMillis()
                count = if (now - last <= 600) count + 1 else 1
                last = now
                if (count >= 3) { count = 0; tripled?.invoke() }
            }
        }
        Text(
            subheader, color = Sim.teal, fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth().then(tapModifier).padding(start = 16.dp, top = 10.dp, bottom = 6.dp),
        )

        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding()) {
            items(rows) { r ->
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .then(if (r.enabled) Modifier.clickable(onClick = r.onClick) else Modifier)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(r.title, color = if (r.dim) Sim.gray else Sim.text, fontSize = 18.sp)
                    r.subtitle?.let { Text(it, color = Sim.gray, fontSize = 13.sp) }
                }
            }
        }
    }
}
