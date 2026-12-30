package com.itskxi.money.data.health

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.backup.DriveBackup
import com.itskxi.money.data.backup.InMemoryBackupSettings
import com.itskxi.money.data.health.HealthIssue.Kind
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class HealthCheckTest {
    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T04:00:00Z"), ZoneOffset.ofHours(8))
    private val noon = LocalDateTime.of(2026, 12, 20, 12, 0)
    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE)
    private var wanted = true
    private var allowed = true
    private var listening = true
    private var missing = emptyList<String>()
    private var canShow = true
    private val shown = mutableListOf<HealthIssue>()
    private val hidden = mutableListOf<String>()
    private val backup = InMemoryBackupSettings(connected = true, last = noon.minusDays(1))

    private fun check() = HealthCheck(prefs, { wanted }, { allowed }, { listening }, { missing }, backup, clock, { canShow.also { can -> if (can) shown += it } }, { hidden += it })

    private suspend fun kinds() = check().check(tell = false).map { it.kind }

    @Test
    fun noticesWhatStoppedAddingPayments() = runTest {
        assertEquals(emptyList<Kind>(), kinds())
        missing = listOf("Sample Bank")
        assertEquals(listOf(HealthIssue(Kind.Unrecognised, "Sample Bank")), check().check(tell = false))
        listening = false
        assertEquals(listOf(Kind.NotListening), kinds())
        allowed = false
        assertEquals(listOf(Kind.AccessOff), kinds())
        // Somebody who never used it hears nothing.
        wanted = false
        assertEquals(emptyList<Kind>(), kinds())
    }

    @Test
    fun noticesABackupThatStopped() = runTest {
        // Once without a network is no reason to worry, for days it is.
        backup.recordError("timeout")
        assertEquals(emptyList<Kind>(), kinds())
        backup.recordSuccess(noon.minusDays(3))
        assertEquals(emptyList<Kind>(), kinds())
        backup.recordSuccess(noon.minusDays(3).minusMinutes(1))
        assertEquals(listOf(Kind.BackupLate), kinds())
        backup.recordError(DriveBackup.RECONNECT_MESSAGE)
        assertEquals(listOf(Kind.BackupReconnect), kinds())
        backup.setAutoBackup(false)
        assertEquals(emptyList<Kind>(), kinds())
        backup.setAutoBackup(true)
        backup.setDriveConnected(false)
        assertEquals(emptyList<Kind>(), kinds())
    }

    @Test
    fun tellsOnceUntilItIsSolvedAndComesBack() = runTest {
        allowed = false
        // Seen in the app is not told, and neither is what could not be shown.
        check().check(tell = false)
        canShow = false
        check().check(tell = true)
        assertEquals(0, shown.size)
        canShow = true
        repeat(3) { check().check(tell = true) }
        assertEquals(listOf(Kind.AccessOff), shown.map { it.kind })
        allowed = true
        check().check(tell = false)
        assertEquals(listOf("AccessOff:"), hidden)
        allowed = false
        check().check(tell = true)
        assertEquals(2, shown.size)
    }

    @Test
    fun aStoppedListenerStaysOnThePageUntilItWasSeen() = runTest {
        listening = false
        check().check(tell = true)
        // Opening the app starts it again, but Android will stop it again too.
        listening = true
        assertEquals(listOf(Kind.NotListening), kinds())
        val health = check()
        health.check(tell = false)
        health.seen(HealthIssue(Kind.NotListening))
        assertEquals(emptyList<HealthIssue>(), health.issues.value)
        assertEquals(emptyList<Kind>(), kinds())
        // In the background it is what it is.
        listening = false
        check().check(tell = true)
        listening = true
        assertEquals(emptyList<HealthIssue>(), check().check(tell = true))
        assertEquals(2, shown.size)
    }

    @Test
    fun anAppIsNotToldTwiceBecauseNothingWasHeardMeanwhile() = runTest {
        missing = listOf("Sample Bank")
        check().check(tell = true)
        allowed = false
        check().check(tell = true)
        allowed = true
        check().check(tell = true)
        assertEquals(listOf(Kind.Unrecognised, Kind.AccessOff), shown.map { it.kind })
        assertEquals(listOf("AccessOff:"), hidden)
    }

    @Test
    fun aBackupThatNeverWorkedIsNoticedToo() = runTest {
        val never = InMemoryBackupSettings(connected = true)
        fun at(days: Long) = HealthCheck(prefs, { false }, { true }, { true }, { emptyList() }, never, Clock.offset(clock, java.time.Duration.ofDays(days)), { true }, {})
        // Nothing in the app yet.
        assertEquals(emptyList<HealthIssue>(), at(9).check(tell = false))
        never.recordError("timeout")
        assertEquals(emptyList<HealthIssue>(), at(9).check(tell = false))
        assertEquals(listOf(HealthIssue(Kind.BackupLate)), at(13).check(tell = false))
    }

    @Test
    fun asksForThePermissionOnce() {
        assertTrue(check().askOnce())
        assertFalse(check().askOnce())
    }
}
