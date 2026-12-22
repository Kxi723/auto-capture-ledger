package com.itskxi.money.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Small display settings that live outside the ledger database. */
interface UiPreferences {
    /** True when every amount in the app is shown as "****" (the eye button on Accounts). */
    val hideAmounts: StateFlow<Boolean>

    fun setHideAmounts(hide: Boolean)

    /** True once the owner has opened the ledger's pull-down calendar; its hint is not shown again. */
    val calendarHintSeen: StateFlow<Boolean>

    fun setCalendarHintSeen()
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

    private companion object {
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
}
