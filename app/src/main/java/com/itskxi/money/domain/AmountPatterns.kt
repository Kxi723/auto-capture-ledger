package com.itskxi.money.domain

/** How amounts in the two currencies of [pair] are written in notifications. */
internal class AmountPatterns private constructor(private val pair: CurrencyPair) {
    private val two = listOf(pair.home, pair.travel).map { requireNotNull(Currencies.of(it)) }

    /** The one meant by a dollar sign without a country: the main currency, when both are dollars. */
    private val dollar = two.firstOrNull { it.dollarOf != null }

    /** Codes of others, so theirs is not taken for one of the two. */
    private val foreign = (OTHERS + listOf(MYR, SGD)).filter { it !in codes(two) }.joinToString("|")

    private val plainDollar = dollar?.let { "|(?<!\\b(?:${(COUNTRIES - it.dollarOf).joinToString("|")}|$foreign) )" + bare("$", two.lastOrNull { other -> other != it && other.dollarOf != null }) }.orEmpty()

    /** "RM" and "MYR"; the longest first, so "Rs." is not read as "Rs". */
    private val marks = two.flatMap { it.marks + it.code }.distinct().sortedByDescending { it.length }.joinToString("|") { mark ->
        val owners = two.filter { mark in it.marks }
        // A sign of its own can belong to others too, as in "JPY \u00A5500".
        if (mark.first().isLetter()) Regex.escape(mark) else "(?<!\\b(?:$foreign) )" + bare(mark, owners.getOrNull(1))
    }

    /** A sign that both currencies use is the first one's, unless the code of the [other] stands beside it. */
    private fun bare(sign: String, other: CurrencyInfo?): String {
        val mark = Regex.escape(sign)
        return if (other == null) mark else """(?<!\b${other.code} )$mark(?! ?[\d.,]*\d ?${other.code}\b)|${other.code} $mark"""
    }

    /** Marks of letters can also follow the amount. */
    private val marksAfter = two.flatMap { info -> info.marks.filter { it.all(Char::isLetter) } + info.code }.distinct().joinToString("|")

    /**
     * "RM 12.50", "S$12.50" and "$5", or "12.50 SGD"; not the dollars of other countries, as in "$5 USD" or "US $5".
     * A number before the currency is no amount when a better one comes right after it, as in "card 4321 RM 12.50", but
     * a date or time after it changes nothing, as in "12.50 SGD 14:30".
     */
    val any = Regex(
        """(?<![A-Za-z$])($marks$plainDollar) ?$DIGITS(?! ?(?:$foreign)\b)|""" +
            """(?<![\d.,:/])(\d{1,3}(?:,\d{3})+\.\d{1,2}|\d+\.\d{1,2})(?![\d,]*\d|\.\d) ?($marksAfter)\b(?! ?\d[\d,]*\.\d{2}(?!\d))|""" +
            """(?<![\d.,:/])(\d{1,3}(?:,\d{3})+|\d+)(?![\d,.]*\d) ?($marksAfter)\b(?! ?\d[\d,]*(?:\.\d{1,2})?(?![\d,.]*[-/:\d]))""",
        RegexOption.IGNORE_CASE,
    )

    /** A number with two decimals that belongs to no other currency. */
    val plain = Regex(
        """(?<![\d.,:/])(?<!(?:$foreign) ?)(?<!(?:Rp|${if (pair.home == MYR || pair.travel == MYR) "" else "RM|"}[A-Z]\$|[$\u20AC\u00A3\u00A5\u0E3F\u20B9\u20A9\u20B1\u20AA\u20BA]) ?)(\d{1,3}(?:,\d{3})+\.\d{2}|\d+\.\d{2})(?![\d%:/]|\.\d| ?(?:$foreign|%))""",
        RegexOption.IGNORE_CASE,
    )

    /** Shop, then amount, and nothing after it. */
    val atTheEnd = Regex("""^(.*[^\s\-+]) ($marks$plainDollar) ?$DECIMALS$""", RegexOption.IGNORE_CASE)

    /** The currency of a mark found by one of these. */
    fun currencyOf(sign: String): String =
        if (sign == "$" && dollar != null) dollar.code else two.firstOrNull { sign.startsWith(it.code, ignoreCase = true) }?.code ?: two.firstOrNull { info -> (info.marks + info.code).any { it.equals(sign, ignoreCase = true) } }?.code ?: pair.home

    companion object {
        private fun codes(infos: List<CurrencyInfo>) = infos.flatMap { listOf(it.code) + it.marks }

        private const val DIGITS = """(\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)(?![\d,]*\d|\.\d)"""

        /** Codes that are seen here, and are no word. */
        private val OTHERS = listOf("USD", "EUR", "GBP", "IDR", "THB", "JPY", "AUD", "CNY", "RMB", "HKD", "TWD", "KRW", "PHP", "VND", "INR", "NZD", "CAD", "CHF", "BND")
        private val COUNTRIES = listOf("US", "AU", "HK", "NZ", "CA", "NT", "SG")

        // Last, because it needs the ones above.
        @Volatile
        private var last = AmountPatterns(Currencies.pair)

        /** For the currencies in use. */
        val now: AmountPatterns
            get() = last.takeIf { it.pair == Currencies.pair } ?: AmountPatterns(Currencies.pair).also { last = it }
    }
}
