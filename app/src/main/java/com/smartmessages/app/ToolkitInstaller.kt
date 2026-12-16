package com.smartmessages.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class InstallAction { NONE, INSTALL, UPDATE }

object InstallDecision {
    /** [installed] is null when the Toolkit is not installed; [bundled] is null when this build carries no Toolkit. */
    fun decide(installed: Long?, bundled: Long?): InstallAction = when {
        bundled == null -> InstallAction.NONE
        installed == null -> InstallAction.INSTALL
        installed < bundled -> InstallAction.UPDATE
        else -> InstallAction.NONE
    }
}

/** The Toolkit APK travels inside this app (assets/SmartToolkit.apk). The person installs it with Android's install screen. */
object ToolkitInstaller {
    private const val ASSET = "SmartToolkit.apk"

    private fun cacheFile(c: Context) = File(c.cacheDir, "toolkit/$ASSET")

    @Suppress("DEPRECATION")
    private fun code(i: android.content.pm.PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) i.longVersionCode else i.versionCode.toLong()

    fun installedVersionCode(c: Context): Long? =
        runCatching { code(c.packageManager.getPackageInfo(ToolkitContract.TOOLKIT_PACKAGE, 0)) }.getOrNull()

    fun isInstalled(c: Context) = installedVersionCode(c) != null

    /** Copies the bundled APK to the cache. Returns null if this build has none. */
    fun copyBundled(c: Context): File? = runCatching {
        val f = cacheFile(c)
        f.parentFile?.mkdirs()
        c.assets.open(ASSET).use { input -> f.outputStream().use { input.copyTo(it) } }
        f
    }.getOrNull()

    fun bundledVersionCode(c: Context): Long? {
        val f = copyBundled(c) ?: return null
        return runCatching { c.packageManager.getPackageArchiveInfo(f.path, 0)?.let(::code) }.getOrNull()
    }

    fun cleanup(c: Context) { runCatching { cacheFile(c).delete() } }

    /** Opens Android's install screen for the Toolkit. If installing from this app is not allowed yet, opens that setting instead. */
    suspend fun install(c: Context) {
        if (Build.VERSION.SDK_INT >= 26 && !c.packageManager.canRequestPackageInstalls()) {
            c.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        val file = withContext(Dispatchers.IO) { copyBundled(c) } ?: return
        runCatching {
            val uri = FileProvider.getUriForFile(c, "${c.packageName}.files", file)
            c.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

/** "Later" hides the prompt until the app is opened again (this value only lives as long as the app process). */
private object InstallPromptState { var later = false }

@Composable
fun ToolkitInstallPrompt() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var action by remember { mutableStateOf(InstallAction.NONE) }
    var tick by remember { mutableIntStateOf(0) }
    var hidden by remember { mutableStateOf(InstallPromptState.later) }

    // Check again every time the app comes back to the front (for example after Android's install screen).
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(tick) {
        action = withContext(Dispatchers.IO) {
            InstallDecision.decide(ToolkitInstaller.installedVersionCode(ctx), ToolkitInstaller.bundledVersionCode(ctx))
        }
        if (action == InstallAction.NONE) ToolkitInstaller.cleanup(ctx)
    }

    if (action != InstallAction.NONE && !hidden) {
        val later = { hidden = true; InstallPromptState.later = true }
        AlertDialog(
            onDismissRequest = later,
            text = { Text(if (action == InstallAction.INSTALL) "Install Smart Toolkit to make payments." else "Update Smart Toolkit.") },
            confirmButton = { TextButton(onClick = { scope.launch { ToolkitInstaller.install(ctx) } }) { Text(if (action == InstallAction.INSTALL) "Install" else "Update") } },
            dismissButton = { TextButton(onClick = later) { Text("Later") } },
        )
    }
}
