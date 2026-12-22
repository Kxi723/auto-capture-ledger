package com.itskxi.money.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppLockTest {
    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("lock-test", Context.MODE_PRIVATE)
    private var now = 0L

    private fun lock() = AppLock(prefs) { now }

    @Test
    fun offByDefaultAndNeverLocks() {
        val lock = lock()
        assertFalse(lock.locked.value)
        lock.onBackground()
        now += 10 * AppLock.GRACE_MILLIS
        lock.onForeground()
        assertFalse(lock.locked.value)
    }

    @Test
    fun locksAtStartAndAfterAMinuteAway() {
        lock().setEnabled(true)
        val lock = lock()
        assertTrue(lock.locked.value)
        lock.onForeground()
        lock.unlock()

        lock.onBackground()
        now += AppLock.GRACE_MILLIS - 1
        lock.onForeground()
        assertFalse(lock.locked.value)

        lock.onBackground()
        now += AppLock.GRACE_MILLIS
        lock.onForeground()
        assertTrue(lock.locked.value)
    }

    @Test
    fun comingBackWhileLockedStaysLocked() {
        lock().setEnabled(true)
        val lock = lock()
        lock.onBackground()
        lock.onForeground()
        assertTrue(lock.locked.value)
    }

    @Test
    fun turningItOnDoesNotLockAtOnceAndTurningItOffUnlocks() {
        val lock = lock()
        lock.setEnabled(true)
        assertFalse(lock.locked.value)
        val next = lock()
        next.setEnabled(false)
        assertFalse(next.locked.value)
        assertFalse(lock().locked.value)
    }
}
