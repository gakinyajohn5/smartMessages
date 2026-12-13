package com.smartmessages.app

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The agreement shown before anything else (and the short tour after it).
 * Raise [VERSION] when the rules change, so everyone has to agree again.
 */
object Terms {
    private const val VERSION = 1
    private lateinit var prefs: SharedPreferences

    private val _accepted = MutableStateFlow(false)
    val accepted: StateFlow<Boolean> = _accepted.asStateFlow()

    private val _tourDone = MutableStateFlow(false)
    val tourDone: StateFlow<Boolean> = _tourDone.asStateFlow()

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("terms", Context.MODE_PRIVATE)
        _accepted.value = prefs.getInt("accepted_version", 0) >= VERSION
        _tourDone.value = prefs.getBoolean("tour_done", false)
    }

    fun accept() {
        prefs.edit().putInt("accepted_version", VERSION).apply()
        _accepted.value = true
    }

    fun finishTour() {
        prefs.edit().putBoolean("tour_done", true).apply()
        _tourDone.value = true
    }
}

@Composable
private fun Block(title: String, body: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
    Text(body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
}

/** Shows the trial, the permissions and the short rules of use. The person must agree to continue. */
@Composable
fun TermsScreen() {
    var agreed by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text("Welcome to Messages", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

            Block(
                "Your free trial",
                "You get 3 days free. The trial starts when you tap the button below and needs internet. " +
                    "After 3 days the app locks until you enter an access code from the person who gave you the app.",
            )
            Block(
                "Why the app asks for permissions",
                "\u2022 Read and receive SMS: to show and sort your messages.\n" +
                    "\u2022 Notifications: to tell you when a message arrives.\n" +
                    "\u2022 Display over other apps: to show message cards.\n" +
                    "\u2022 Internet: to check your trial and code, and to look for updates.\n\n" +
                    "Your texts stay on your phone. Only your phone's ID and the code you enter are sent to the server.",
            )
            Block(
                "Rules of use",
                "\u2022 You use Messages at your own risk and you are responsible for what you do with it.\n" +
                    "\u2022 Messages is not made by, or connected to, Safaricom or M-Pesa.\n" +
                    "\u2022 Practice or simulated payments are not real. Never show them to anyone as proof of payment.\n" +
                    "\u2022 Do not use the app to deceive, defraud or harass anyone, or to break the law.\n" +
                    "\u2022 Do not share, resell or change access codes.\n" +
                    "\u2022 Access can be stopped if these rules are broken.\n" +
                    "\u2022 The app is provided as is, with no guarantees, and we are not liable for losses from using it.",
            )
            Text(
                "The full Terms of Use are available from the person who gave you the app.",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = agreed, onCheckedChange = { agreed = it })
            Text("I have read and agree to these rules of use.", Modifier.weight(1f))
        }
        Button(onClick = { Terms.accept() }, enabled = agreed, modifier = Modifier.fillMaxWidth()) {
            Text("I agree, start my free trial")
        }
    }
}

private data class TourStep(val title: String, val body: String)

private val tourSteps = listOf(
    TourStep(
        "Chats",
        "Your messages are sorted by who sent them. Use the buttons at the top (All, M-Pesa, Banks, Telco, Business, Personal) to show one kind. Tap a chat to read it.",
    ),
    TourStep(
        "Money",
        "Open the Money tab at the top to see this month's M-Pesa money in and out, and your latest balance.",
    ),
    TourStep(
        "Message cards",
        "When a new text arrives, a card appears over whatever you are doing. Tap the card to open the message, tap COPY OTP to copy a code, or tap the X to close it.",
    ),
    TourStep(
        "Free trial",
        "A bar at the top shows how many trial days are left. When the trial ends, enter the access code from the person who gave you the app.",
    ),
    TourStep(
        "Updates and dark mode",
        "If you see Update required, tap Update now, open the downloaded file and tap Install. The app follows your phone's light or dark mode.",
    ),
)

/** A short tour shown once after the agreement. */
@Composable
fun TourScreen() {
    var i by remember { mutableIntStateOf(0) }
    val step = tourSteps[i]
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("${i + 1} of ${tourSteps.size}", style = MaterialTheme.typography.labelMedium)
        Text(
            step.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
        )
        Text(step.body, Modifier.padding(vertical = 16.dp), textAlign = TextAlign.Center)
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { Terms.finishTour() }) { Text("Skip") }
            Button(onClick = { if (i == tourSteps.lastIndex) Terms.finishTour() else i++ }) {
                Text(if (i == tourSteps.lastIndex) "Get started" else "Next")
            }
        }
    }
}
