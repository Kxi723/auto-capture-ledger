package com.itskxi.money.data.capture

import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * What the owner set up for automatic payments, as one piece for a backup: the apps, the rules and the accounts of
 * apps and cards. Their own name stays on this phone, as the screen that asks for it says.
 */
class CaptureSettings(
    private val prefs: SharedPreferences,
    private val apps: CaptureApps,
    private val rules: PaymentRuleStore,
    private val accounts: CaptureAccounts,
) {
    /** Null while nothing is set up, so restoring such a backup leaves the rules of the phone alone. */
    fun save(): JSONObject? {
        if (apps.chosen.value.isEmpty() && rules.rules.value.own.isEmpty()) return null
        val choices = JSONObject()
        accounts.chosen.value.filterKeys(::isChoice).forEach { (key, id) -> choices.put(key, id) }
        return JSONObject()
            .put(APPS, JSONArray(CaptureApps.toJson(apps.chosen.value)))
            .put(RULES, JSONObject(PaymentRuleStore.toJson(rules.rules.value)))
            .put(ACCOUNTS, choices)
    }

    /**
     * Replaces everything set up on this phone, except the owner's name.
     *
     * @throws JSONException or IllegalArgumentException when [saved] cannot be read; nothing is changed then.
     */
    fun restore(saved: JSONObject) {
        val chosen = CaptureApps.fromJson(saved.getJSONArray(APPS).toString())
        val own = PaymentRuleStore.fromJson(saved.getJSONObject(RULES).toString())
        val choices = saved.getJSONObject(ACCOUNTS).let { json -> json.keys().asSequence().filter(::isChoice).associateWith(json::getString) }
        apps.replace(chosen)
        rules.replace(own)
        accounts.replace(choices, ::isChoice)
    }

    private fun isChoice(key: String) = PaymentSource.isKey(key) || key == CaptureAccounts.OWN_BANK || key == CaptureAccounts.NOTE_PAYEES || key == CaptureAccounts.ASK_AFTER

    companion object {
        private const val APPS = "apps"
        private const val RULES = "rules"
        private const val ACCOUNTS = "accounts"

        /** How many rules [saved] holds, or null when it cannot be read. */
        fun ruleCount(saved: JSONObject): Int? = try {
            PaymentRuleStore.fromJson(saved.getJSONObject(RULES).toString()).own.size
        } catch (_: JSONException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

/** Until when notifications were heard, so those that came while Android had stopped the app can be read later. */
class HeardUntil(private val prefs: SharedPreferences) {
    /** Starts at [now] on a phone that never listened: what was there before is not read. */
    fun start(now: Long) {
        if (!prefs.contains(KEY)) prefs.edit { putLong(KEY, now) }
    }

    fun missed(postedAt: Long): Boolean = postedAt > prefs.getLong(KEY, Long.MAX_VALUE)

    @Synchronized
    fun heard(postedAt: Long) {
        if (postedAt > prefs.getLong(KEY, 0)) prefs.edit { putLong(KEY, postedAt) }
    }

    private companion object {
        const val KEY = "heard_until"
    }
}
