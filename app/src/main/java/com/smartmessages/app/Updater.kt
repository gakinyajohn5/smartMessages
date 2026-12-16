package com.smartmessages.app

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val buildNumber: Int, val name: String, val apkUrl: String)

/**
 * Looks for a newer build on GitHub Releases (every successful build publishes one, see the workflow).
 * When a newer build exists the app is blocked by [UpdateRequiredScreen] until it is installed.
 * The newest build seen is remembered, so going offline does not unblock the app.
 */
object Updater {
    private const val REPO = "gakinyajohn5/smartMessages"
    private const val MIN_GAP_MS = 5 * 60 * 1000L   // do not ask GitHub more than once every 5 minutes

    private lateinit var prefs: SharedPreferences
    private var lastCheck = 0L

    private val _available = MutableStateFlow<UpdateInfo?>(null)
    /** Not null = a newer version must be installed before the app can be used. */
    val available: StateFlow<UpdateInfo?> = _available.asStateFlow()

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("updater", Context.MODE_PRIVATE)
        publish()
    }

    private fun saved() = UpdateInfo(
        prefs.getInt("build", 0), prefs.getString("name", "") ?: "", prefs.getString("url", "") ?: "",
    )

    /** Blocks only while the newest known build is higher than the installed one. */
    private fun publish() {
        val s = saved()
        _available.value = s.takeIf { it.buildNumber > BuildConfig.BUILD_NUMBER && it.apkUrl.isNotBlank() }
    }

    suspend fun check(force: Boolean = false) {
        if (!::prefs.isInitialized) return
        val now = System.currentTimeMillis()
        if (!force && now - lastCheck < MIN_GAP_MS) return
        lastCheck = now

        val info = withContext(Dispatchers.IO) {
            runCatching {
                val conn = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
                try {
                    conn.connectTimeout = 15_000
                    conn.readTimeout = 15_000
                    conn.setRequestProperty("Accept", "application/vnd.github+json")
                    conn.setRequestProperty("User-Agent", "Messages-Updater")
                    if (conn.responseCode != 200) return@runCatching null
                    val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val tag = json.optString("tag_name")                        // e.g. "v12"
                    val number = tag.trimStart('v', 'V').toIntOrNull() ?: return@runCatching null
                    val assets = json.optJSONArray("assets") ?: return@runCatching null
                    val list = (0 until assets.length()).map {
                        val a = assets.getJSONObject(it)
                        a.optString("name") to a.optString("browser_download_url")
                    }
                    val url = chooseApk(list)
                    if (url.isNullOrBlank()) null else UpdateInfo(number, tag, url)
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }
        // A failed check changes nothing, so being offline never unblocks (or blocks) the app.
        if (info != null && info.buildNumber > prefs.getInt("build", 0)) {
            prefs.edit().putInt("build", info.buildNumber).putString("name", info.name).putString("url", info.apkUrl).apply()
        }
        publish()
    }

    /** The Messages app only ever installs the asset named exactly SmartMessages.apk (never the Toolkit's). */
    const val APK_NAME = "SmartMessages.apk"

    fun chooseApk(assets: List<Pair<String, String>>): String? = assets.firstOrNull { it.first == APK_NAME }?.second

    fun download(context: Context, info: UpdateInfo) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Full-screen block shown while a newer version is waiting to be installed. */
@Composable
fun UpdateRequiredScreen(update: UpdateInfo) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Update required", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(
            "A new version of Messages (${update.name}) is available. Tap Update now, then open the downloaded file and tap Install. The app opens again once it is updated.",
            Modifier.padding(vertical = 16.dp),
            textAlign = TextAlign.Center,
        )
        Button(onClick = { Updater.download(context, update) }, modifier = Modifier.fillMaxWidth()) {
            Text("Update now")
        }
        TextButton(onClick = { scope.launch { Updater.check(force = true) } }) { Text("Check again") }
    }
}
