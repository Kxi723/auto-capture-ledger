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

    private companion object {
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
}
