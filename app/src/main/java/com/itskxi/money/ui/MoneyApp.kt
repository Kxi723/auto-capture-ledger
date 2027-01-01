package com.itskxi.money.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itskxi.money.MoneyApplication
import com.itskxi.money.R
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.accounts.AccountsRoute
import com.itskxi.money.ui.add.AddEntryRoute
import com.itskxi.money.ui.budgets.BudgetsRoute
import com.itskxi.money.ui.capture.CaptureRoute
import com.itskxi.money.ui.capture.ConfirmCategoryRoute
import com.itskxi.money.ui.capture.EntryRequest
import com.itskxi.money.ui.categories.CategoriesRoute
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.ious.IousRoute
import com.itskxi.money.ui.ledger.LedgerCategoryRequest
import com.itskxi.money.ui.ledger.LedgerRoute
import com.itskxi.money.ui.me.BackupRoute
import com.itskxi.money.ui.me.ImportRoute
import com.itskxi.money.ui.me.MeRoute
import com.itskxi.money.ui.recurring.RecurringRoute
import com.itskxi.money.ui.stats.StatsRoute
import com.itskxi.money.ui.theme.Backdrop
import com.itskxi.money.ui.theme.LocalBarRoom
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.backdrop
import com.itskxi.money.ui.theme.glass
import com.itskxi.money.ui.theme.rememberBackdrop
import com.itskxi.money.ui.theme.softShadow
import kotlinx.coroutines.launch

/** The four bottom-navigation destinations (docs/DESIGN.md, section 4). */
enum class MainTab(@StringRes val label: Int) {
    Ledger(R.string.tab_ledger),
    Stats(R.string.tab_stats),
    Accounts(R.string.tab_accounts),
    /** Named Settings on the screen. */
    Me(R.string.tab_me),
    ;

    val icon: ImageVector
        get() = when (this) {
            Ledger -> MoneyIcons.NavLedger
            Stats -> MoneyIcons.NavStats
            Accounts -> MoneyIcons.Card
            Me -> MoneyIcons.Settings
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

    val backdrop = rememberBackdrop()
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MoneyTheme.colors.bgCanvas,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                MoneyBottomBar(
                    selected = tab,
                    attention = issues.isNotEmpty(),
                    backdrop = backdrop,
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
            // The pages with a list of their own run on below the floating bar; the others end above it.
            val open = Modifier.padding(top = padding.calculateTopPadding())
            CompositionLocalProvider(LocalBarRoom provides padding.calculateBottomPadding()) { Box(Modifier.fillMaxSize().backdrop(backdrop)) { when (tab) {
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
                    modifier = open,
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
                        modifier = open,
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
                        null -> MeRoute(onOpenPage = { mePage = it }, onMessage = showMessage, modifier = open.consumeWindowInsets(padding))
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
                        modifier = open,
                    )
                }
            } } }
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

/**
 * The bottom bar, a small piece of glass floating over the page: Ledger · Stats · ＋ · Accounts · Settings, as icons only.
 *
 * @param backdrop the page below, which shows through; null for none.
 * @param attention something on the Me tab needs the owner.
 */
@Composable
internal fun MoneyBottomBar(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    attention: Boolean = false,
) {
    val colors = MoneyTheme.colors
    val slot = (MoneySize.NavBarWidth - BarInset * 2) / BAR_SLOTS
    val at by animateFloatAsState(selected.slot.toFloat(), spring(dampingRatio = 0.78f, stiffness = 420f), label = "marker")
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(top = MoneySize.NavBarGap, bottom = MoneySize.NavBarGap), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(MoneySize.NavBarWidth, MoneySize.NavBarHeight)
                .softShadow(CircleShape)
                .glass(backdrop, colors.barGlass, CircleShape)
                // Between the icons too, so that a finger that just misses one does not reach the page below.
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(horizontal = BarInset),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .graphicsLayer { translationX = (slot * at + (slot - MoneySize.NavMarker) / 2).toPx() }
                    .size(MoneySize.NavMarker)
                    .background(colors.accentBright.copy(alpha = if (colors.isDark) 0.28f else 0.24f), CircleShape),
            )
            Row(Modifier.fillMaxSize().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                NavItem(MainTab.Ledger, selected, onSelect, Modifier.width(slot))
                NavItem(MainTab.Stats, selected, onSelect, Modifier.width(slot))
                AddButton(onAdd, Modifier.width(slot))
                NavItem(MainTab.Accounts, selected, onSelect, Modifier.width(slot))
                NavItem(MainTab.Me, selected, onSelect, Modifier.width(slot), attention)
            }
        }
    }
}

private val BarInset = 8.dp
private const val BAR_SLOTS = 5

/** The gear fills its square more than the other icons do. */
private val GearSize = MoneySize.NavIcon * 0.88f

/** Place in the bar; the third belongs to adding an entry. */
private val MainTab.slot: Int get() = if (ordinal < 2) ordinal else ordinal + 1

@Composable
private fun NavItem(tab: MainTab, selected: MainTab, onSelect: (MainTab) -> Unit, modifier: Modifier, attention: Boolean = false) {
    val colors = MoneyTheme.colors
    val active = tab == selected
    val name = stringResource(tab.label)
    Box(
        modifier
            .fillMaxHeight()
            .semantics { contentDescription = name }
            .selectable(active, remember { MutableInteractionSource() }, ripple(bounded = false, radius = MoneySize.NavMarker / 2), role = Role.Tab) { onSelect(tab) },
        contentAlignment = Alignment.Center,
    ) {
        Box {
            Icon(tab.icon, contentDescription = null, tint = if (active) colors.accentInk else colors.inkSecondary, modifier = Modifier.size(if (tab == MainTab.Me) GearSize else MoneySize.NavIcon))
            if (attention) {
                val label = stringResource(R.string.health_attention_cd)
                Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-1).dp).size(8.dp).background(colors.danger, CircleShape).semantics { contentDescription = label })
            }
        }
    }
}

@Composable
private fun AddButton(onAdd: () -> Unit, modifier: Modifier) {
    val colors = MoneyTheme.colors
    val label = stringResource(R.string.action_add)
    Box(
        modifier.fillMaxHeight().clickable(remember { MutableInteractionSource() }, ripple(bounded = false, radius = MoneySize.NavMarker / 2), role = Role.Button, onClick = onAdd),
        contentAlignment = Alignment.Center,
    ) {
        PlusSign(if (colors.isDark) colors.accentBright else colors.accent, label)
    }
}

/** Bolder than the other icons, because it has no circle around it. */
@Composable
private fun PlusSign(color: Color, label: String) {
    Canvas(Modifier.size(28.dp).semantics { contentDescription = label }) {
        val arm = size.minDimension * 0.34f
        val width = 3.dp.toPx()
        drawLine(color, center - Offset(arm, 0f), center + Offset(arm, 0f), width, StrokeCap.Round)
        drawLine(color, center - Offset(0f, arm), center + Offset(0f, arm), width, StrokeCap.Round)
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun MoneyAppPreview() {
    MoneyTheme { MoneyApp() }
}
