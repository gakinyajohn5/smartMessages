package com.smartmessages.app

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

enum class LockReason { TRIAL_PENDING, TRIAL_ENDED, DEPLETED }

data class GateState(
    val locked: Boolean = false,
    val reason: LockReason = LockReason.TRIAL_PENDING,
    val busy: Boolean = false,
    val message: String? = null,
    val deviceTag: String = "",
    val trialDaysLeft: Int? = null,   // set while the free trial is running
)

/**
 * Locks the app until the person enters an access code that the admin gives them.
 *
 *  - First open: a 3-day free trial starts (tracked on the server, so reinstalling does not restart it).
 *  - Trial over: locked until a code is entered.
 *  - Balance finished: locked again until a new code is entered (and the balance is topped up).
 *
 * Codes live in Supabase (see supabase/schema.sql). The app can only ask for a code to be created and
 * try to redeem one; it can never read a code. If SUPABASE_URL / SUPABASE_ANON_KEY were not set at
 * build time, the gate is switched off and the app opens normally.
 */
object AccessGate {
    val enabled: Boolean
        get() = BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_ANON_KEY.isNotBlank()

    private const val PREFS = "access_gate"
    private lateinit var prefs: SharedPreferences
    private lateinit var deviceId: String
    private var ready = false

    private val _state = MutableStateFlow(GateState())
    val state: StateFlow<GateState> = _state.asStateFlow()

    /** Fires after a code with a top-up has been redeemed. */
    private val _credits = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val credits: SharedFlow<Unit> = _credits.asSharedFlow()

    @Synchronized
    fun init(context: Context) {
        if (ready) return
        val app = context.applicationContext
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        deviceId = Settings.Secure.getString(app.contentResolver, Settings.Secure.ANDROID_ID)
            ?.takeIf { it.length >= 8 }
            ?: prefs.getString("device_id", null)
            ?: UUID.randomUUID().toString().also { prefs.edit().putString("device_id", it).apply() }
        ready = true
        _state.value = compute()
    }

    private const val DAY_MS = 86_400_000L

    /** Current time, but never earlier than the latest time seen, so setting the clock back does not help. */
    private fun now(): Long {
        val t = maxOf(System.currentTimeMillis(), prefs.getLong("last_seen", 0L))
        prefs.edit().putLong("last_seen", t).apply()
        return t
    }

    /** Works out whether the app should be open or locked, from what is stored on the phone. */
    private fun compute(): GateState {
        val tag = deviceId.takeLast(6).uppercase()
        if (!enabled) return GateState(deviceTag = tag)
        if (prefs.getString("locked_reason", null) == LockReason.DEPLETED.name) {
            return GateState(locked = true, reason = LockReason.DEPLETED, deviceTag = tag)
        }
        if (prefs.getBoolean("activated", false)) return GateState(deviceTag = tag)

        val end = prefs.getLong("trial_end", 0L)
        if (end == 0L) return GateState(locked = true, reason = LockReason.TRIAL_PENDING, deviceTag = tag)
        val left = end - now()
        return if (left <= 0) GateState(locked = true, reason = LockReason.TRIAL_ENDED, deviceTag = tag)
        else GateState(deviceTag = tag, trialDaysLeft = ((left + DAY_MS - 1) / DAY_MS).toInt())
    }

    /** Re-checks the lock. Keeps the on-screen message only while the same lock is showing. */
    private fun refresh() {
        val n = compute()
        _state.update { old ->
            n.copy(busy = old.busy, message = if (n.locked && old.locked && n.reason == old.reason) old.message else null)
        }
    }

    /** Called every minute so the lock appears the moment the trial runs out. */
    fun recheck() {
        if (ready && enabled) refresh()
    }

    /** Starts (or re-checks) the free trial on the server. Needs internet the first time. */
    suspend fun syncTrial() {
        if (!ready || !enabled || prefs.getBoolean("activated", false)) return
        val firstTime = _state.value.locked && _state.value.reason == LockReason.TRIAL_PENDING
        if (firstTime) _state.update { it.copy(busy = true, message = null) }
        val r = rpc("start_trial", JSONObject().put("p_device", deviceId))
        if (r?.optBoolean("ok") == true) {
            val secondsLeft = r.optLong("seconds_left", 0L)
            prefs.edit().putLong("trial_end", now() + secondsLeft * 1000L).apply()
            _state.update { it.copy(busy = false) }
            refresh()
        } else {
            _state.update {
                it.copy(busy = false, message = if (firstTime) "Connect to the internet to start your 3-day free trial." else it.message)
            }
        }
    }

    /** Called when the balance has run out. */
    fun lockDepleted(context: Context) {
        init(context)
        if (!enabled) return
        prefs.edit().putString("locked_reason", LockReason.DEPLETED.name).apply()
        refresh()
    }

    /** Money added by a redeemed code that the wallet has not picked up yet. Reading it clears it. */
    @Synchronized
    fun takePendingCredit(): Double {
        if (!ready) return 0.0
        val v = prefs.getString("pending_credit", null)?.toDoubleOrNull() ?: 0.0
        if (v != 0.0) prefs.edit().remove("pending_credit").apply()
        return v
    }

    /** Asks the server to create a code for this phone. The admin then reads it in Supabase. */
    suspend fun requestCode() {
        val s = _state.value
        if (!s.locked) return
        val reason = when (s.reason) {
            LockReason.TRIAL_ENDED -> "trial_ended"
            LockReason.DEPLETED -> "depleted"
            LockReason.TRIAL_PENDING -> return   // trial has not started yet, nothing to request
        }
        _state.update { it.copy(busy = true, message = null) }
        val r = rpc("request_code", JSONObject().put("p_device", deviceId).put("p_reason", reason))
        _state.update {
            it.copy(
                busy = false,
                message = if (r?.optBoolean("ok") == true) "Ask the admin for your access code."
                else "Could not reach the server. Check your internet and try again.",
            )
        }
    }

    suspend fun redeem(code: String) {
        if (!_state.value.locked) return
        _state.update { it.copy(busy = true, message = null) }
        val r = rpc("redeem_code", JSONObject().put("p_device", deviceId).put("p_code", code.trim()))
        when {
            r == null -> _state.update {
                it.copy(busy = false, message = "Could not reach the server. Check your internet and try again.")
            }
            r.optBoolean("ok") -> {
                val credit = r.optDouble("credit", 0.0).takeIf { !it.isNaN() } ?: 0.0
                val edit = prefs.edit().putBoolean("activated", true).remove("locked_reason")
                if (credit > 0) {
                    val old = prefs.getString("pending_credit", null)?.toDoubleOrNull() ?: 0.0
                    edit.putString("pending_credit", (old + credit).toString())
                }
                edit.apply()
                _state.update { it.copy(busy = false, message = null) }
                refresh()
                if (credit > 0) _credits.tryEmit(Unit)
            }
            r.optString("error") == "too_many_attempts" -> _state.update {
                it.copy(busy = false, message = "Too many wrong codes. Try again in 15 minutes.")
            }
            else -> _state.update {
                it.copy(busy = false, message = "That code is not valid for this phone.")
            }
        }
    }

    /** Calls a Supabase database function. Returns null if the request failed. */
    private suspend fun rpc(fn: String, body: JSONObject): JSONObject? = withContext(Dispatchers.IO) {
        runCatching {
            val key = BuildConfig.SUPABASE_ANON_KEY
            val conn = (URL("${BuildConfig.SUPABASE_URL.trimEnd('/')}/rest/v1/rpc/$fn").openConnection() as HttpURLConnection)
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 15_000
                conn.readTimeout = 15_000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("apikey", key)
                if (key.startsWith("eyJ")) conn.setRequestProperty("Authorization", "Bearer $key") // legacy JWT keys
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = conn.responseCode
                val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code in 200..299) JSONObject(text) else null
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}
