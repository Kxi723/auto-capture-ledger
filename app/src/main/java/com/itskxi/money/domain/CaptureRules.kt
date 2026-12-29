package com.itskxi.money.domain

/** A payment app whose messages the app knows by itself. The owner can add others, see CaptureApps. */
enum class PaymentApp(val packageName: String, val label: String) {
    TNG("my.com.tngdigital.ewallet", "TnG eWallet"),
    SAMSUNG_WALLET("com.samsung.android.spay", "Samsung Wallet"),
    ;

    companion object {
        fun of(packageName: String?): PaymentApp? = entries.firstOrNull { it.packageName == packageName }
    }
}

/** True for messages that mention one-time codes. They are never kept, also when they only warn "never share your TAC". */
fun looksLikeSecurityCode(text: String): Boolean = CODE_WORDS.containsMatchIn(text)

private val CODE_WORDS = Regex(
    """\b(OTP|TAC|PAC|one[- ]time|verification code|security code|passcode|password|kod pengesahan)\b|验证码|驗證碼""",
    RegexOption.IGNORE_CASE,
)
