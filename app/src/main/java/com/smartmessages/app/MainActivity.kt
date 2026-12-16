package com.smartmessages.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/** The conversation a tapped card or notification wants to show. App() opens it once the inbox has loaded. */
object OpenTarget {
    val address = MutableStateFlow<String?>(null)
}

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_ADDRESS = "open_address"

        /** An intent that opens the app straight on the conversation with [address]. */
        fun openIntent(context: Context, address: String): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_ADDRESS, address)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }

    private fun readTarget(i: Intent?) {
        i?.getStringExtra(EXTRA_ADDRESS)?.takeIf { it.isNotBlank() }?.let { OpenTarget.address.value = it.trim() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readTarget(intent)
    }

    override fun onStop() {
        super.onStop()
        PayVisibility.visible.value = false   // hide the Pay tab again when the app is left
    }

    override fun onResume() {
        super.onResume()
        InboxEvents.request()   // reload the inbox every time the app comes to the front
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AccessGate.init(this)
        Updater.init(this)
        Terms.init(this)
        readTarget(intent)
        setContent {
            SmartTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Root() }
            }
        }
    }
}

@Composable
private fun Root() {
    // The SIMULATION splash shows every time the app opens.
    var showSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(900); showSplash = false }

    val accepted by Terms.accepted.collectAsStateWithLifecycle()
    val tourDone by Terms.tourDone.collectAsStateWithLifecycle()

    // The free trial starts only after the person has agreed to the rules of use.
    LaunchedEffect(accepted) { if (accepted) AccessGate.syncTrial() }
    // Re-check the lock every minute, so it appears the moment the trial runs out.
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            AccessGate.recheck()
        }
    }

    // Look for a newer build on GitHub when the app opens and whenever it comes back to the front.
    LaunchedEffect(Unit) {
        Updater.check()
        InboxEvents.refresh.collect { Updater.check() }   // (limited to once every 5 minutes inside check)
    }
    val update by Updater.available.collectAsStateWithLifecycle()

    val gate by AccessGate.state.collectAsStateWithLifecycle()

    Crossfade(targetState = showSplash, label = "splash") { splash ->
        if (splash) {
            SplashScreen()
        } else if (update != null) {
            // A newer version exists: nothing else works until it is installed.
            Box(Modifier.fillMaxSize().safeDrawingPadding()) { update?.let { UpdateRequiredScreen(it) } }
        } else if (!accepted) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) { TermsScreen() }
        } else if (!tourDone) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) { TourScreen() }
        } else {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                if (gate.locked) {
                    Box(Modifier.weight(1f).fillMaxWidth()) { AccessScreen() }
                } else {
                    gate.trialDaysLeft?.let { days ->
                        Text(
                            "Free trial \u00B7 $days day${if (days == 1) "" else "s"} left",
                            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer).padding(vertical = 4.dp),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        App()
                        TopPopupHost(Modifier.align(Alignment.TopCenter))
                        ToolkitInstallPrompt()
                    }
                }
            }
        }
    }
}

private fun canReadSms(c: Context) =
    ContextCompat.checkSelfPermission(c, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

@Composable
private fun App(vm: InboxViewModel = viewModel()) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(canReadSms(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = canReadSms(context)
    }
    LaunchedEffect(granted) { if (granted) vm.refresh() }

    if (!granted) {
        PermissionScreen(onAllow = {
            val perms = buildList {
                add(Manifest.permission.READ_SMS)
                add(Manifest.permission.RECEIVE_SMS)
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            }
            launcher.launch(perms.toTypedArray())
        })
        return
    }

    val selected by vm.selected.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val showDeleted by vm.showDeleted.collectAsStateWithLifecycle()
    val conversation = (if (showDeleted) state.deleted else state.conversations)
        .firstOrNull { it.address.trim() == selected }

    // A card or notification was tapped: jump to that sender's messages.
    val target by OpenTarget.address.collectAsStateWithLifecycle()
    LaunchedEffect(target, state.conversations, state.loading) {
        val t = target ?: return@LaunchedEffect
        if (state.conversations.any { it.address.trim() == t }) {
            vm.open(t)
            OpenTarget.address.value = null
        } else if (state.conversations.isNotEmpty() && !state.loading) {
            OpenTarget.address.value = null   // that sender is not in the inbox; do nothing
        }
    }

    var askOverlay by remember { mutableStateOf(!OverlayCard.canDraw(context)) }
    if (askOverlay) {
        AlertDialog(
            onDismissRequest = { askOverlay = false },
            title = { Text("Show message cards on top of other apps") },
            text = {
                Text(
                    "To show a floating card with the sender and your OTP when a text arrives, " +
                        "allow \"Display over other apps\" for Messages on the next screen."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askOverlay = false
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                    )
                }) { Text("Open settings") }
            },
            dismissButton = { TextButton(onClick = { askOverlay = false }) { Text("Not now") } },
        )
    }

    if (conversation != null) {
        BackHandler { vm.close() }
        ThreadScreen(
            conversation,
            deletedView = showDeleted,
            onDelete = DeletedStore::delete,
            onRestore = DeletedStore::restore,
            onBack = vm::close,
        )
    } else {
        HomeScreen(vm)
    }
}

@Composable
private fun PermissionScreen(onAllow: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Messages", style = MaterialTheme.typography.headlineMedium)
        Text(
            "To identify who is messaging you, sort your messages by sender and alert you when a new one arrives, " +
                "the app needs permission to read your text messages and show notifications.\n\n" +
                "Messages are read and processed only on this phone. Nothing is uploaded.",
            Modifier.padding(vertical = 20.dp),
            textAlign = TextAlign.Center,
        )
        Button(onClick = onAllow) { Text("Allow") }
    }
}
