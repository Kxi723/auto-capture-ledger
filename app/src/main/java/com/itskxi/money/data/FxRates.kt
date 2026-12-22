package com.itskxi.money.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.itskxi.money.domain.MYR
import com.itskxi.money.domain.parseRateMicros
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Clock
import java.time.LocalDate

/** What the app knows about Singapore dollars. */
data class FxState(
    /** Ringgit for one Singapore dollar, times 1,000,000; null until the first download. */
    val rateMicros: Long? = null,
    /** The day the rate is from (banks set no rates at weekends). */
    val rateDate: LocalDate? = null,
    /** New entries start in SGD (for trips to Singapore). */
    val singaporeMode: Boolean = false,
)

/**
 * The SGD exchange rate, downloaded once a day and remembered for when there is no network, and the
 * Singapore mode switch. The request carries nothing about the owner or the ledger.
 *
 * @param download returns the JSON of [RATE_URL]; throws when there is no network.
 */
class FxRates(
    private val prefs: SharedPreferences,
    private val clock: Clock,
    private val download: suspend () -> String = ::downloadRate,
) {
    private val mutable = MutableStateFlow(
        FxState(
            rateMicros = prefs.getLong(KEY_RATE, 0L).takeIf { it > 0 },
            rateDate = prefs.getString(KEY_RATE_DATE, null)?.let(LocalDate::parse),
            singaporeMode = prefs.getBoolean(KEY_SINGAPORE_MODE, false),
        ),
    )

    val state: StateFlow<FxState> = mutable.asStateFlow()

    fun setSingaporeMode(on: Boolean) {
        prefs.edit { putBoolean(KEY_SINGAPORE_MODE, on) }
        mutable.update { it.copy(singaporeMode = on) }
    }

    /** Downloads the rate unless that already worked today. Failing keeps the last known rate. */
    suspend fun refresh() {
        val today = LocalDate.now(clock).toString()
        if (prefs.getString(KEY_FETCHED_ON, null) == today) return
        try {
            val json = JSONObject(download())
            val rate = parseRateMicros(json.getJSONObject("rates").get(MYR).toString()) ?: return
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
        private const val KEY_SINGAPORE_MODE = "singapore_mode"

        fun create(context: Context, clock: Clock = Clock.systemDefaultZone()) =
            FxRates(context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE), clock)
    }
}

/** Free daily reference rates of the European Central Bank; no key and no account. */
private const val RATE_URL = "https://api.frankfurter.dev/v1/latest?base=SGD&symbols=MYR"
private const val TIMEOUT_MILLIS = 10_000

private suspend fun downloadRate(): String = withContext(Dispatchers.IO) {
    val connection = URL(RATE_URL).openConnection() as HttpURLConnection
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
