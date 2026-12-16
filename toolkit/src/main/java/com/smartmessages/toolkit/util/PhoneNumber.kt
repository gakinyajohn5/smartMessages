package com.smartmessages.toolkit.util

object PhoneNumber {
    /** Returns the 10-digit local form (0712345678), or null if the text is not a Kenyan mobile number. */
    fun normalize(input: String): String? {
        var s = input.filterNot { it == ' ' || it == '-' || it == '(' || it == ')' }
        if (s.startsWith("+")) s = s.substring(1)
        if (s.isEmpty() || !s.all { it in '0'..'9' }) return null
        return when {
            Regex("0[17]\\d{8}").matches(s) -> s
            Regex("[17]\\d{8}").matches(s) -> "0$s"
            Regex("254[17]\\d{8}").matches(s) -> "0" + s.substring(3)
            else -> null
        }
    }
}
