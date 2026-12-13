package com.smartmessages.app

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Messages the person has deleted inside the app.
 *
 * Android only lets the phone's default SMS app erase texts from the phone itself, so "delete" here hides
 * the message in this app and keeps it in a Deleted list, from where it can be restored.
 */
object DeletedStore {
    private lateinit var prefs: SharedPreferences

    private val _keys = MutableStateFlow<Set<String>>(emptySet())
    val keys: StateFlow<Set<String>> = _keys.asStateFlow()

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("deleted_messages", Context.MODE_PRIVATE)
        _keys.value = HashSet(prefs.getStringSet("keys", emptySet()) ?: emptySet())
    }

    fun keyOf(m: Sms) = "${m.id}|${m.timestamp}"

    fun delete(messages: List<Sms>) = save(_keys.value + messages.map(::keyOf))

    fun restore(messages: List<Sms>) = save(_keys.value - messages.map(::keyOf).toSet())

    private fun save(set: Set<String>) {
        if (!::prefs.isInitialized) return
        val copy = HashSet(set)
        prefs.edit().putStringSet("keys", copy).apply()
        _keys.value = copy
        InboxEvents.request()   // reload the lists
    }
}
