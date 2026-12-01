package com.smartmessages.app

/**
 * Truecaller-style sender identification, done locally.
 * Add more entries to [known] as you learn more sender IDs (keyword is matched against the
 * sender with everything except letters and digits removed, upper-cased).
 */
object SenderDirectory {

    private data class Entry(val keyword: String, val name: String, val category: Category)

    private val known = listOf(
        Entry("MPESA", "M-PESA", Category.MPESA),
        Entry("SAFARICOM", "Safaricom", Category.TELCO),
        Entry("AIRTEL", "Airtel", Category.TELCO),
        Entry("TELKOM", "Telkom", Category.TELCO),
        Entry("KCB", "KCB Bank", Category.BANK),
        Entry("EQUITY", "Equity Bank", Category.BANK),
        Entry("COOPBANK", "Co-op Bank", Category.BANK),
        Entry("ABSA", "Absa Bank", Category.BANK),
        Entry("NCBA", "NCBA Bank", Category.BANK),
        Entry("STANBIC", "Stanbic Bank", Category.BANK),
        Entry("STANCHART", "Standard Chartered", Category.BANK),
        Entry("DTB", "Diamond Trust Bank", Category.BANK),
        Entry("FAMILYBANK", "Family Bank", Category.BANK),
        Entry("IMBANK", "I&M Bank", Category.BANK),
        Entry("KPLC", "Kenya Power", Category.BUSINESS),
        Entry("KRA", "Kenya Revenue Authority", Category.BUSINESS),
    )

    private val phoneNumber = Regex("^\\+?[0-9]{7,15}$")

    /** True when the sender is in our directory (shown with a green "Verified" badge). */
    fun isVerified(address: String): Boolean {
        val key = address.uppercase().filter { it.isLetterOrDigit() }
        return known.any { key.contains(it.keyword) }
    }

    fun identify(address: String): Pair<String, Category> {
        val trimmed = address.trim()
        if (phoneNumber.matches(trimmed)) return trimmed to Category.PERSONAL
        val key = trimmed.uppercase().filter { it.isLetterOrDigit() }
        known.firstOrNull { key.contains(it.keyword) }?.let { return it.name to it.category }
        // Short codes (e.g. 22443) and alphanumeric sender IDs are businesses / promos.
        return (if (trimmed.isEmpty()) "Unknown" else trimmed) to Category.BUSINESS
    }
}
