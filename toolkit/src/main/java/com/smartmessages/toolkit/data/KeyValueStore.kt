package com.smartmessages.toolkit.data

import android.content.SharedPreferences

/** Tiny string store. The app uses SharedPreferences; unit tests use an in-memory map. */
interface KeyValueStore {
    fun get(key: String): String?
    fun put(key: String, value: String)
    fun remove(key: String)
}

class MemoryStore : KeyValueStore {
    private val map = HashMap<String, String>()
    override fun get(key: String) = map[key]
    override fun put(key: String, value: String) { map[key] = value }
    override fun remove(key: String) { map.remove(key) }
}

/** Writes are committed straight away, so a finished payment or a PIN change cannot be lost in a crash. */
class PrefsStore(private val prefs: SharedPreferences) : KeyValueStore {
    override fun get(key: String) = prefs.getString(key, null)
    override fun put(key: String, value: String) { prefs.edit().putString(key, value).commit() }
    override fun remove(key: String) { prefs.edit().remove(key).commit() }
}
