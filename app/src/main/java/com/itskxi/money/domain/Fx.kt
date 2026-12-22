package com.itskxi.money.domain

/** The two currencies of the app. Statistics and totals are always in [MYR]. */
const val MYR = "MYR"
const val SGD = "SGD"

/** One in the "times 1,000,000" form exchange rates are stored in. */
private const val MICROS = 1_000_000L

/**
 * Converts between MYR and SGD, rounding half up.
 *
 * @param amount in the minor unit (sen, cents) of [from].
 * @param rateMicros ringgit for one Singapore dollar, times 1,000,000.
 */
fun convertMoney(amount: Long, from: String, to: String, rateMicros: Long): Long {
    require(rateMicros > 0) { "Exchange rate must be positive" }
    return when {
        from == to -> amount
        from == SGD -> Math.floorDiv(Math.addExact(Math.multiplyExact(amount, rateMicros), MICROS / 2), MICROS)
        else -> Math.floorDiv(Math.addExact(Math.multiplyExact(amount, MICROS), rateMicros / 2), rateMicros)
    }
}

/** Reads a rate typed by the owner, e.g. "3.21"; null unless it is a believable MYR per SGD rate. */
fun parseRateMicros(text: String): Long? {
    val match = RATE_PATTERN.matchEntire(text.trim()) ?: return null
    val micros = match.groupValues[1].toLong() * MICROS + match.groupValues[2].padEnd(6, '0').toLong()
    return micros.takeIf { it in MIN_RATE..MAX_RATE }
}

/** A rate as shown and edited: four decimals, "3.2091". */
fun rateText(rateMicros: Long): String {
    val rounded = (rateMicros + 50) / 100
    return "${rounded / 10_000}.${(rounded % 10_000).toString().padStart(4, '0')}"
}

private val RATE_PATTERN = Regex("""(\d{1,2})(?:\.(\d{0,6}))?""")
private const val MIN_RATE = 1 * MICROS
private const val MAX_RATE = 10 * MICROS

/** How an entry is stored after its currencies are worked out. See [EntryDraft.amounts]. */
data class EntryAmounts(
    /** In the currency of the paying or receiving account. */
    val amountSen: Long,
    /** What arrives in the other account of a transfer when its currency differs. */
    val toAmountSen: Long? = null,
    /** What was typed, when that was not the account's currency. */
    val originalAmountMinor: Long? = null,
    val originalCurrency: String? = null,
    /** Kept whenever Singapore dollars are involved, so old statistics never move with the rate. */
    val fxRateMicros: Long? = null,
)

/** True when Singapore dollars are involved, so the entry needs an exchange rate. */
fun EntryDraft.involvesSgd(accountCurrency: String, toCurrency: String?): Boolean =
    currency == SGD || accountCurrency == SGD || (type == TransactionType.TRANSFER && toCurrency == SGD)

/**
 * Works out the stored amounts from the typed one.
 *
 * @param accountCurrency currency of the paying or receiving account.
 * @param toCurrency currency of the "To" account; transfers only.
 */
fun EntryDraft.amounts(accountCurrency: String, toCurrency: String? = null): EntryAmounts {
    if (!involvesSgd(accountCurrency, toCurrency)) return EntryAmounts(amountSen)
    val rate = requireNotNull(rateMicros) { "An entry with Singapore dollars needs an exchange rate" }
    fun into(target: String) = convertMoney(amountSen, currency, target, rate).coerceAtLeast(1)
    val typedElsewhere = currency != accountCurrency
    return EntryAmounts(
        amountSen = into(accountCurrency),
        toAmountSen = toCurrency?.takeIf { type == TransactionType.TRANSFER && it != accountCurrency }?.let(::into),
        originalAmountMinor = amountSen.takeIf { typedElsewhere },
        originalCurrency = currency.takeIf { typedElsewhere },
        fxRateMicros = rate,
    )
}
