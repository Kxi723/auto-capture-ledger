package com.itskxi.money.data

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

internal const val RATE_JSON = """{"amount":1.0,"base":"SGD","date":"2026-12-18","rates":{"MYR":3.2091}}"""

private fun newPrefs(): SharedPreferences = ApplicationProvider.getApplicationContext<Context>()
    .getSharedPreferences("fx-${UUID.randomUUID()}", Context.MODE_PRIVATE)

/** Rates that never touch the network; empty until refreshed. */
internal fun testFxRates(clock: Clock, json: String = RATE_JSON) = FxRates(newPrefs(), clock) { json }

@RunWith(AndroidJUnit4::class)
class FxRatesTest {
    private fun clock(day: String) = Clock.fixed(Instant.parse("${day}T04:00:00Z"), ZoneOffset.ofHours(8))

    @Test
    fun downloadsOnceADayAndRemembers() = runTest {
        val prefs = newPrefs()
        var calls = 0
        suspend fun download(): String { calls++; return RATE_JSON }
        val rates = FxRates(prefs, clock("2026-12-20"), ::download)
        assertNull(rates.state.value.rateMicros)
        rates.refresh()
        rates.refresh()
        assertEquals(1, calls)
        assertEquals(FxState(3_209_100, LocalDate.of(2026, 12, 18)), rates.state.value)

        val nextDay = FxRates(prefs, clock("2026-12-21"), ::download)
        assertEquals(3_209_100L, nextDay.state.value.rateMicros)
        nextDay.refresh()
        assertEquals(2, calls)
    }

    @Test
    fun keepsTheLastRateWhenTheDownloadFails() = runTest {
        val prefs = newPrefs()
        FxRates(prefs, clock("2026-12-20")) { RATE_JSON }.refresh()
        for (bad in listOf("{}", "<html>", RATE_JSON.replace("3.2091", "0.0001"))) {
            val rates = FxRates(prefs, clock("2026-12-21")) { bad }
            rates.refresh()
            assertEquals(3_209_100L, rates.state.value.rateMicros)
        }
        val offline = FxRates(prefs, clock("2026-12-21")) { throw IOException("offline") }
        offline.refresh()
        assertEquals(3_209_100L, offline.state.value.rateMicros)
    }

    @Test
    fun singaporeModeIsRemembered() {
        val prefs = newPrefs()
        FxRates(prefs, clock("2026-12-20")) { RATE_JSON }.setSingaporeMode(true)
        assertTrue(FxRates(prefs, clock("2026-12-20")) { RATE_JSON }.state.value.singaporeMode)
    }
}
