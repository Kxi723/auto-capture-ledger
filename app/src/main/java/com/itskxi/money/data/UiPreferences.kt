package com.itskxi.money.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Small display settings that live outside the ledger database. */
interface UiPreferences {
    /** True when every amount in the app is shown as "RM ***" (the eye button on Accounts). */
    val hideAmounts: StateFlow<Boolean>

    fun setHideAmounts(hide: Boolean)

    /** True once the owner has opened the ledger's pull-down calendar; its hint is not shown again. */
    val calendarHintSeen: StateFlow<Boolean>

    fun setCalendarHintSeen()

    /** False when entries that wait for confirmation are left out of balances, statistics and budgets. */
    val countPending: StateFlow<Boolean>

    fun setCountPending(count: Boolean)

    /** Name of the chosen ui.theme.ThemePalette, or null for the default. */
    val paletteName: StateFlow<String?>

    fun setPaletteName(name: String)

    /** True while the owner wants payments added by themselves: they allowed it once and did not give it up since. */
    val captureWanted: StateFlow<Boolean>

    fun setCaptureWanted(wanted: Boolean)
}

/** [UiPreferences] stored in a private SharedPreferences file, so they survive restarts. */
class SharedPrefsUiPreferences(context: Context) : UiPreferences {
    private val prefs = context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
    private val hide = MutableStateFlow(prefs.getBoolean(KEY_HIDE_AMOUNTS, false))

    override val hideAmounts: StateFlow<Boolean> = hide.asStateFlow()

    override fun setHideAmounts(hide: Boolean) {
        prefs.edit { putBoolean(KEY_HIDE_AMOUNTS, hide) }
        this.hide.value = hide
    }

    private val hintSeen = MutableStateFlow(prefs.getBoolean(KEY_CALENDAR_HINT_SEEN, false))

    override val calendarHintSeen: StateFlow<Boolean> = hintSeen.asStateFlow()

    override fun setCalendarHintSeen() {
        if (hintSeen.value) return
        prefs.edit { putBoolean(KEY_CALENDAR_HINT_SEEN, true) }
        hintSeen.value = true
    }

    private val pending = MutableStateFlow(prefs.getBoolean(KEY_COUNT_PENDING, true))

    override val countPending: StateFlow<Boolean> = pending.asStateFlow()

    override fun setCountPending(count: Boolean) {
        prefs.edit { putBoolean(KEY_COUNT_PENDING, count) }
        pending.value = count
    }

    private val palette = MutableStateFlow(prefs.getString(KEY_PALETTE, null))

    override val paletteName: StateFlow<String?> = palette.asStateFlow()

    override fun setPaletteName(name: String) {
        prefs.edit { putString(KEY_PALETTE, name) }
        palette.value = name
    }

    private val capture = MutableStateFlow(prefs.getBoolean(KEY_CAPTURE_WANTED, false))

    override val captureWanted: StateFlow<Boolean> = capture.asStateFlow()

    override fun setCaptureWanted(wanted: Boolean) {
        if (capture.value == wanted) return
        prefs.edit { putBoolean(KEY_CAPTURE_WANTED, wanted) }
        capture.value = wanted
    }

    private companion object {
        const val KEY_COUNT_PENDING = "count_pending"
        const val KEY_PALETTE = "palette"
        const val KEY_CAPTURE_WANTED = "capture_wanted"
        const val KEY_CALENDAR_HINT_SEEN = "calendar_hint_seen"
        const val FILE_NAME = "ui_preferences"
        const val KEY_HIDE_AMOUNTS = "hide_amounts"
    }
}

/** [UiPreferences] kept in memory only; for tests and previews. */
class InMemoryUiPreferences(hideAmounts: Boolean = false) : UiPreferences {
    private val hide = MutableStateFlow(hideAmounts)

    override val hideAmounts: StateFlow<Boolean> = hide.asStateFlow()

    override fun setHideAmounts(hide: Boolean) {
        this.hide.value = hide
    }

    private val hintSeen = MutableStateFlow(false)

    override val calendarHintSeen: StateFlow<Boolean> = hintSeen.asStateFlow()

    override fun setCalendarHintSeen() {
        hintSeen.value = true
    }

    private val pending = MutableStateFlow(true)

    override val countPending: StateFlow<Boolean> = pending.asStateFlow()

    override fun setCountPending(count: Boolean) {
        pending.value = count
    }

    private val palette = MutableStateFlow<String?>(null)

    override val paletteName: StateFlow<String?> = palette.asStateFlow()

    override fun setPaletteName(name: String) {
        palette.value = name
    }

    private val capture = MutableStateFlow(false)

    override val captureWanted: StateFlow<Boolean> = capture.asStateFlow()

    override fun setCaptureWanted(wanted: Boolean) {
        capture.value = wanted
    }
}
