package com.itskxi.money.data.capture

import android.content.SharedPreferences
import androidx.core.content.edit
import com.itskxi.money.domain.BuiltInRule
import com.itskxi.money.domain.PaymentApp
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

    fun delete(id: String) = write { rules -> rules.copy(own = rules.own.filter { it.id != id }) }

    /** Forgets every rule for an app, and what was changed in the built-in ones. */
    fun deleteOf(packageName: String) = write { rules ->
        PaymentRules(
            own = rules.own.filter { it.packageName != packageName },
            changed = rules.changed.filterKeys { it.app.packageName != packageName },
            words = rules.words.filterKeys { it.app.packageName != packageName },
        )
    }

    /** Changes what a built-in rule does and the words it goes by; null puts either back as it was. */
    fun change(rule: BuiltInRule, outcome: RuleOutcome?, words: String? = null) = write { rules ->
        rules.copy(
            changed = if (outcome == null) rules.changed - rule else rules.changed + (rule to outcome),
            words = if (words == null) rules.words - rule else rules.words + (rule to words),
        )
    }

    @Synchronized
    private fun write(change: (PaymentRules) -> PaymentRules) {
        val next = change(mutable.value)
        val own = JSONArray(next.own.map { it.outcome.toJson().put("id", it.id).put("app", it.packageName).put("words", it.words).putOpt("name", it.name?.toJson()).putOpt("card", it.card?.toJson()) })
        val changed = JSONObject()
        next.changed.forEach { (rule, outcome) -> changed.put(rule.name, outcome.toJson()) }
        val words = JSONObject()
        next.words.forEach { (rule, text) -> words.put(rule.name, text) }
        prefs.edit { putString(KEY, JSONObject().put("own", own).put("changed", changed).put("words", words).toString()) }
        mutable.value = next
    }

    private fun read(): PaymentRules = try {
        val json = JSONObject(prefs.getString(KEY, null) ?: "{}")
        val own = json.optJSONArray("own") ?: JSONArray()
        val changed = json.optJSONObject("changed") ?: JSONObject()
        val words = json.optJSONObject("words") ?: JSONObject()
        PaymentRules(
            // Version 1.1.0 wrote the built-in apps by their short names.
            own = (0 until own.length()).map(own::getJSONObject).map {
                PaymentRule(it.getString("id"), it.getString("app").let { app -> PaymentApp.entries.firstOrNull { known -> known.name == app }?.packageName ?: app }, it.getString("words"), it.toOutcome(), it.placeOrNull("name"), it.placeOrNull("card"))
            },
            changed = BuiltInRule.entries.filter { changed.has(it.name) }.associateWith { changed.getJSONObject(it.name).toOutcome() },
            words = BuiltInRule.entries.filter { words.has(it.name) }.associateWith { words.getString(it.name) },
        )
    } catch (_: JSONException) {
        PaymentRules()
    } catch (_: IllegalArgumentException) {
        PaymentRules()
    }

    private fun RuleOutcome.toJson() = JSONObject().put("result", result.name)
        .putOpt("accountId", accountId).putOpt("toAccountId", toAccountId).putOpt("categoryId", categoryId)

    private fun JSONObject.toOutcome() =
        RuleOutcome(RuleResult.valueOf(getString("result")), textOrNull("accountId"), textOrNull("toAccountId"), textOrNull("categoryId"))

    private fun WordPlace.toJson() = JSONObject().put("title", inTitle).put("before", before).put("after", after)

    private fun JSONObject.placeOrNull(key: String) = optJSONObject(key)?.let { WordPlace(it.getBoolean("title"), it.getString("before"), it.getString("after")) }

    private fun JSONObject.textOrNull(key: String) = if (has(key)) getString(key) else null

    private companion object {
        const val KEY = "payment_rules"
    }
}
