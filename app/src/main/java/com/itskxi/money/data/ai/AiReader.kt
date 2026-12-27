package com.itskxi.money.data.ai

import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.AiChoice
import com.itskxi.money.domain.AiChoices
import com.itskxi.money.domain.AiEntry
import com.itskxi.money.domain.AiInput
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.aiPrompt
import com.itskxi.money.domain.parseAiAnswer
import kotlinx.coroutines.flow.first
import org.json.JSONException
import java.io.IOException
import java.time.Clock
import java.time.LocalDateTime

/** What came of reading a receipt or recording, or of trying a key. */
sealed interface AiResult {
    /** One or more entries, and what was said when it was a recording. */
    data class Entries(val entries: List<AiEntry>, val heard: String? = null) : AiResult

    /** It was read, but holds nothing to record. */
    data object Nothing : AiResult

    /** There is no key, or Google does not accept it. */
    data object KeyRefused : AiResult

    /** This key has no uses of the model left for now, or none at all without paying. */
    data object LimitReached : AiResult

    /** Google no longer offers the chosen model. */
    data object ModelGone : AiResult
    data object Offline : AiResult

    /** Some of it is in Singapore dollars and there is no exchange rate yet. */
    data object NoRate : AiResult
    data object Failed : AiResult
}

/** Turns receipt photos and voice recordings into entries with the owner's own Gemini key. */
class AiReader(
    private val database: MoneyDatabase,
    private val key: AiKey,
    private val model: AiModel,
    private val clock: Clock,
) {
    val isReady get() = key.isSet

    /** Sends only the photo or recording and the names of categories (and, for voice, accounts). */
    suspend fun read(input: AiInput, mimeType: String, bytes: ByteArray): AiResult {
        val secret = key.get() ?: return AiResult.KeyRefused
        val now = LocalDateTime.now(clock)
        val choices = choices()
        return guarded {
            val answer = parseAiAnswer(model.ask(secret, key.model.value, aiPrompt(input, choices, now), mimeType, bytes), choices, now)
            if (answer.entries.isEmpty()) AiResult.Nothing else AiResult.Entries(answer.entries, answer.heard)
        }
    }

    /** Tries [newKey] and keeps it unless Google refuses it. Without a network it is kept untried. */
    suspend fun setKey(newKey: String): AiResult {
        val result = guarded {
            model.models(newKey)
            AiResult.Nothing
        }
        if (result != AiResult.KeyRefused) key.set(newKey)
        return result
    }

    fun removeKey() = key.clear()

    /** What Google offers this key right now, so new models appear without a new app; null when it cannot be asked. */
    suspend fun models(): List<AiModelInfo>? {
        val secret = key.get() ?: return null
        return try {
            model.models(secret)
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        }
    }

    private suspend fun guarded(ask: suspend () -> AiResult): AiResult = try {
        ask()
    } catch (e: AiHttpException) {
        when {
            e.badKey -> AiResult.KeyRefused
            e.code == 429 -> AiResult.LimitReached
            e.code == 404 -> AiResult.ModelGone
            else -> AiResult.Failed
        }
    } catch (_: IOException) {
        AiResult.Offline
    } catch (_: JSONException) {
        AiResult.Failed
    }

    private suspend fun choices(): AiChoices {
        val categories = database.categoryDao()
        return AiChoices(
            expense = named(categories.observeByKind(CategoryKind.EXPENSE).first()),
            income = named(categories.observeByKind(CategoryKind.INCOME).first()),
            accounts = database.accountDao().observeActive().first().map { AiChoice(it.id, it.name) },
        )
    }

    /** "Food & Drinks > Meals"; subcategories of an archived category are left out. */
    private fun named(flat: List<CategoryEntity>): List<AiChoice> {
        val tops = flat.filter { it.parentId == null }.associateBy { it.id }
        return flat.mapNotNull { category ->
            if (category.parentId == null) return@mapNotNull AiChoice(category.id, category.name)
            tops[category.parentId]?.let { AiChoice(category.id, "${it.name} > ${category.name}") }
        }
    }
}
