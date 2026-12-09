package com.smartmessages.app

/** Finds a one-time code in a message, only when the text looks like an OTP message. */
object Otp {
    private val hint = Regex(
        """\b(otp|one[- ]time|verification|verify|passcode|security code|pin|code)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val digits = Regex("""(?<![\d.,])(\d{4}[ -]\d{4}|\d{3}[ -]\d{3,4}|\d{4,8})(?![\d.,])""")

    fun find(body: String): String? {
        if (!hint.containsMatchIn(body)) return null
        return digits.find(body)?.value?.replace(Regex("[ -]"), "")
    }
}
