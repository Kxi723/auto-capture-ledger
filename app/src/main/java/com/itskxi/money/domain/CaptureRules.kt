package com.itskxi.money.domain

/** A payment app whose notifications may be read. Everything else is ignored unseen. */
enum class PaymentApp(val packageName: String, val label: String) {
    HLB("my.com.hongleongconnect.mobileconnect", "HLB Connect"),
    SAMSUNG_WALLET("com.samsung.android.spay", "Samsung Wallet"),
    TNG("my.com.tngdigital.ewallet", "TnG eWallet"),
    ;

    companion object {
        fun of(packageName: String?): PaymentApp? = entries.firstOrNull { it.packageName == packageName }
    }
}

/**
 * True for messages that mention one-time codes. A code must never be stored, but many payment messages
 * only warn "never share your TAC", so these are kept with every digit hidden ([maskDigits]).
 */
fun looksLikeSecurityCode(text: String): Boolean = CODE_WORDS.containsMatchIn(text)

/**
 * [text] with every digit replaced by 9, so a sample shows how a bank writes amounts, dates and card
 * numbers without telling the real ones.
 */
fun maskDigits(text: String): String = text.map { if (it.isDigit()) '9' else it }.joinToString("")

private val CODE_WORDS = Regex(
    """\b(OTP|TAC|PAC|one[- ]time|verification code|security code|passcode|password|kod pengesahan)\b|验证码|驗證碼""",
    RegexOption.IGNORE_CASE,
)
