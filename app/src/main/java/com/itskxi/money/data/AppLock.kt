package com.itskxi.money.data

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether the app is locked behind the phone's fingerprint, face or PIN. It locks when it starts and
 * after [GRACE_MILLIS] in the background, so a quick look at a bank app does not lock it.
 *
 * This only decides; ui.lock.DeviceAuth asks the phone.
 *
 * @param uptimeMillis a clock that cannot be changed in the phone's settings.
 */
class AppLock(
    private val prefs: SharedPreferences,
    private val uptimeMillis: () -> Long = SystemClock::elapsedRealtime,
) {
    private val mutableEnabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))
    private val mutableLocked = MutableStateFlow(mutableEnabled.value)
    private var leftAt: Long? = null

    val enabled: StateFlow<Boolean> = mutableEnabled.asStateFlow()

    /** While true, nothing of the ledger may be shown. */
    val locked: StateFlow<Boolean> = mutableLocked.asStateFlow()

    /** Turns the lock on or off. Ask the owner to unlock first, both ways. */
    fun setEnabled(on: Boolean) {
        prefs.edit { putBoolean(KEY_ENABLED, on) }
        mutableEnabled.value = on
        if (!on) mutableLocked.value = false
    }

    /** The phone confirmed it is the owner. */
    fun unlock() {
        mutableLocked.value = false
    }

    fun onBackground() {
        leftAt = uptimeMillis()
    }

    fun onForeground() {
        val left = leftAt ?: return
        leftAt = null
        if (enabled.value && uptimeMillis() - left >= GRACE_MILLIS) mutableLocked.value = true
    }

    companion object {
        const val GRACE_MILLIS = 60_000L
        private const val FILE_NAME = "app_lock"
        private const val KEY_ENABLED = "enabled"

        fun create(context: Context) =
            AppLock(context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE))
    }
}
