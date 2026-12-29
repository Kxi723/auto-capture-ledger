package com.itskxi.money.domain

import java.math.BigInteger

/** The ringgit of the TnG eWallet, and the Singapore dollar. What the owner uses is in [Currencies]. */
const val MYR = "MYR"
const val SGD = "SGD"

/** One in the "times 1,000,000" form exchange rates are stored in. */
private const val MICROS = 1_000_000L

/**
 * Converts between the main currency and another one, rounding half up.
 *
 * @param amount in the minor unit (sen, cents) of [from].
 * @param rateMicros main currency for one of the other, times 1,000,000.
 * @throws IllegalArgumentException between two others, which would need two rates.
 */
fun convertMoney(amount: Long, from: String, to: String, rateMicros: Long): Long {
    require(rateMicros > 0) { "Exchange rate must be positive" }
    return when {
        from == to -> amount
        to == Currencies.home -> amount.timesOver(rateMicros, MICROS)
        else -> {
            require(from == Currencies.home) { "No rate from $from to $to" }
            amount.timesOver(MICROS, rateMicros)
        }
    }
}

/** This times [by] divided by [over], rounded half up. The product can be too large for a Long, e.g. with rupiah. */
private fun Long.timesOver(by: Long, over: Long): Long {
    val (whole, rest) = (toBigInteger() * by.toBigInteger() + (over / 2).toBigInteger()).divideAndRemainder(over.toBigInteger())
    return (if (rest.signum() < 0) whole - BigInteger.ONE else whole).coerceIn(-LARGEST, LARGEST).toLong()
}

/** Reads a rate typed by the owner, e.g. "3.21"; null unless it is believable. For ringgit and Singapore dollars that is known. */
fun parseRateMicros(text: String, pair: CurrencyPair = Currencies.pair): Long? {
    val match = RATE_PATTERN.matchEntire(text.trim()) ?: return null
    val micros = match.groupValues[1].toLong() * MICROS + match.groupValues[2].padEnd(6, '0').toLong()
    return micros.takeIf { if (pair == Currencies.Usual) it in MIN_RATE..MAX_RATE else it > 0 }
}

/** A rate as shown and edited: four decimals, "3.2091", or six when it is small. */
fun rateText(rateMicros: Long): String {
    if (rateMicros < MICROS / 10) return "0.${rateMicros.toString().padStart(6, '0')}"
    val rounded = (rateMicros + 50) / 100
    return "${rounded / 10_000}.${(rounded % 10_000).toString().padStart(4, '0')}"
}

private val RATE_PATTERN = Regex("""(\d{1,7})(?:\.(\d{0,6}))?""")
private const val MIN_RATE = 1 * MICROS
private const val MAX_RATE = 10 * MICROS
private val LARGEST = 1_000_000_000_000_000L.toBigInteger()

/** How an entry is stored after its currencies are worked out. See [EntryDraft.amounts]. */
data class EntryAmounts(
    /** In the currency of the paying or receiving account. */
    val amountSen: Long,
    /** What arrives in the other account of a transfer when its currency differs. */
    val toAmountSen: Long? = null,
    /** What was typed, when that was not the account's currency. */
    val originalAmountMinor: Long? = null,
    val originalCurrency: String? = null,
    /** Kept whenever another currency is involved, so old statistics never move with the rate. */
    val fxRateMicros: Long? = null,
)

/** The currencies beside the main one that are involved, so the entry needs an exchange rate. With two there is none that fits. */
fun EntryDraft.foreignCurrencies(accountCurrency: String, toCurrency: String?): Set<String> =
    setOfNotNull(currency, accountCurrency, toCurrency.takeIf { type == TransactionType.TRANSFER }) - Currencies.home

/**
 * Works out the stored amounts from the typed one.
 *
 * @param accountCurrency currency of the paying or receiving account.
 * @param toCurrency currency of the "To" account; transfers only.
 */
fun EntryDraft.amounts(accountCurrency: String, toCurrency: String? = null): EntryAmounts {
    if (foreignCurrencies(accountCurrency, toCurrency).isEmpty()) return EntryAmounts(amountSen)
    val rate = requireNotNull(rateMicros) { "An entry in another currency needs an exchange rate" }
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
