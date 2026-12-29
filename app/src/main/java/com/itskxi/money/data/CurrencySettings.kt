package com.itskxi.money.data

import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.room.withTransaction
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.CurrencyPair
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Remembers the main currency and the one for trips, and puts them into [Currencies].
 *
 * @param isUpdate whether this phone had an older version. Those knew only ringgit and Singapore dollars.
 * @param region the currency of the place the phone is set to, a first guess for a new phone.
 * @param onChange the rate of the old pair is worth nothing any more.
 */
class CurrencySettings(
    private val prefs: SharedPreferences,
    private val database: MoneyDatabase,
    isUpdate: Boolean = true,
    region: String? = null,
    private val onChange: () -> Unit = {},
) {
    private val mutableChanges = MutableStateFlow(0)

    /** Counts the changes since the app started; every screen has to be drawn again after one. */
    val changes: StateFlow<Int> = mutableChanges.asStateFlow()

    init {
        val known = try {
            CurrencyPair(prefs.getString(HOME, null).orEmpty(), prefs.getString(TRAVEL, null).orEmpty())
        } catch (_: IllegalArgumentException) {
            null
        }
        val pair = known ?: if (isUpdate) Currencies.Usual else Currencies.usualFor(region)
        if (known == null) write(pair)
        Currencies.use(pair)
    }

    /** Old amounts would mean something else in another main currency, so it stays once there is an entry. */
    suspend fun canChangeHome(): Boolean = !database.transactionDao().hasAny()

    /** Entries keep the rate they were made with, but the balance of an account needs today's. */
    suspend fun canChangeTravel(): Boolean = !database.accountDao().hasCurrency(Currencies.travel)

    /** Makes [code] the main currency, also of the accounts in the old one. @return false when it cannot change any more. */
    suspend fun setHome(code: String): Boolean {
        val old = Currencies.pair
        if (code == old.home) return true
        val pair = CurrencyPair(code, if (old.travel == code) old.home else old.travel)
        return database.withTransaction {
            if (!canChangeHome()) return@withTransaction false
            database.accountDao().changeCurrency(old.home, code)
            true
        }.also { if (it) change(pair) }
    }

    /** @return false while an account is in the old one. */
    suspend fun setTravel(code: String): Boolean {
        val old = Currencies.pair
        if (code == old.travel) return true
        if (code == old.home || !canChangeTravel()) return false
        change(old.copy(travel = code))
        return true
    }

    /** Takes over the currencies of a backup, together with its entries. */
    fun change(pair: CurrencyPair) {
        if (pair == Currencies.pair) return
        write(pair)
        Currencies.use(pair)
        onChange()
        mutableChanges.value += 1
    }

    private fun write(pair: CurrencyPair) = prefs.edit(commit = true) { putString(HOME, pair.home).putString(TRAVEL, pair.travel) }

    companion object {
        const val FILE_NAME = "currencies"
        private const val HOME = "home"
        private const val TRAVEL = "travel"
    }
}
