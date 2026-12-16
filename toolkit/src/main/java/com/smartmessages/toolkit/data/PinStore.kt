package com.smartmessages.toolkit.data

import com.smartmessages.toolkit.util.Clock
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

sealed interface PinCheck {
    object Ok : PinCheck
    data class Wrong(val attemptsLeft: Int) : PinCheck
    data class Locked(val minutesLeft: Int) : PinCheck
}

/**
 * The 4-digit PIN: random salt + PBKDF2 hash (never the PIN itself), a counter of wrong tries and a 30-minute lock.
 * Note: a 4-digit PIN has only 10,000 possibilities, so hashing slows guessing down but cannot stop it.
 */
class PinStore(
    private val kv: KeyValueStore,
    private val clock: Clock,
    private val algorithm: String = "PBKDF2WithHmacSHA256",
    private val iterations: Int = 120_000,
    private val random: SecureRandom = SecureRandom(),
) {
    companion object {
        const val MAX_TRIES = 3
        const val LOCK_MS = 30 * 60_000L

        /** SHA-256 variant is not available below API 26. */
        fun algorithmFor(sdk: Int) = if (sdk >= 26) "PBKDF2WithHmacSHA256" else "PBKDF2WithHmacSHA1"
    }

    // java.util.Base64 needs API 26; android.util.Base64 is not available in JVM tests, so encode by hand.
    private fun enc(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun dec(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    private fun hash(pin: String, salt: ByteArray): ByteArray {
        val chars = pin.toCharArray()
        try {
            return SecretKeyFactory.getInstance(algorithm)
                .generateSecret(PBEKeySpec(chars, salt, iterations, 256)).encoded
        } finally {
            chars.fill('0')
        }
    }

    fun hasPin(): Boolean = kv.get("pin_hash") != null

    fun create(pin: String) {
        require(Regex("\\d{4}").matches(pin)) { "PIN must be 4 digits" }
        val salt = ByteArray(16).also { random.nextBytes(it) }
        kv.put("pin_salt", enc(salt))
        kv.put("pin_hash", enc(hash(pin, salt)))
        kv.put("pin_fails", "0")
        kv.remove("pin_lock_until")
    }

    /** Minutes left on the lock (rounded up), or 0 when not locked. */
    fun lockMinutesLeft(): Int {
        val until = kv.get("pin_lock_until")?.toLongOrNull() ?: return 0
        val left = until - clock.now()
        if (left <= 0) { kv.remove("pin_lock_until"); return 0 }
        return ((left + 59_999) / 60_000).toInt()
    }

    fun verify(pin: String): PinCheck {
        val mins = lockMinutesLeft()
        if (mins > 0) return PinCheck.Locked(mins)
        val salt = dec(kv.get("pin_salt") ?: return PinCheck.Wrong(MAX_TRIES))
        val stored = dec(kv.get("pin_hash") ?: return PinCheck.Wrong(MAX_TRIES))
        if (MessageDigest.isEqual(stored, hash(pin, salt))) {
            kv.put("pin_fails", "0")
            return PinCheck.Ok
        }
        val fails = (kv.get("pin_fails")?.toIntOrNull() ?: 0) + 1
        if (fails >= MAX_TRIES) {
            kv.put("pin_fails", "0")
            kv.put("pin_lock_until", (clock.now() + LOCK_MS).toString())
            return PinCheck.Locked((LOCK_MS / 60_000).toInt())
        }
        kv.put("pin_fails", fails.toString())
        return PinCheck.Wrong(MAX_TRIES - fails)
    }

    fun clear() {
        listOf("pin_salt", "pin_hash", "pin_fails", "pin_lock_until").forEach(kv::remove)
    }
}
