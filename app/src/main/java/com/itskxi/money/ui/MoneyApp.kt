package com.itskxi.money.ui

import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.itskxi.money.R
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.accounts.AccountsRoute
import com.itskxi.money.ui.add.AddEntryRoute
import com.itskxi.money.ui.budgets.BudgetsRoute
import com.itskxi.money.ui.capture.CaptureRoute
import com.itskxi.money.ui.categories.CategoriesRoute
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.ious.IousRoute
import com.itskxi.money.ui.ledger.LedgerCategoryRequest
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itskxi.money.MoneyApplication
import com.itskxi.money.ui.capture.ConfirmCategoryRoute
import com.itskxi.money.ui.capture.EntryRequest
import com.itskxi.money.ui.ledger.LedgerRoute
import com.itskxi.money.ui.me.BackupRoute
import com.itskxi.money.ui.me.ImportRoute
import com.itskxi.money.ui.me.MeRoute
import com.itskxi.money.ui.recurring.RecurringRoute
import com.itskxi.money.ui.stats.StatsRoute
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import kotlinx.coroutines.launch

/** The four bottom-navigation destinations (docs/DESIGN.md, section 4). */
enum class MainTab(@StringRes val label: Int) {
    Ledger(R.string.tab_ledger),
    Stats(R.string.tab_stats),
    Accounts(R.string.tab_accounts),
    Me(R.string.tab_me),
    ;

    val icon: ImageVector
        get() = when (this) {
            Ledger -> MoneyIcons.NavLedger
            Stats -> MoneyIcons.NavStats
            Accounts -> MoneyIcons.Card
            Me -> MoneyIcons.NavUser
        }
}

/** Screens opened from the Me tab. */
enum class MePage { Recurring, Categories, Budgets, Captures, Backup, Import }

/**
 * App shell: the bottom navigation and one screen per tab.
 *
 * @param initialTab tab shown first; tests use it to capture each screen.
 * @param quickAdd kind of entry to open the add sheet for right away, or null.
 * @param entryRequest entry to edit or to choose a category for, because of the notification of a payment.
 * @param openMe show the first page of the Me tab, because of a notice that was tapped.
 * @param onQuickAddOpened called once that sheet is open, so it does not open again.
 */
@Composable
fun MoneyApp(initialTab: MainTab = MainTab.Ledger, quickAdd: TransactionType? = null, onQuickAddOpened: () -> Unit = {}, openMe: Boolean = false, onMeOpened: () -> Unit = {}, entryRequest: EntryRequest? = null, onEntryRequestOpened: () -> Unit = {}) {
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val undoLabel = stringResource(R.string.action_undo)
    val showMessage: (String) -> Unit = { text -> scope.launch { snackbar.showSnackbar(text) } }
    val showUndo: (String, () -> Unit) -> Unit = { text, undo ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(text, actionLabel = undoLabel, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) undo()
        }
    }
    // Non-null while the add sheet is open; a new number each time so the form starts clean.
    var addSession by rememberSaveable { mutableStateOf<Int?>(null) }
    var addCount by rememberSaveable { mutableIntStateOf(0) }
    // Entry being edited in the add sheet, or null when adding a new one.
    var editEntryId by rememberSaveable { mutableStateOf<String?>(null) }
    var addType by rememberSaveable { mutableStateOf(TransactionType.EXPENSE) }
    // Account a new entry starts with: the one whose ledger is open, or those of a transfer started by dropping one card on another.
    var addFromId by rememberSaveable { mutableStateOf<String?>(null) }
    var addToId by rememberSaveable { mutableStateOf<String?>(null) }
    // Account chosen by tapping its card on the Accounts tab; the Ledger shows only its entries.
    var ledgerAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    // Entries chosen on the Stats tab; the Ledger shows only those. Not kept when Android closes the app.
    var ledgerCategory by remember { mutableStateOf<LedgerCategoryRequest?>(null) }
    var ledgerVisits by rememberSaveable { mutableIntStateOf(0) }
    // That ledger was opened from this tab and nothing else was visited since: Back returns there.
    var ledgerFrom by rememberSaveable { mutableStateOf<MainTab?>(null) }
    // Remembers which card was open while the Accounts tab is away, and where Stats was scrolled to.
    val pages = rememberSaveableStateHolder()
    // The screen standing in for the Me page, and whether the IOUs screen stands in for the cards.
    var mePage by rememberSaveable { mutableStateOf<MePage?>(null) }
    var iousOpen by rememberSaveable { mutableStateOf(false) }
    var statsBudgetsOpen by rememberSaveable { mutableStateOf(false) }
    val openAddSheet: (String?, TransactionType) -> Unit = { entryId, type ->
        editEntryId = entryId
        addType = type
        addFromId = null
        addToId = null
        addCount += 1
        addSession = addCount
    }
    LaunchedEffect(quickAdd) {
        if (quickAdd != null) {
            // A sheet that is open already keeps what was typed.
            if (addSession == null) openAddSheet(null, quickAdd)
            onQuickAddOpened()
        }
    }

    var categoryOf by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(entryRequest) {
        if (entryRequest != null) {
            when (entryRequest.kind) {
                EntryRequest.Kind.ChooseCategory -> categoryOf = entryRequest.entryId
                // A sheet that is open already keeps what was typed.
                EntryRequest.Kind.Edit -> if (addSession == null) {
                    categoryOf = null
                    openAddSheet(entryRequest.entryId, TransactionType.EXPENSE)
                }
            }
            onEntryRequestOpened()
        }
    }
    LaunchedEffect(openMe) {
        if (openMe) {
            tab = MainTab.Me
            mePage = null
            onMeOpened()
        }
    }
    val container = (LocalContext.current.applicationContext as MoneyApplication).container
    val issues by container.health.issues.collectAsStateWithLifecycle()

    // Before the pages, so whatever is open on them closes first.
    BackHandler(enabled = tab == MainTab.Ledger && ledgerFrom != null) {
        tab = ledgerFrom ?: MainTab.Ledger
        ledgerFrom = null
        ledgerAccountId = null
        ledgerCategory = null
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MoneyTheme.colors.bgCanvas,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                MoneyBottomBar(
                    selected = tab,
                    attention = issues.isNotEmpty(),
                    onSelect = {
                        // Tapping the same tab again goes back to its first page.
                        if (it == MainTab.Me && tab == it) mePage = null
                        if (it == MainTab.Accounts && tab == it) iousOpen = false
                        if (it == MainTab.Stats && tab == it) statsBudgetsOpen = false
                        ledgerFrom = null
                        // Going elsewhere by hand ends the look at one category.
                        ledgerCategory = null
                        tab = it
                    },
                    onAdd = {
                        openAddSheet(null, TransactionType.EXPENSE)
                        if (tab == MainTab.Ledger) addFromId = ledgerAccountId
                    },
                )
            },
        ) { padding ->
            when (tab) {
                MainTab.Ledger -> LedgerRoute(
                    accountFilterId = ledgerAccountId,
                    onClearAccountFilter = {
                        ledgerAccountId = null
                        ledgerFrom = null
                    },
                    category = ledgerCategory,
                    onClearCategory = {
                        ledgerCategory = null
                        ledgerFrom = null
                    },
                    onEdit = { entryId -> openAddSheet(entryId, TransactionType.EXPENSE) },
                    onMessage = showMessage,
                    onUndoMessage = showUndo,
                    modifier = Modifier.padding(padding),
                )
                MainTab.Accounts -> if (iousOpen) {
                    IousRoute(
                        onClose = { iousOpen = false },
                        onMessage = showMessage,
                        onUndoMessage = showUndo,
                        modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                    )
                } else pages.SaveableStateProvider(MainTab.Accounts) {
                    AccountsRoute(
                        onOpenAccount = { accountId ->
                            ledgerAccountId = accountId
                            ledgerCategory = null
                            ledgerFrom = MainTab.Accounts
                            tab = MainTab.Ledger
                        },
                        onOpenIous = { iousOpen = true },
                        onTransfer = { from, to ->
                            openAddSheet(null, TransactionType.TRANSFER)
                            addFromId = from
                            addToId = to
                        },
                        onMessage = showMessage,
                        modifier = Modifier.padding(padding),
                    )
                }
                MainTab.Me -> {
                    // Consumed, so keyboard padding does not count the bottom bar twice.
                    val content = Modifier.padding(padding).consumeWindowInsets(padding)
                    when (mePage) {
                        MePage.Recurring -> RecurringRoute(
                            onClose = { mePage = null },
                            onMessage = showMessage,
                            onUndoMessage = showUndo,
                            modifier = content,
                        )
                        MePage.Categories -> CategoriesRoute(
                            onClose = { mePage = null },
                            onMessage = showMessage,
                            onUndoMessage = showUndo,
                            modifier = content,
                        )
                        MePage.Budgets -> BudgetsRoute(onClose = { mePage = null }, onMessage = showMessage, modifier = content)
                        MePage.Captures -> CaptureRoute(onClose = { mePage = null }, onMessage = showMessage, modifier = content)
                        MePage.Backup -> BackupRoute(onClose = { mePage = null }, onOpenImport = { mePage = MePage.Import }, onMessage = showMessage, modifier = content)
                        MePage.Import -> ImportRoute(onClose = { mePage = MePage.Backup }, onMessage = showMessage, modifier = content)
                        null -> MeRoute(onOpenPage = { mePage = it }, onMessage = showMessage, modifier = content)
                    }
                }
                MainTab.Stats -> if (statsBudgetsOpen) {
                    BudgetsRoute(
                        onClose = { statsBudgetsOpen = false },
                        onMessage = showMessage,
                        modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                    )
                } else pages.SaveableStateProvider(MainTab.Stats) {
                    StatsRoute(
                        onOpenBudgets = { statsBudgetsOpen = true },
                        onOpenEntries = { month, entries ->
                            ledgerVisits += 1
                            ledgerCategory = LedgerCategoryRequest(entries, month, ledgerVisits)
                            ledgerAccountId = null
                            ledgerFrom = MainTab.Stats
                            tab = MainTab.Ledger
                        },
                        modifier = Modifier.padding(padding),
                    )
                }
            }
        }
        // One sheet at a time; this one waits until the other is closed.
        categoryOf?.takeIf { addSession == null }?.let { ConfirmCategoryRoute(it, onClose = { categoryOf = null }, onMessage = showMessage) }
        addSession?.let { session ->
            AddEntryRoute(
                session = session,
                entryId = editEntryId,
                type = addType,
                accountId = addFromId,
                toAccountId = addToId,
                onClose = { addSession = null },
                onMessage = showMessage,
            )
        }
    }
}

/** Bottom bar: Ledger · Stats · raised ＋ · Accounts · Me. */
@Composable
fun MoneyBottomBar(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    /** Something on the Me tab needs the owner. */
    attention: Boolean = false,
) {
    val colors = MoneyTheme.colors
    Column(modifier.fillMaxWidth().background(colors.bgSurface)) {
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .height(52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavItem(MainTab.Ledger, selected, onSelect, Modifier.weight(1f))
            NavItem(MainTab.Stats, selected, onSelect, Modifier.weight(1f))
            Box(Modifier.width(MoneySize.NavFabSlot), contentAlignment = Alignment.Center) {
                AddButton(onAdd)
            }
            NavItem(MainTab.Accounts, selected, onSelect, Modifier.weight(1f))
            NavItem(MainTab.Me, selected, onSelect, Modifier.weight(1f), attention)
        }
    }
}

@Composable
private fun NavItem(tab: MainTab, selected: MainTab, onSelect: (MainTab) -> Unit, modifier: Modifier, attention: Boolean = false) {
    val colors = MoneyTheme.colors
    val active = tab == selected
    val tint = if (active) colors.accentInk else colors.inkMuted
    Column(
        modifier = modifier
            .clip(NavItemShape)
            .clickable(role = Role.Tab) { onSelect(tab) }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box {
            Icon(tab.icon, contentDescription = null, tint = tint, modifier = Modifier.size(MoneySize.NavIcon))
            if (attention) {
                val label = stringResource(R.string.health_attention_cd)
                Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-1).dp).size(8.dp).background(colors.danger, CircleShape).semantics { contentDescription = label })
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(stringResource(tab.label), style = MoneyTheme.type.navLabel, color = tint)
    }
}

@Composable
private fun AddButton(onAdd: () -> Unit) {
    val colors = MoneyTheme.colors
    val label = stringResource(R.string.action_add)
    Box(
        modifier = Modifier
            .offset(y = (-10).dp)
            .size(MoneySize.NavFab)
            .shadow(elevation = 10.dp, shape = CircleShape, ambientColor = colors.accent, spotColor = colors.accent)
            .clip(CircleShape)
            .background(colors.accent)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onAdd),
        contentAlignment = Alignment.Center,
    ) {
        Icon(MoneyIcons.Plus, contentDescription = label, tint = colors.onAccent, modifier = Modifier.size(24.dp))
    }
}

private val NavItemShape = RoundedCornerShape(12.dp)

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun MoneyAppPreview() {
    MoneyTheme { MoneyApp() }
}
