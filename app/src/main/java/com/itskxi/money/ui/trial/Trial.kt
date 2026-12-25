package com.itskxi.money.ui.trial

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itskxi.money.R
import com.itskxi.money.ui.accounts.AccountsLayout
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.me.ChoiceRow
import com.itskxi.money.ui.me.SettingsGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Designs the owner is choosing between (2026-12-26). Temporary: once chosen, this package, its row in the Me
 * tab and the design that lost are deleted.
 */
class Trial(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("trial", Context.MODE_PRIVATE)
    private val mutableLayout = MutableStateFlow(prefs.getInt(KEY, 0).coerceIn(AccountsLayout.entries.indices))

    val accountsLayout: StateFlow<Int> = mutableLayout

    fun setAccountsLayout(index: Int) {
        prefs.edit { putInt(KEY, index) }
        mutableLayout.value = index
    }

    private companion object {
        const val KEY = "accounts_sliding"
    }
}

@Composable
fun TrialSection(trial: Trial) {
    val layout by trial.accountsLayout.collectAsStateWithLifecycle()
    TrialRows(layout, trial::setAccountsLayout)
}

@Composable
internal fun TrialRows(layout: Int, onLayout: (Int) -> Unit) {
    SettingsGroup(stringResource(R.string.trial_title)) {
        ChoiceRow(
            MoneyIcons.Card,
            stringResource(R.string.trial_accounts),
            listOf(stringResource(R.string.trial_accounts_wheel), stringResource(R.string.trial_accounts_fan)),
            layout,
            onLayout,
        )
    }
}
