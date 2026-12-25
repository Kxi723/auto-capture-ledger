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
import com.itskxi.money.ui.me.RowDivider
import com.itskxi.money.ui.me.SettingsGroup
import com.itskxi.money.ui.theme.transition.DealTransition
import com.itskxi.money.ui.theme.transition.HorizonTransition
import com.itskxi.money.ui.theme.transition.RippleTransition
import com.itskxi.money.ui.theme.transition.ThemeTransition
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Designs the owner is choosing between (2026-12-26). Temporary: once chosen, this package, its row in the Me
 * tab and the designs that lost are deleted.
 */
class Trial(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("trial", Context.MODE_PRIVATE)
    private val mutableTransition = MutableStateFlow(prefs.getInt("transition", 0).coerceIn(Transitions.indices))
    private val mutableLayout = MutableStateFlow(prefs.getInt("accounts", 0).coerceIn(AccountsLayout.entries.indices))

    val transition: StateFlow<Int> = mutableTransition
    val accountsLayout: StateFlow<Int> = mutableLayout

    fun setTransition(index: Int) {
        prefs.edit { putInt("transition", index) }
        mutableTransition.value = index
    }

    fun setAccountsLayout(index: Int) {
        prefs.edit { putInt("accounts", index) }
        mutableLayout.value = index
    }

    companion object {
        val Transitions: List<ThemeTransition> = listOf(RippleTransition, HorizonTransition, DealTransition)
    }
}

@Composable
fun TrialSection(trial: Trial) {
    val transition by trial.transition.collectAsStateWithLifecycle()
    val layout by trial.accountsLayout.collectAsStateWithLifecycle()
    TrialRows(transition, layout, trial::setTransition, trial::setAccountsLayout)
}

@Composable
internal fun TrialRows(transition: Int, layout: Int, onTransition: (Int) -> Unit, onLayout: (Int) -> Unit) {
    SettingsGroup(stringResource(R.string.trial_title)) {
        ChoiceRow(MoneyIcons.Sparkles, stringResource(R.string.trial_transition), listOf("1", "2", "3"), transition, onTransition)
        RowDivider()
        ChoiceRow(
            MoneyIcons.Card,
            stringResource(R.string.trial_accounts),
            listOf(stringResource(R.string.trial_accounts_stack), stringResource(R.string.trial_accounts_list)),
            layout,
            onLayout,
        )
    }
}
