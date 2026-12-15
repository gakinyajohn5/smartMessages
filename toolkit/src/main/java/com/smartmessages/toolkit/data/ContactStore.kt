package com.smartmessages.toolkit.data

import org.json.JSONObject

enum class ContactKind { PHONE, PAYBILL, TILL }

data class Contact(val key: String, val kind: ContactKind, val name: String, val number: String, val account: String)

/**
 * Saved names. Phone numbers (Send Money and Pochi la Biashara share these), paybill numbers (with the
 * last account used) and till numbers. Stored as one JSON object: key -> {name, account}.
 * Keys: "0712345678", "P:123456", "T:123456".
 */
class ContactStore(private val kv: KeyValueStore) {
    private val slot = "contacts"

    private fun read(): JSONObject = try { JSONObject(kv.get(slot) ?: "{}") } catch (e: Exception) { JSONObject() }
    private fun write(o: JSONObject) = kv.put(slot, o.toString())

    private fun put(key: String, name: String, account: String) {
        val o = read()
        o.put(key, JSONObject().put("name", name).put("account", account))
        write(o)
    }

    private fun find(key: String): Contact? {
        val e = read().optJSONObject(key) ?: return null
        return toContact(key, e)
    }

    private fun toContact(key: String, e: JSONObject): Contact {
        val kind = when {
            key.startsWith("P:") -> ContactKind.PAYBILL
            key.startsWith("T:") -> ContactKind.TILL
            else -> ContactKind.PHONE
        }
        val number = if (kind == ContactKind.PHONE) key else key.substring(2)
        return Contact(key, kind, e.optString("name"), number, e.optString("account"))
    }

    fun putPhone(number: String, name: String) = put(number, name, "")
    fun phone(number: String): Contact? = find(number)

    fun putPaybill(number: String, name: String, account: String) = put("P:$number", name, account)
    fun paybill(number: String): Contact? = find("P:$number")

    fun putTill(number: String, name: String) = put("T:$number", name, "")
    fun till(number: String): Contact? = find("T:$number")

    fun rename(key: String, name: String) {
        val c = find(key) ?: return
        put(key, name, c.account)
    }

    fun setAccount(key: String, account: String) {
        val c = find(key) ?: return
        put(key, c.name, account)
    }

    fun delete(key: String) {
        val o = read()
        o.remove(key)
        write(o)
    }

    fun clear() = kv.remove(slot)

    /** Every saved entry, sorted by name. */
    fun all(): List<Contact> {
        val o = read()
        return o.keys().asSequence().mapNotNull { k -> o.optJSONObject(k)?.let { toContact(k, it) } }
            .sortedWith(compareBy({ it.name.lowercase() }, { it.key })).toList()
    }
}
