package com.itskxi.money.data.capture

import android.content.SharedPreferences
import androidx.core.content.edit
import java.security.MessageDigest

/**
 * Remembers which category the owner gave to a shop, so the next payment there starts with it. The name of the shop is
 * not kept, only a fingerprint of it, and that stays on this phone.
 */
class ShopMemory(private val prefs: SharedPreferences) {
    fun categoryOf(shop: String?): String? = keyOf(shop)?.let { prefs.getString(it, null) }

    /** @param choices shops and their categories, oldest first: of several for one shop the last one counts. */
    fun learn(choices: List<Pair<String, String>>) {
        val news = choices.mapNotNull { (shop, category) -> keyOf(shop)?.let { it to category } }.toMap().filter { (key, category) -> prefs.getString(key, null) != category }
        if (news.isNotEmpty()) prefs.edit { news.forEach { (key, category) -> putString(key, category) } }
    }

    companion object {
        /** Left out of the backups that Android makes, see res/xml. */
        const val FILE_NAME = "shop_categories"

        /** The same however the name is spaced or capitalised. */
        private fun keyOf(shop: String?): String? {
            val name = shop.orEmpty().lowercase().filter { it.isLetterOrDigit() }.ifEmpty { return null }
            return MessageDigest.getInstance("SHA-256").digest("kept:$name".toByteArray()).take(16).joinToString("") { "%02x".format(it) }
        }
    }
}
