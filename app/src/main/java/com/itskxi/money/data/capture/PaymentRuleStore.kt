package com.itskxi.money.data.capture

import android.content.SharedPreferences
import androidx.core.content.edit
import com.itskxi.money.domain.PaymentRule
import com.itskxi.money.domain.PaymentRules
import com.itskxi.money.domain.RuleOutcome
import com.itskxi.money.domain.RuleResult
import com.itskxi.money.domain.WordPlace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Remembers the owner's payment rules, beside the other settings of Auto-add payments. They stay on this phone. */
class PaymentRuleStore(private val prefs: SharedPreferences) {
    private val mutable = MutableStateFlow(read())
    val rules: StateFlow<PaymentRules> = mutable.asStateFlow()

    /** Adds [rule], or replaces the one with its id. Another rule with the same words for the same app gives way. */
    fun save(rule: PaymentRule) = write { rules ->
        val kept = rules.own.filter { it.id == rule.id || it.packageName != rule.packageName || !it.words.equals(rule.words, ignoreCase = true) }
        rules.copy(own = if (kept.any { it.id == rule.id }) kept.map { if (it.id == rule.id) rule else it } else kept + rule)
    }

    /** Puts it on top, see [PaymentRules.ranked]. */
    fun putFirst(id: String) = write { rules -> rules.copy(own = rules.own.sortedBy { it.id == id }) }

    fun delete(id: String) = write { rules -> rules.copy(own = rules.own.filter { it.id != id }) }

    /** Forgets every rule for an app. */
    fun deleteOf(packageName: String) = write { rules -> PaymentRules(rules.own.filter { it.packageName != packageName }) }

    /** Takes over the rules of a backup. */
    fun replace(rules: PaymentRules) = write { rules }

    @Synchronized
    private fun write(change: (PaymentRules) -> PaymentRules) {
        val next = change(mutable.value)
        prefs.edit { putString(KEY, toJson(next)) }
        mutable.value = next
    }

    private fun read(): PaymentRules = try {
        fromJson(prefs.getString(KEY, null) ?: "{}")
    } catch (_: JSONException) {
        PaymentRules()
    } catch (_: IllegalArgumentException) {
        PaymentRules()
    }

    companion object {
        private const val KEY = "payment_rules"

        fun toJson(rules: PaymentRules): String {
            val own = JSONArray(rules.own.map { it.outcome.toJson().put("id", it.id).put("app", it.packageName).put("words", it.words).putOpt("name", it.name?.toJson()).putOpt("card", it.card?.toJson()) })
            return JSONObject().put("own", own).toString()
        }

        /** @throws JSONException or IllegalArgumentException when these are no rules. */
        fun fromJson(text: String): PaymentRules {
            val json = JSONObject(text)
            val own = json.optJSONArray("own") ?: JSONArray()
            // Versions before 1.7.0 also had rules of their own, and wrote what was changed in them. Those are gone.
            val isOld = json.has("changed")
            val rules = (0 until own.length()).map(own::getJSONObject).map {
                PaymentRule(it.getString("id"), OldCapture.packageOf(it.getString("app")), it.getString("words"), it.toOutcome(), it.placeOrNull("name"), it.placeOrNull("card"))
            }
            // Of two that fitted, the one with more words counted.
            return PaymentRules(if (isOld) rules.map(OldCapture::withCard).sortedBy { it.words.length } else rules)
        }

        private fun RuleOutcome.toJson() = JSONObject().put("result", result.name)
            .putOpt("accountId", accountId).putOpt("toAccountId", toAccountId).putOpt("categoryId", categoryId)

        private fun JSONObject.toOutcome() =
            RuleOutcome(RuleResult.valueOf(getString("result")), textOrNull("accountId"), textOrNull("toAccountId"), textOrNull("categoryId"))

        private fun WordPlace.toJson() = JSONObject().put("title", inTitle).put("before", before).put("after", after)

        private fun JSONObject.placeOrNull(key: String) = optJSONObject(key)?.let { WordPlace(it.getBoolean("title"), it.getString("before"), it.getString("after")) }

        private fun JSONObject.textOrNull(key: String) = if (has(key)) getString(key) else null
    }
}
