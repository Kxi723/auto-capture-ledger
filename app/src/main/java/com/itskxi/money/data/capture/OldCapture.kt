package com.itskxi.money.data.capture

import android.content.SharedPreferences
import androidx.core.content.edit
import com.itskxi.money.domain.PaymentRule
import com.itskxi.money.domain.WordPlace

/**
 * Two apps that versions before 1.7.0 knew by themselves. Nothing is decided by it any more: it only brings the
 * settings of those versions along.
 */
internal object OldCapture {
    private val Tng = CaptureApp("my.com.tngdigital.ewallet", "TnG eWallet")
    private val SamsungWallet = CaptureApp("com.samsung.android.spay", "Samsung Wallet")
    val apps = listOf(Tng, SamsungWallet)

    /** Version 1.1.0 wrote the apps of rules by these names. */
    fun packageOf(app: String): String = when (app) {
        "TNG" -> Tng.packageName
        "SAMSUNG_WALLET" -> SamsungWallet.packageName
        else -> app
    }

    /** The card was read without asking; now the rule says where it is, which is the title. */
    fun withCard(rule: PaymentRule): PaymentRule =
        if (rule.packageName == SamsungWallet.packageName && rule.card == null) rule.copy(card = WordPlace(inTitle = true, before = "", after = "")) else rule

    /** The accounts of the eWallet and of the cards had names of their own. */
    fun moveAccounts(prefs: SharedPreferences) {
        val old = prefs.all.filter { (key, value) -> value is String && (key == TNG_KEY || key.startsWith(CARD_KEY)) }
        if (old.isEmpty()) return
        prefs.edit {
            old.forEach { (key, value) ->
                val source = if (key == TNG_KEY) PaymentSource.app(Tng) else PaymentSource.app(SamsungWallet, key.removePrefix(CARD_KEY))
                if (!prefs.contains(source.key)) putString(source.key, value as String)
                remove(key)
            }
        }
    }

    private const val TNG_KEY = "tng_account"
    private const val CARD_KEY = "card:"
}
