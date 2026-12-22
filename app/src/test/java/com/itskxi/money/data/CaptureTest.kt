package com.itskxi.money.data

import android.app.Notification
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.capture.CaptureDatabase
import com.itskxi.money.data.capture.CaptureRepository
import com.itskxi.money.data.capture.words
import com.itskxi.money.domain.PaymentApp
import com.itskxi.money.domain.looksLikeSecurityCode
import com.itskxi.money.domain.maskDigits
import com.itskxi.money.ui.capture.CaptureUi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Every message here is made up. */
@RunWith(AndroidJUnit4::class)
class CaptureTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T04:00:00Z"), ZoneOffset.ofHours(8))
    private val noon = LocalDateTime.of(2026, 12, 20, 12, 0)
    private val tng = PaymentApp.TNG.packageName
    private lateinit var db: CaptureDatabase
    private lateinit var captures: CaptureRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, CaptureDatabase::class.java).allowMainThreadQueries().build()
        captures = CaptureRepository(db, clock)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun kept() = captures.observe().first().map { it.text }

    @Test
    fun keepsOnlyPaymentApps() = runTest {
        assertTrue(captures.capture(tng, "Payment", " Paid RM 4.50 to Kopi Stall ", noon))
        assertFalse(captures.capture("com.example.chat", "Alex", "See you at 7", noon))
        assertFalse(captures.capture("$tng.fake", "Payment", "Paid RM 1", noon))
        assertFalse(captures.capture(tng, " ", "", noon))
        assertEquals(listOf("Paid RM 4.50 to Kopi Stall"), kept())
    }

    @Test
    fun neverKeepsSecurityCodes() = runTest {
        for (text in listOf("Your TAC is 123456", "123456 is your one-time password", "OTP: 9921", "您的验证码是 1234")) {
            assertTrue(text, looksLikeSecurityCode(text))
            captures.capture(tng, "TnG", text, noon)
        }
        captures.capture(tng, "Verification code", "123456", noon)
        captures.capture(tng, "Payment 77", "Paid RM 5.20. Never share your TAC.", noon)
        assertFalse(looksLikeSecurityCode("Paid RM 12.00 at Tactical Store, Pacific Mall"))
        val rows = captures.observe().first()
        assertEquals(6, rows.size)
        assertTrue(rows.all { row -> (row.title + row.text).all { !it.isDigit() || it == '9' } })
        assertTrue("Paid RM 9.99. Never share your TAC." in rows.map { it.text })
    }

    @Test
    fun repeatsAreKeptOnceButEqualPaymentsLaterCount() = runTest {
        assertTrue(captures.capture(tng, "Payment", "Paid RM 1.00", noon))
        assertFalse(captures.capture(tng, "Payment", "Paid RM 1.00", noon.plusSeconds(5)))
        assertTrue(captures.capture(tng, "Payment", "Paid RM 1.00", noon.plusMinutes(10)))
        assertEquals(2, kept().size)
    }

    @Test
    fun forgetsAfterThirtyDays() = runTest {
        captures.capture(tng, "Payment", "Old", noon.minusDays(31))
        captures.capture(tng, "Payment", "Recent", noon.minusDays(29))
        captures.deleteOld()
        assertEquals(listOf("Recent"), kept())
        captures.clear()
        assertEquals(emptyList<String>(), kept())
    }

    @Test
    fun readsTheFullestText() {
        val plain = Notification.Builder(context, "c").setContentTitle("Card").setContentText("RM 5.00 at ...").build()
        assertEquals("Card" to "RM 5.00 at ...", plain.words())
        val big = Notification.Builder(context, "c").setContentTitle("Card").setContentText("RM 5.00 at ...")
            .setStyle(Notification.BigTextStyle().bigText("RM 5.00 at Kopi Stall on 20/12/2026")).build()
        assertEquals("RM 5.00 at Kopi Stall on 20/12/2026", big.words().second)
        assertEquals("" to "", Notification.Builder(context, "c").build().words())
    }

    @Test
    fun samplesHideEveryNumber() {
        assertEquals("RM 9,999.99 on 99/99, card 9999", maskDigits("RM 1,234.50 on 20/12, card 8842"))
        val sample = CaptureUi("1", PaymentApp.HLB, "Card 8842", "RM 5.00 paid", noon).sample
        assertEquals("[HLB Connect]\nCard 9999\nRM 9.99 paid", sample)
    }
}
