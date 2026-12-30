package com.itskxi.money.domain

/**
 * A currency the app can use. Amounts of every one are kept in hundredths, also of those without coins.
 *
 * @property name for a list, "Malaysian ringgit".
 * @property plural in a sentence, "Singapore dollars".
 * @property dollarOf the letters that stand before a plain dollar sign, "US" in "US $5"; null when it is no dollar.
 * @property marks how amounts begin, beside the code; the plain dollar sign is added by [dollarOf].
 * @property names in other scripts, before or after an amount.
 * @property units what only follows an amount, as in "100元".
 */
data class CurrencyInfo(
    val code: String,
    val name: String,
    val symbol: String,
    val plural: String = name,
    val dollarOf: String? = null,
    val marks: List<String> = listOf(symbol),
    /** Nobody pays a part of one. */
    val wholeOnly: Boolean = false,
    val names: List<String> = emptyList(),
    val units: List<String> = emptyList(),
)

/** The main currency and the one for trips. */
data class CurrencyPair(val home: String, val travel: String) {
    init {
        require(home != travel && Currencies.of(home) != null && Currencies.of(travel) != null) { "Not two currencies: $home, $travel" }
    }
}

/**
 * The two currencies in use. Totals, statistics, budgets and IOUs are in [home], which stays the same once there are
 * entries; [travel] can be typed as well and is converted. They are the same everywhere in the app and hardly ever
 * change, so they are kept here rather than handed through every screen. CurrencySettings remembers them.
 */
object Currencies {
    /** Those with a daily rate of the European Central Bank. */
    val all: List<CurrencyInfo> = listOf(
        CurrencyInfo("MYR", "Malaysian ringgit", "RM", names = listOf("\u4EE4\u5409", "\u9A6C\u5E01", "\u99AC\u5E63")),
        CurrencyInfo("SGD", "Singapore dollar", "S$", "Singapore dollars", "SG", listOf("S$", "SG$"), names = listOf("\u65B0\u5143", "\u65B0\u5E01", "\u65B0\u5E63")),
        CurrencyInfo("AUD", "Australian dollar", "A$", "Australian dollars", "AU", listOf("A$", "AU$"), names = listOf("\u6FB3\u5143", "\u6FB3\u5E01", "\u6FB3\u5E63")),
        CurrencyInfo("BRL", "Brazilian real", "R$", "Brazilian reais"),
        CurrencyInfo("GBP", "British pound", "\u00A3", "British pounds", names = listOf("\u82F1\u9551", "\u82F1\u938A")),
        CurrencyInfo("CAD", "Canadian dollar", "C$", "Canadian dollars", "CA", listOf("C$", "CA$"), names = listOf("\u52A0\u5143", "\u52A0\u5E01", "\u52A0\u5E63")),
        CurrencyInfo("CNY", "Chinese yuan", "CN\u00A5", marks = listOf("CN\u00A5", "\u00A5", "\uFFE5", "RMB"), names = listOf("\u4EBA\u6C11\u5E01", "\u4EBA\u6C11\u5E63"), units = listOf("\u5143")),
        CurrencyInfo("CZK", "Czech koruna", "K\u010D"),
        CurrencyInfo("DKK", "Danish krone", "DKK", "Danish kroner"),
        CurrencyInfo("EUR", "Euro", "\u20AC", "euros", names = listOf("\u6B27\u5143", "\u6B50\u5143")),
        CurrencyInfo("HKD", "Hong Kong dollar", "HK$", "Hong Kong dollars", "HK", names = listOf("\u6E2F\u5143", "\u6E2F\u5E01", "\u6E2F\u5E63"), units = listOf("\u5143")),
        CurrencyInfo("HUF", "Hungarian forint", "Ft", wholeOnly = true),
        CurrencyInfo("ISK", "Icelandic krona", "ISK", wholeOnly = true),
        CurrencyInfo("INR", "Indian rupee", "\u20B9", "Indian rupees", marks = listOf("\u20B9", "Rs", "Rs.")),
        CurrencyInfo("IDR", "Indonesian rupiah", "Rp", wholeOnly = true, names = listOf("\u5370\u5C3C\u76FE")),
        CurrencyInfo("ILS", "Israeli shekel", "\u20AA", "Israeli shekels"),
        CurrencyInfo("JPY", "Japanese yen", "\u00A5", marks = listOf("\u00A5", "\uFFE5"), wholeOnly = true, names = listOf("\u65E5\u5143", "\u65E5\u5706", "\u65E5\u5713"), units = listOf("\u5186")),
        CurrencyInfo("MXN", "Mexican peso", "MX$", "Mexican pesos"),
        CurrencyInfo("NZD", "New Zealand dollar", "NZ$", "New Zealand dollars", "NZ", names = listOf("\u7EBD\u5143", "\u7D10\u5143")),
        CurrencyInfo("NOK", "Norwegian krone", "NOK", "Norwegian kroner"),
        CurrencyInfo("PHP", "Philippine peso", "\u20B1", "Philippine pesos", names = listOf("\u6BD4\u7D22")),
        CurrencyInfo("PLN", "Polish zloty", "z\u0142"),
        CurrencyInfo("RON", "Romanian leu", "RON", "Romanian lei"),
        CurrencyInfo("ZAR", "South African rand", "ZAR"),
        CurrencyInfo("KRW", "South Korean won", "\u20A9", wholeOnly = true, names = listOf("\u97E9\u5143", "\u97D3\u5143", "\u97E9\u5E01", "\u97D3\u5E63"), units = listOf("\uC6D0")),
        CurrencyInfo("SEK", "Swedish krona", "SEK", "Swedish kronor"),
        CurrencyInfo("CHF", "Swiss franc", "CHF", "Swiss francs", names = listOf("\u745E\u58EB\u6CD5\u90CE")),
        CurrencyInfo("THB", "Thai baht", "\u0E3F", names = listOf("\u6CF0\u94E2", "\u6CF0\u9296"), units = listOf("\u0E1A\u0E32\u0E17")),
        CurrencyInfo("TRY", "Turkish lira", "\u20BA"),
        CurrencyInfo("USD", "US dollar", "US$", "US dollars", "US", names = listOf("\u7F8E\u5143", "\u7F8E\u91D1")),
    )

    private val byCode = all.associateBy { it.code }

    fun of(code: String): CurrencyInfo? = byCode[code]

    /** What the app had before there was a choice. */
    val Usual = CurrencyPair(MYR, SGD)

    @Volatile
    var pair: CurrencyPair = Usual
        private set

    val home: String get() = pair.home
    val travel: String get() = pair.travel

    fun use(pair: CurrencyPair) {
        this.pair = pair
    }

    operator fun contains(code: String) = code == home || code == travel

    /** A first guess for a new phone set to [region], a currency code. */
    fun usualFor(region: String?): CurrencyPair = when (region) {
        null, MYR -> Usual
        SGD -> CurrencyPair(SGD, MYR)
        "USD" -> CurrencyPair("USD", "EUR")
        else -> if (of(region) == null) Usual else CurrencyPair(region, "USD")
    }
}

/** "RM" or "S$"; the code of a currency the app does not know. */
fun symbolOf(currency: String): String = Currencies.of(currency)?.symbol ?: currency
