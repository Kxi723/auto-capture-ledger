package com.itskxi.money.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.parseRateMicros
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.HttpURLConnection
import java.net.URL
import java.time.Clock
import java.time.LocalDate

/** What the app knows about the currency for trips. */
data class FxState(
    /** Main currency for one of the other, times 1,000,000; null until the first download. */
    val rateMicros: Long? = null,
    /** The day the rate is from (banks set no rates at weekends). */
    val rateDate: LocalDate? = null,
    /** New entries start in the other currency. */
    val travelMode: Boolean = false,
)

/**
 * The exchange rate of the currency for trips, downloaded once a day and remembered for when there is no network, and the
 * switch to use that currency. The request carries nothing about the owner or the ledger.
 *
 * @param download returns the JSON of an address; throws when there is no network.
 */
class FxRates(
    private val prefs: SharedPreferences,
    private val clock: Clock,
    private val download: suspend (url: String) -> String = ::downloadRate,
) {
    private val mutable = MutableStateFlow(
        FxState(
            rateMicros = prefs.getLong(KEY_RATE, 0L).takeIf { it > 0 },
            rateDate = prefs.getString(KEY_RATE_DATE, null)?.let(LocalDate::parse),
            travelMode = prefs.getBoolean(KEY_TRAVEL_MODE, false),
        ),
    )

    val state: StateFlow<FxState> = mutable.asStateFlow()

    fun setTravelMode(on: Boolean) {
        prefs.edit { putBoolean(KEY_TRAVEL_MODE, on) }
        mutable.update { it.copy(travelMode = on) }
    }

    /** The currencies changed, so the rate is that of others. */
    fun forget() {
        prefs.edit { remove(KEY_RATE).remove(KEY_RATE_DATE).remove(KEY_FETCHED_ON) }
        mutable.update { FxState(travelMode = it.travelMode) }
    }

    /** Downloads the rate unless that already worked today. Failing keeps the last known rate. */
    suspend fun refresh() {
        val today = LocalDate.now(clock).toString()
        if (prefs.getString(KEY_FETCHED_ON, null) == today) return
        try {
            val pair = Currencies.pair
            val json = JSONObject(download(rateUrl(pair.travel, pair.home)))
            val direct = BigDecimal(json.getJSONObject("rates").get(pair.home).toString())
            val rate = if (direct < SMALL && pair != Currencies.Usual) {
                // Too few decimals are left of a small rate, so ask the other way round.
                val turned = BigDecimal(JSONObject(download(rateUrl(pair.home, pair.travel))).getJSONObject("rates").get(pair.travel).toString())
                BigDecimal(1_000_000).divide(turned, 0, RoundingMode.HALF_UP).toLong().takeIf { it > 0 } ?: return
            } else {
                parseRateMicros(direct.setScale(minOf(direct.scale(), 6), RoundingMode.HALF_UP).toPlainString(), pair) ?: return
            }
            // They were changed while it was on its way.
            if (pair != Currencies.pair) return
            val date = LocalDate.parse(json.getString("date"))
            prefs.edit {
                putLong(KEY_RATE, rate)
                putString(KEY_RATE_DATE, date.toString())
                putString(KEY_FETCHED_ON, today)
            }
            mutable.update { it.copy(rateMicros = rate, rateDate = date) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // No network or an unexpected answer: try again the next time the app is opened.
        }
    }

    companion object {
        private const val FILE_NAME = "fx_rates"
        private const val KEY_RATE = "rate_micros"
        private const val KEY_RATE_DATE = "rate_date"
        private const val KEY_FETCHED_ON = "fetched_on"
        /** Named when the only trips were to Singapore. */
        private const val KEY_TRAVEL_MODE = "singapore_mode"

        fun create(context: Context, clock: Clock = Clock.systemDefaultZone()) =
            FxRates(context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE), clock)
    }
}

/** Free daily reference rates of the European Central Bank; no key and no account. */
private fun rateUrl(base: String, symbol: String) = "https://api.frankfurter.dev/v1/latest?base=$base&symbols=$symbol"
private val SMALL = BigDecimal("0.1")
private const val TIMEOUT_MILLIS = 10_000

private suspend fun downloadRate(url: String): String = withContext(Dispatchers.IO) {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = TIMEOUT_MILLIS
        connection.readTimeout = TIMEOUT_MILLIS
        // The default would name the phone model.
        connection.setRequestProperty("User-Agent", "Android")
        connection.inputStream.use { it.readBytes().decodeToString() }
    } finally {
        connection.disconnect()
    }
}
