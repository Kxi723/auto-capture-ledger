package com.itskxi.money.domain

/** How amounts in the two currencies of [pair] are written in notifications. */
internal class AmountPatterns private constructor(private val pair: CurrencyPair) {
    private val two = listOf(pair.home, pair.travel).map { requireNotNull(Currencies.of(it)) }

    /** The one meant by a dollar sign without a country: the main currency, when both are dollars. */
    private val dollar = two.firstOrNull { it.dollarOf != null }

    /** Codes of others, so theirs is not taken for one of the two. */
    private val foreign = (OTHERS + Currencies.all.map { it.code }.filter { it !in WORDS }).distinct().filter { it !in codes(two) }.joinToString("|")

    /** Their names in other scripts. The character for a Chinese yuan is left out: others are written with it too. */
    private val foreignNames = Currencies.all.filter { it !in two }.flatMap { it.names + it.units }.filter { it != YUAN }.distinct().joinToString("|")

    /** What says after an amount that it is another currency, or thousands of it. */
    private val notOurs = """(?:$foreign)$END|$foreignNames|[\u4E07\u842C\u4EBF\u5104\uB9CC]"""

    private val plainDollar = dollar?.let { "|(?<!$START(?:${(COUNTRIES - it.dollarOf).joinToString("|")}|$foreign) )" + bare("$", two.lastOrNull { other -> other != it && other.dollarOf != null }) }.orEmpty()

    /** "RM" and "MYR"; the longest first, so "Rs." is not read as "Rs". */
    private val marks = two.flatMap { it.marks + it.names + it.code }.distinct().sortedByDescending { it.length }.joinToString("|") { mark ->
        val owners = two.filter { mark in it.marks }
        // A sign of its own can belong to others too, as in "JPY \u00A5500".
        if (mark.first().isLetter()) Regex.escape(mark) else "(?<!$START(?:$foreign) )" + bare(mark, owners.getOrNull(1))
    }

    /** A sign that both currencies use is the first one's, unless the code of the [other] stands beside it. */
    private fun bare(sign: String, other: CurrencyInfo?): String {
        val mark = Regex.escape(sign)
        if (other == null) return mark
        val codes = other.letters.joinToString("|", "(?:", ")")
        // "US $5" as well.
        val before = (other.letters + listOfNotNull(other.dollarOf.takeIf { sign == "$" })).joinToString("|", "(?:", ")")
        return """(?<!$START$before )$mark(?! ?[\d.,]*\d ?$codes$END)|$before $mark"""
    }

    /** Marks of letters can also follow the amount. */
    private val marksAfter = two.flatMap { info -> info.letters + info.names }.distinct().joinToString("|")

    /** Never empty, so the groups stay the same. */
    private val units = two.flatMap { it.units }.distinct().joinToString("|").ifEmpty { "\\uFFFF" }

    /**
     * "RM 12.50", "S$12.50" and "$5", or "12.50 SGD"; not the dollars of other countries, as in "$5 USD" or "US $5".
     * A number before the currency is no amount when a better one comes right after it, as in "card 4321 RM 12.50", but
     * a date or time after it changes nothing, as in "12.50 SGD 14:30".
     */
    val any = Regex(
        """(?<![A-Za-z$])($marks$plainDollar) ?-?$DIGITS(?! ?(?:$notOurs))|""" +
            """(?<![\d.,:/])(\d{1,3}(?:,\d{3})+\.\d{1,2}|\d+\.\d{1,2})(?![\d,]*\d|\.\d) ?($marksAfter)$END(?! ?$SIGN\d[\d,]*\.\d{2}(?!\d))|""" +
            """(?<![\d.,:/])(\d{1,3}(?:,\d{3})+|\d+)(?![\d,.]*\d) ?($marksAfter)$END(?! ?$SIGN\d[\d,]*(?:\.\d{1,2})?(?![\d,.]*[-/:\d]))|""" +
            """(?<![\d.,:/])(?<!(?:$START(?:$foreign)|$foreignNames|\p{Sc}) ?-?)(\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?) ?($units)""",
        RegexOption.IGNORE_CASE,
    )

    /** A number with two decimals that belongs to no other currency. */
    val plain = Regex(
        """(?<![\d.,:/])(?<!(?:$START(?:$foreign)|$foreignNames) ?-?)(?<!(?:$START(?:Rp|Rs\.${if (pair.home == MYR || pair.travel == MYR) "" else "|RM"})|[A-Z]\$|[$\u20AC\u00A3\u00A5\uFFE5\u0E3F\u20B9\u20A9\u20B1\u20AA\u20BA]) ?-?)(\d{1,3}(?:,\d{3})+\.\d{2}|\d+\.\d{2})(?![\d%:/]|\.\d| ?(?:$notOurs|%))""",
        RegexOption.IGNORE_CASE,
    )

    /** The currency of a mark found by one of these. */
    fun currencyOf(sign: String): String =
        if (sign == "$" && dollar != null) dollar.code else two.firstOrNull { info -> (info.letters + listOfNotNull(info.dollarOf)).any { sign.startsWith("$it ", ignoreCase = true) } }?.code ?: two.firstOrNull { info -> (info.marks + info.names + info.units + info.code).any { it.equals(sign, ignoreCase = true) } }?.code ?: pair.home

    companion object {
        /** No \b: on the phone a Chinese character right after it would be part of the word. */
        private const val END = "(?![A-Za-z0-9])"
        private const val START = "(?<![A-Za-z0-9])"
        /** Before the number, as in "SGD $5". */
        private const val SIGN = """(?:[A-Z]{0,2}\p{Sc})?"""
        private const val YUAN = "\u5143"

        private fun codes(infos: List<CurrencyInfo>) = infos.flatMap { listOf(it.code) + it.marks }

        private const val DIGITS = """(\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)(?![\d,]*\d|\.\d)"""

        /** Codes that are seen here, and are no word. */
        private val OTHERS = listOf("USD", "EUR", "GBP", "IDR", "THB", "JPY", "AUD", "CNY", "RMB", "HKD", "TWD", "KRW", "PHP", "VND", "INR", "NZD", "CAD", "CHF", "BND", "Rs", "Ft", "K\u010D", "z\u0142")

        /** These are words as well. */
        private val WORDS = listOf("TRY", "RON")
        private val COUNTRIES = listOf("US", "AU", "HK", "NZ", "CA", "NT", "SG", "MX")

        /** The code, and marks of letters. */
        private val CurrencyInfo.letters: List<String> get() = marks.filter { it.all(Char::isLetter) } + code

        // Last, because it needs the ones above.
        @Volatile
        private var last = AmountPatterns(Currencies.pair)

        /** For the currencies in use. */
        val now: AmountPatterns
            get() = last.takeIf { it.pair == Currencies.pair } ?: AmountPatterns(Currencies.pair).also { last = it }
    }
}
