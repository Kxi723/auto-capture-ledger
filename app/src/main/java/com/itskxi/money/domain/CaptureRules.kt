package com.itskxi.money.domain

/** True for messages that mention one-time codes. They are never kept, also when they only warn "never share your TAC". */
fun looksLikeSecurityCode(text: String): Boolean = CODE_WORDS.containsMatchIn(text)

/** Stricter, for messages nothing is known about: a word that can mean a code, and a number that could be one. */
fun mayHoldCode(text: String): Boolean = CODE_HINT.containsMatchIn(text) && CODE_NUMBER.containsMatchIn(text)

// Not \b: on the phone a Chinese character is part of a word, so there is no edge in "\u60A8\u7684OTP\u662F".
private val CODE_WORDS = Regex(
    """(?<![A-Za-z0-9])(?:OTP|TAC|PAC|one[- ]time|verification code|security code|passcode|password|kod pengesahan)(?![A-Za-z0-9])|""" +
        "\u9A8C\u8BC1\u7801|\u9A57\u8B49\u78BC|\u6821\u9A8C\u7801|\u6821\u9A57\u78BC|\u52A8\u6001\u7801|\u52D5\u614B\u78BC|(?<!\u514D)\u5BC6[\u7801\u78BC]|\u5B89\u5168\u7801|\u5B89\u5168\u78BC|" +
        "\u8A8D\u8A3C|\u78BA\u8A8D\u30B3\u30FC\u30C9|\u6697\u8A3C\u756A\u53F7|\uC778\uC99D\uBC88\uD638|\uBE44\uBC00\uBC88\uD638|\uBCF4\uC548\uCF54\uB4DC|\uD655\uC778\uCF54\uB4DC|\u30D1\u30B9\u30EF\u30FC\u30C9|\u0E23\u0E2B\u0E31\u0E2A\u0E1C\u0E48\u0E32\u0E19|\u0E23\u0E2B\u0E31\u0E2A\u0E22\u0E37\u0E19\u0E22\u0E31\u0E19",
    RegexOption.IGNORE_CASE,
)

/** A QR code, a bar code and the like are for paying; so are the Chinese words for them, and for a number. */
private val CODE_HINT = Regex(
    """(?<![A-Za-z0-9])(?:(?<!QR[ -])(?<!bar[ -])codes?|kod(?! QR)|pin|token|login|log in)(?![A-Za-z0-9])|""" +
        "(?<![\u626B\u6383\u7EF4\u7DAD\u6761\u689D\u6B3E\u53F7\u865F\u6570\u6578\u4ED8\u6536\u5BC6])[\u7801\u78BC](?![\u5934\u982D])|" +
        "(?<!QR|\u30D0\u30FC|\u4E8C\u6B21\u5143)\u30B3\u30FC\u30C9|\u0E23\u0E2B\u0E31\u0E2A(?! ?QR|\u0E2D\u0E49\u0E32\u0E07\u0E2D\u0E34\u0E07|\u0E23\u0E49\u0E32\u0E19\u0E04\u0E49\u0E32)",
    RegexOption.IGNORE_CASE,
)
private val CODE_NUMBER = Regex("""(?<![\d.,])\d{3}[ -]?\d{1,5}(?![\d.,]\d|\d)""")
