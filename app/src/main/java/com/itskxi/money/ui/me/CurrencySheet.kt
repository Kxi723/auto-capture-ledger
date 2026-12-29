package com.itskxi.money.ui.me

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.CurrencyInfo
import com.itskxi.money.domain.CurrencyPair
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyTheme

/** What cannot change any more: the main currency once there are entries, the other one while an account is in it. */
data class CurrencyLocks(val home: Boolean, val travel: Boolean)

/** Sheet to choose the main currency and the one for trips. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CurrencySheet(pair: CurrencyPair, locks: CurrencyLocks?, onHome: (String) -> Unit, onTravel: (String) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MoneyTheme.colors.bgSurface,
    ) { CurrencyContent(pair, locks, onHome, onTravel) }
}

/** @param locks null while that is looked up; nothing can be changed until then. */
@Composable
fun CurrencyContent(pair: CurrencyPair, locks: CurrencyLocks?, onHome: (String) -> Unit, onTravel: (String) -> Unit, modifier: Modifier = Modifier, choosing: Boolean? = null) {
    val colors = MoneyTheme.colors
    // True while the main currency is being chosen, false for the other one, null for neither.
    var choosingHome by rememberSaveable { mutableStateOf(choosing) }
    val info = { code: String -> requireNotNull(Currencies.of(code)) }
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val home = choosingHome
        if (home == null) {
            Text(stringResource(R.string.currencies_title), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.inkPrimary)
            Current(R.string.currencies_home, R.string.currencies_home_hint, R.string.currencies_home_locked, info(pair.home), locks?.home) { choosingHome = true }
            Current(R.string.currencies_travel, R.string.currencies_travel_hint, R.string.currencies_travel_locked, info(pair.travel), locks?.travel) { choosingHome = false }
        } else {
            Text(stringResource(if (home) R.string.currencies_home else R.string.currencies_travel), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.inkPrimary)
            Column {
                Currencies.all.filter { home || it.code != pair.home }.forEach { currency ->
                    CurrencyRow(currency, chosen = currency.code == if (home) pair.home else pair.travel) {
                        choosingHome = null
                        if (home) onHome(currency.code) else onTravel(currency.code)
                    }
                }
            }
        }
    }
}

@Composable
private fun Current(label: Int, hint: Int, lockedHint: Int, currency: CurrencyInfo, locked: Boolean?, onChange: () -> Unit) {
    val colors = MoneyTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SettingsGroup(stringResource(label)) {
            Row(
                Modifier.fillMaxWidth().clickable(enabled = locked == false, role = Role.Button, onClick = onChange).defaultMinSize(minHeight = 52.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(currency.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.inkPrimary, modifier = Modifier.weight(1f))
                Text(currency.code, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = colors.inkMuted)
                if (locked == false) Icon(MoneyIcons.ChevronDown, contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(16.dp))
            }
        }
        Text(
            stringResource(if (locked == true) lockedHint else hint),
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            color = colors.inkMuted,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun CurrencyRow(currency: CurrencyInfo, chosen: Boolean, onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    Row(
        Modifier.fillMaxWidth().semantics { selected = chosen }.clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(currency.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (chosen) colors.accentInk else colors.inkPrimary, modifier = Modifier.weight(1f))
        Text(currency.code, fontSize = 13.5.sp, color = colors.inkMuted)
        if (chosen) Icon(MoneyIcons.Check, contentDescription = null, tint = colors.accentInk, modifier = Modifier.size(16.dp))
    }
}
