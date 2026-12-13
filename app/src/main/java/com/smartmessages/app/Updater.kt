package com.smartmessages.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val buildNumber: Int, val name: String, val apkUrl: String)

/**
 * Looks for a newer build on GitHub Releases (every push to main publishes one, see the workflow).
 * When one exists the app shows an "Update available" bar; tapping it downloads the APK, and opening
 * the download installs it over the current app, keeping the data.
 */
object Updater {
    private const val REPO = "gakinyajohn5/smartMessages"

    private val _available = MutableStateFlow<UpdateInfo?>(null)
    val available: StateFlow<UpdateInfo?> = _available.asStateFlow()

    suspend fun check() {
        val info = withContext(Dispatchers.IO) {
            runCatching {
                val conn = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
                try {
                    conn.connectTimeout = 15_000
                    conn.readTimeout = 15_000
                    conn.setRequestProperty("Accept", "application/vnd.github+json")
                    conn.setRequestProperty("User-Agent", "SmartMessages-Updater")
                    if (conn.responseCode != 200) return@runCatching null
                    val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val tag = json.optString("tag_name")                        // e.g. "v12"
                    val number = tag.trimStart('v', 'V').toIntOrNull() ?: return@runCatching null
                    val assets = json.optJSONArray("assets") ?: return@runCatching null
                    var url: String? = null
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        if (a.optString("name").endsWith(".apk")) { url = a.optString("browser_download_url"); break }
                    }
                    if (url.isNullOrBlank()) null else UpdateInfo(number, tag, url)
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }
        _available.value = info?.takeIf { it.buildNumber > BuildConfig.BUILD_NUMBER }
    }

    fun download(context: Context, info: UpdateInfo) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Thin bar at the top of the app, shown only when a newer version is available. */
@Composable
fun UpdateBanner() {
    val info by Updater.available.collectAsStateWithLifecycle()
    val context = LocalContext.current
    info?.let { update ->
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.tertiaryContainer).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Update available (${update.name})", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            TextButton(onClick = { Updater.download(context, update) }) { Text("UPDATE") }
        }
    }
}
