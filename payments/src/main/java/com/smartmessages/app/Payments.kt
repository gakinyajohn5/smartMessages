import java.time.LocalDate

class SimulatedGateway(
    private val dateProvider: () -> LocalDate = { LocalDate.now() },
) : PaymentGateway {

    override suspend fun pay(request: PaymentRequest, currentBalance: Double): PaymentResult {
        validatePayment(request)?.let { return PaymentResult.Failure(it) }

        delay(1200) // pretend to talk to a server

        val fee = feeFor(request.kind, request.amount)
        if (request.amount + fee > currentBalance) {
            return PaymentResult.Failure("Not enough balance")
        }
        return PaymentResult.Success(
            DemoPayment(
                ref = newRef(),
                kind = request.kind,
                recipient = request.recipient.trim().uppercase(),
                number = request.number.trim(),
                account = request.account.trim().uppercase(),
                amount = request.amount,
                fee = fee,
                balanceAfter = Math.round((currentBalance - request.amount - fee) * 100) / 100.0,
                timestamp = System.currentTimeMillis(),
            )
        )
    }

    fun newRef(date: LocalDate = dateProvider()): String {
        val monthLetter = monthCycleLetter(date)
        val dayLetter = dayOfMonthLetter(date)
        val template = PATTERN_TEMPLATES[Random.nextInt(PATTERN_TEMPLATES.size)]

        val suffix = buildString(template.length) {
            for (ch in template) {
                when (ch) {
                    'L' -> append(LETTERS[Random.nextInt(LETTERS.length)])
                    'N' -> append(DIGITS[Random.nextInt(DIGITS.length)])
                }
            }
        }
        return "U$monthLetter$dayLetter$suffix"
    }

    /**
     * Cycles month letters starting with L (e.g., Dec -> L => UL..., Jan -> M => UM..., Feb -> N => UN...).
     * Anchored to Dec 2026 so Dec 2026 = L, Jan 2027 = M, Feb 2027 = N.
     */
    private fun monthCycleLetter(date: LocalDate): Char {
        val monthsFromDec2026 = (date.year - 2026) * 12 + (date.monthValue - 12)
        val startIndex = LETTERS.indexOf('L')
        val idx = ((startIndex + monthsFromDec2026) % LETTERS.length + LETTERS.length) % LETTERS.length
        return LETTERS[idx]
    }

    /** Maps day 1..31 to A..Z (wrapping after 26). */
    private fun dayOfMonthLetter(date: LocalDate): Char {
        val idx = (date.dayOfMonth - 1) % LETTERS.length
        return LETTERS[idx]
    }

    companion object {
        const val LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        const val DIGITS = "0123456789"
        val PATTERN_TEMPLATES = listOf(
            "LLLNLLLL",
            "LLLNLLLN",
            "LLNLLLLL",
        )
    }
}
