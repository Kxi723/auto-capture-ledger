package com.itskxi.money.ui.add

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.ADD_SHEET_TYPES
import com.itskxi.money.domain.AmountKeypad
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.EntryProblem
import com.itskxi.money.domain.MYR
import com.itskxi.money.domain.SGD
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.rateText
import com.itskxi.money.domain.symbolOf
import com.itskxi.money.ui.ai.AiRow
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.LightStrength
import com.itskxi.money.ui.theme.MoneyMotion
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.blueLight
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop

private val ScreenHorizontalPadding = 14.dp
private val HeaderButtonSize = 48.dp
private val CloseIconSize = 20.dp
private val TypeTabMinHeight = 34.dp
private val CurrencyPillHeight = 34.dp
private val CurrencyTouchMinSize = 44.dp
private val CurrencyIconSize = 13.dp
private val RateEditIconSize = 12.dp
private val RateRowMinHeight = 32.dp
private val MetaPillMinHeight = 38.dp
private val MetaIconSize = 14.dp
private val NoteInputHeight = 44.dp

/** The time's part of the line it shares with the note. */
private const val WHEN_SHARE = 0.42f

/** Everything on the page but the card and the keys: tabs, amount, categories, time and the gaps. */
private val AroundCardAndKeys = 322.dp

/** Makes the room under the card look like the room above it, where the amount has some of its own. */
private val BelowCard = 7.dp

/** The AI buttons with the gap above them. */
private val AiRowHeight = 50.dp
private val NoteInputCornerRadius = 12.dp
private const val TabularNumbers = "tnum"
private val RateDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

private val TimeOnlyFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

private enum class AccountPickerMode {
    Primary,
    TransferFrom,
    TransferTo,
}

/**
 * Full-screen form for recording or editing an expense, income or transfer (docs/DESIGN.md
 * section 6). Slides in from the bottom on first composition and slides out when closed via the
 * top-left close button. Stateless with respect to persistence; see [AddEntryRoute].
 *
 * @param state current form state produced by [AddEntryViewModel].
 * @param actions callbacks wired to the ViewModel and sheet dismissal.
 */
@Composable
fun AddEntryScreen(state: AddEntryUiState, actions: AddEntryActions, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime
    // How far below the note the page goes on. The page stays as it is when the phone's keyboard comes and only
    // slides up if the note would be hidden; laying it out anew for every step of the keyboard made it jump.
    var page by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var belowNote by remember { mutableIntStateOf(Int.MAX_VALUE) }
    LaunchedEffect(keyboard, density) {
        snapshotFlow { keyboard.getBottom(density) > 0 }.drop(1).collect { if (!it) focusManager.clearFocus() }
    }

    // Previews render a single frame without running transitions, so start visible there.
    val isPreview = LocalInspectionMode.current
    val visibleState = remember {
        MutableTransitionState(isPreview).apply { targetState = true }
    }
    var closing by remember { mutableStateOf(false) }

    var showProblemHint by remember { mutableStateOf(false) }
    var accountPickerMode by remember { mutableStateOf<AccountPickerMode?>(null) }
    var showDateTimePicker by remember { mutableStateOf(false) }
    var showFeeDialog by remember { mutableStateOf(false) }
    var showRateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(closing, visibleState.isIdle, visibleState.currentState) {
        if (closing && visibleState.isIdle && !visibleState.currentState) {
            actions.onClose()
        }
    }

    LaunchedEffect(state.type, state.problems) {
        showProblemHint = false
    }

    val requestClose: () -> Unit = {
        focusManager.clearFocus()
        if (!closing) {
            closing = true
            visibleState.targetState = false
        }
    }

    val problemText = firstProblemMessage(state.problems)

    AnimatedVisibility(
        visibleState = visibleState,
        enter = slideInVertically(
            animationSpec = tween(
                durationMillis = MoneyMotion.MEDIUM_MILLIS,
                easing = MoneyMotion.Standard,
            ),
            initialOffsetY = { it },
        ),
        exit = slideOutVertically(
            animationSpec = tween(
                durationMillis = MoneyMotion.MEDIUM_MILLIS,
                easing = MoneyMotion.Standard,
            ),
            targetOffsetY = { it },
        ),
        modifier = modifier.fillMaxSize(),
    ) {
        Surface(
            color = colors.bgCanvas,
            modifier = Modifier.fillMaxSize(),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize().blueLight(LightStrength.Cards)) {
                // The card is as wide as it should be, and what is left makes the keys taller; on a small phone the
                // card gives way. Worked out for spending, so that the keypad stays put when the type changes.
                val card = maxWidth * CARD_WIDTH / MoneySize.CARD_ASPECT_RATIO + CardMargin * 2
                val bars = WindowInsets.systemBars.asPaddingValues()
                val inBars = bars.calculateTopPadding() + bars.calculateBottomPadding()
                val keypadHeight = (maxHeight - inBars - AroundCardAndKeys - (if (state.aiReady && !state.isEdit) AiRowHeight else 0.dp) - card).coerceIn(KeypadMinHeight, KeypadMaxHeight)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .offset { IntOffset(0, -(keyboard.getBottom(this) - belowNote).coerceAtLeast(0)) }
                        .onGloballyPositioned { page = it }
                        .statusBarsPadding(),
                ) {
                    AddHeader(
                        selectedType = state.type,
                        onClose = requestClose,
                        onSelectType = { type ->
                            focusManager.clearFocus()
                            actions.onSelectType(type)
                        },
                    )

                    if (state.loading) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        if (state.accounts.isEmpty()) {
                            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(R.string.add_no_accounts),
                                    style = MoneyTheme.type.rowTitle,
                                    color = colors.inkSecondary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            AmountPanel(
                                state = state,
                                problem = problemText.takeIf { showProblemHint },
                                onSwapAccounts = {
                                    focusManager.clearFocus()
                                    actions.onSwapAccounts()
                                },
                                onToggleCurrency = {
                                    focusManager.clearFocus()
                                    actions.onToggleCurrency()
                                },
                                modifier = Modifier.padding(horizontal = ScreenHorizontalPadding),
                                onEditRate = {
                                    focusManager.clearFocus()
                                    showRateDialog = true
                                },
                            )
                            // The cards take what the rest leaves, so a larger phone shows larger cards and never a gap.
                            if (state.type == TransactionType.TRANSFER) {
                                TransferCards(
                                    from = state.accounts.firstOrNull { it.id == state.accountId },
                                    to = state.accounts.firstOrNull { it.id == state.toAccountId },
                                    onPickFrom = {
                                        focusManager.clearFocus()
                                        accountPickerMode = AccountPickerMode.TransferFrom
                                    },
                                    onPickTo = {
                                        focusManager.clearFocus()
                                        accountPickerMode = AccountPickerMode.TransferTo
                                    },
                                    modifier = Modifier.weight(1f).padding(horizontal = ScreenHorizontalPadding + 4.dp),
                                )
                            } else {
                                AccountPager(
                                    accounts = state.accounts,
                                    accountId = state.accountId,
                                    onSelect = actions.onSelectAccount,
                                    onPick = {
                                        focusManager.clearFocus()
                                        accountPickerMode = AccountPickerMode.Primary
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenHorizontalPadding).padding(top = BelowCard, bottom = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (state.type == TransactionType.TRANSFER) {
                                    // Transfers have no fee any more; one from before keeps its own in sight.
                                    if (state.feeSen > 0L) {
                                        MetaPill(stringResource(R.string.add_fee_value, formatMoney(state.feeSen, state.accountCurrency)), icon = null, highlighted = true, tabular = true, onClick = { showFeeDialog = true })
                                    }
                                    TransferShortcuts(state.transferShortcuts) { shortcut ->
                                        focusManager.clearFocus()
                                        actions.onApplyShortcut(shortcut)
                                    }
                                } else {
                                    CategoryPad(
                                        categories = state.categories,
                                        selectedTopId = state.selectedTopCategoryId,
                                        selectedId = state.selectedCategoryId,
                                        onSelect = { id ->
                                            focusManager.clearFocus()
                                            actions.onSelectCategory(id)
                                        },
                                    )
                                }
                                Row(
                                    modifier = Modifier.onGloballyPositioned { note ->
                                        page?.takeIf { it.isAttached }?.let { belowNote = (it.size.height - it.localPositionOf(note).y - note.size.height).roundToInt() }
                                    },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    WhenButton(state, Modifier.weight(WHEN_SHARE)) {
                                        focusManager.clearFocus()
                                        showDateTimePicker = true
                                    }
                                    NoteInput(value = state.note, onValueChange = actions.onSetNote, Modifier.weight(1f - WHEN_SHARE))
                                }
                                if (state.aiReady && !state.isEdit && state.type != TransactionType.TRANSFER) {
                                    AiRow(reading = state.aiReading, onReceipt = actions.onReceipt, onVoice = actions.onVoice, onProblem = actions.onProblem)
                                }
                            }
                        }

                        AmountKeypadPad(
                            enabled = state.accounts.isNotEmpty(),
                            canSave = state.canSave,
                            onKey = actions.onKey,
                            onSave = actions.onSave,
                            onBlockedSave = { showProblemHint = true },
                            height = keypadHeight,
                        )
                    }
                }
            }
        }
    }

    accountPickerMode?.let { mode ->
        val (titleRes, filteredAccounts, selectedId, onSelect) = when (mode) {
            AccountPickerMode.Primary -> AccountPickerConfig(
                titleRes = R.string.add_account_picker_title,
                accounts = state.accounts,
                selectedId = state.accountId,
                onSelect = actions.onSelectAccount,
            )
            AccountPickerMode.TransferFrom -> AccountPickerConfig(
                titleRes = R.string.add_account_picker_from_title,
                accounts = state.accounts.filter { it.id != state.toAccountId },
                selectedId = state.accountId,
                onSelect = actions.onSelectAccount,
            )
            AccountPickerMode.TransferTo -> AccountPickerConfig(
                titleRes = R.string.add_account_picker_to_title,
                accounts = state.accounts.filter { it.id != state.accountId },
                selectedId = state.toAccountId,
                onSelect = actions.onSelectToAccount,
            )
        }
        AccountPickerSheet(
            title = stringResource(titleRes),
            accounts = filteredAccounts,
            selectedAccountId = selectedId,
            onSelect = onSelect,
            onDismiss = { accountPickerMode = null },
        )
    }

    if (showDateTimePicker) {
        EntryDateTimePicker(
            initialDateTime = state.occurredAt,
            dateMissing = state.dateMissing,
            timeMissing = state.timeMissing,
            // What was read from a receipt has happened already.
            futureAllowed = !state.dateMissing && !state.timeMissing,
            onConfirm = { chosen ->
                actions.onSetOccurredAt(chosen)
                showDateTimePicker = false
            },
            onDismiss = { showDateTimePicker = false },
        )
    }

    if (showFeeDialog) {
        TransferFeeDialog(
            currentFeeSen = state.feeSen,
            currency = state.accountCurrency,
            onConfirm = { feeSen ->
                actions.onSetFee(feeSen)
                showFeeDialog = false
            },
            onDismiss = { showFeeDialog = false },
        )
    }

    if (showRateDialog) {
        ExchangeRateDialog(
            currentRateMicros = state.rateMicros,
            foreign = state.foreign,
            rateDate = state.rateDate,
            onConfirm = { rateMicros ->
                actions.onSetRate(rateMicros)
                showRateDialog = false
            },
            onUseToday = {
                actions.onSetRate(null)
                showRateDialog = false
            },
            onDismiss = { showRateDialog = false },
        )
    }
}

private data class AccountPickerConfig(
    val titleRes: Int,
    val accounts: List<AccountOption>,
    val selectedId: String?,
    val onSelect: (String) -> Unit,
)

@Composable
private fun AddHeader(
    selectedType: TransactionType,
    onClose: () -> Unit,
    onSelectType: (TransactionType) -> Unit,
) {
    val colors = MoneyTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(HeaderButtonSize),
        ) {
            Icon(
                imageVector = MoneyIcons.X,
                contentDescription = stringResource(R.string.add_close_cd),
                tint = colors.inkPrimary,
                modifier = Modifier.size(CloseIconSize),
            )
        }

        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.bgSubtle)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ADD_SHEET_TYPES.forEach { type ->
                val active = type == selectedType
                val label = stringResource(
                    when (type) {
                        TransactionType.EXPENSE -> R.string.add_tab_expense
                        TransactionType.INCOME -> R.string.add_tab_income
                        else -> R.string.add_tab_transfer
                    },
                )
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = TypeTabMinHeight)
                        .then(
                            if (active) {
                                Modifier.shadow(
                                    elevation = 2.dp,
                                    shape = CircleShape,
                                    ambientColor = colors.shade.copy(alpha = 0.08f),
                                    spotColor = colors.shade.copy(alpha = 0.08f),
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clip(CircleShape)
                        .background(if (active) colors.bgSurface else colors.bgSubtle)
                        .semantics { selected = active }
                        .clickable(role = Role.Tab) { onSelectType(type) }
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) colors.accentInk else colors.inkSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        // Mirrors the left close button so the segmented control stays centered.
        Spacer(Modifier.size(HeaderButtonSize))
    }
}

/** The account's name, the amount and what it is worked out from, with the currency button and the rate line. */
@Composable
private fun AmountPanel(state: AddEntryUiState, problem: String?, onSwapAccounts: () -> Unit, onToggleCurrency: () -> Unit, onEditRate: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    val account = state.accounts.firstOrNull { it.id == state.accountId }?.name.takeIf { state.type != TransactionType.TRANSFER }
    Column(modifier.fillMaxWidth().padding(start = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    // One line for what matters most now, so that nothing below moves while typing.
                    text = problem ?: if (state.showSum) AmountKeypad.display(state.keypadText) else account.orEmpty(),
                    style = MoneyTheme.type.rowMeta.copy(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = if (problem != null) FontWeight.SemiBold else FontWeight.Medium),
                    color = if (problem != null) colors.danger else colors.inkMuted,
                    maxLines = 1,
                    // The end of a long sum is what is being typed.
                    overflow = if (state.showSum && problem == null) TextOverflow.StartEllipsis else TextOverflow.Ellipsis,
                )
                Text(
                    text = formatMoney(state.amountSen, state.currency),
                    style = MoneyTheme.type.assetsAmount.copy(fontSize = 31.sp, letterSpacing = (-0.02).em, lineHeight = 37.sp),
                    color = if (state.amountSen > 0L) colors.inkPrimary else colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.type == TransactionType.TRANSFER) SwapButton(onSwapAccounts)
            CurrencyTogglePill(currency = state.currency, foreign = state.foreign, onClick = onToggleCurrency)
        }
        AnimatedVisibility(
            visible = state.usesRate,
            enter = expandVertically(tween(MoneyMotion.FAST_MILLIS, easing = MoneyMotion.Standard)) + fadeIn(tween(MoneyMotion.FAST_MILLIS)),
            exit = shrinkVertically(tween(MoneyMotion.FAST_MILLIS, easing = MoneyMotion.Standard)) + fadeOut(tween(MoneyMotion.FAST_MILLIS)),
        ) {
            RateInfoRow(converted = state.converted, foreign = state.foreign, rateMicros = state.rateMicros, rateDate = state.rateDate, onEditRate = onEditRate)
        }
    }
}

/** Turns a transfer around. */
@Composable
private fun SwapButton(onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    var turns by remember { mutableIntStateOf(0) }
    val rotation by animateFloatAsState(turns * 180f, tween(MoneyMotion.MEDIUM_MILLIS, easing = MoneyMotion.Standard), label = "swap")
    IconButton(
        onClick = {
            turns++
            onClick()
        },
        modifier = Modifier.size(CurrencyTouchMinSize),
    ) {
        Icon(
            MoneyIcons.Repeat,
            stringResource(R.string.add_transfer_swap_cd),
            tint = colors.accentInk,
            modifier = Modifier.clip(CircleShape).background(colors.bgAccentSoft).padding(9.dp).size(17.dp).graphicsLayer { rotationZ = rotation },
        )
    }
}

/** Transfers the owner makes often, each one tap away. */
@Composable
private fun TransferShortcuts(shortcuts: List<TransferShortcutUi>, onApply: (TransferShortcutUi) -> Unit) {
    if (shortcuts.isEmpty()) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        shortcuts.forEach { shortcut ->
            MetaPill(
                text = stringResource(R.string.add_transfer_shortcut, shortcut.fromName, shortcut.toName, formatMoney(shortcut.amountSen, shortcut.currency)),
                icon = null,
                highlighted = false,
                tabular = true,
                onClick = { onApply(shortcut) },
            )
        }
    }
}

/**
 * Pill button on the right of the amount that toggles between the two currencies while preserving
 * a minimum 44dp touch target around the 34dp visual pill.
 *
 * @param currency currently active currency code.
 * @param foreign the one beside the main currency.
 * @param onClick toggles the active input currency.
 */
@Composable
private fun CurrencyTogglePill(
    currency: String,
    foreign: String,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val isForeign = currency != Currencies.home
    val description = stringResource(R.string.add_currency_toggle_cd, currency, if (isForeign) Currencies.home else foreign)
    val background = if (isForeign) colors.bgAccentSoft else colors.bgSubtle
    val contentColor = if (isForeign) colors.accentInk else colors.inkSecondary

    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = CurrencyTouchMinSize, minHeight = CurrencyTouchMinSize)
            .clip(CircleShape)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .height(CurrencyPillHeight)
                .clip(CircleShape)
                .background(background)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = currency,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
            )
            Icon(
                imageVector = MoneyIcons.Transfer,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(CurrencyIconSize),
            )
        }
    }
}

/**
 * Conversion and exchange-rate row under the amount, shown whenever another currency
 * is involved in the current entry.
 *
 * @param converted converted amount in the opposite currency, or null when zero or rate is missing.
 * @param rateMicros active exchange rate in micros, or null when no rate is available yet.
 * @param rateDate date of the downloaded rate, or null when the rate was entered manually.
 * @param onEditRate opens the exchange-rate dialog.
 */
@Composable
private fun RateInfoRow(
    converted: ConvertedAmountUi?,
    foreign: String,
    rateMicros: Long?,
    rateDate: LocalDate?,
    onEditRate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val editRateLabel = stringResource(R.string.add_rate_edit_cd)

    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(
            modifier = Modifier.padding(top = 3.dp, bottom = 2.dp),
            thickness = 1.dp,
            color = colors.borderHairline,
        )
        if (rateMicros != null) {
            val formattedRate = rateText(rateMicros)
            val rateLabel = if (rateDate != null) {
                stringResource(
                    R.string.add_rate_value_with_date,
                    foreign,
                    symbolOf(Currencies.home),
                    formattedRate,
                    rateDate.format(RateDateFormatter),
                )
            } else {
                stringResource(R.string.add_rate_value, foreign, symbolOf(Currencies.home), formattedRate)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = RateRowMinHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (converted != null) {
                        Text(
                            text = stringResource(
                                R.string.add_rate_approx,
                                formatMoney(converted.sen, converted.currency),
                            ),
                            style = MoneyTheme.type.rowMeta.copy(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = colors.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = RateRowMinHeight)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = editRateLabel,
                            onClick = onEditRate,
                        )
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = rateLabel,
                        style = MoneyTheme.type.rowMeta.copy(
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = colors.accentInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        imageVector = MoneyIcons.Edit,
                        contentDescription = null,
                        tint = colors.accentInk,
                        modifier = Modifier.size(RateEditIconSize),
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = RateRowMinHeight)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClick = onEditRate)
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = stringResource(R.string.add_rate_set),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** When it was paid. */
@Composable
private fun WhenButton(state: AddEntryUiState, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    val at = state.occurredAt
    val asks = state.dateMissing || state.timeMissing
    val shape = RoundedCornerShape(NoteInputCornerRadius)
    Row(
        modifier = modifier
            .height(NoteInputHeight)
            .clip(shape)
            .background(if (asks) colors.bgAccentSoft else colors.bgSurface)
            .border(1.dp, if (asks) colors.borderStrong else colors.borderHairline, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(MoneyIcons.Clock, contentDescription = null, tint = if (asks) colors.accentInk else colors.inkSecondary, modifier = Modifier.size(17.dp))
        BasicText(
            text = when {
                state.dateMissing && state.timeMissing -> stringResource(R.string.add_when_both)
                state.dateMissing -> stringResource(R.string.add_when_date, at.format(TimeOnlyFormatter))
                state.timeMissing -> stringResource(R.string.add_when_time, at.format(RateDateFormatter))
                else -> entryDateTimeLabel(at)
            },
            style = TextStyle(fontWeight = FontWeight.SemiBold, fontFeatureSettings = TabularNumbers, color = if (asks) colors.accentInk else colors.inkPrimary),
            // Another day needs more words than today.
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 14.sp, stepSize = 0.5.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MetaPill(
    text: String,
    icon: ImageVector?,
    highlighted: Boolean,
    onClick: () -> Unit,
    tabular: Boolean = false,
) {
    val colors = MoneyTheme.colors
    val background = if (highlighted) colors.bgAccentSoft else colors.bgSurface
    val borderColor = if (highlighted) colors.borderStrong else colors.borderHairline
    val contentColor = if (highlighted) colors.accentInk else colors.inkSecondary

    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = MetaPillMinHeight)
            .clip(CircleShape)
            .background(background)
            .border(1.dp, borderColor, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(MetaIconSize),
            )
        }
        Text(
            text = text,
            style = TextStyle(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = if (tabular) TabularNumbers else null,
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NoteInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(NoteInputCornerRadius)
    val borderColor = if (focused) colors.accent else colors.borderHairline

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Normal,
            color = colors.inkPrimary,
        ),
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(
            onDone = { focusManager.clearFocus() },
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(NoteInputHeight)
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, borderColor, shape)
            .onFocusChanged { focused = it.isFocused },
        decorationBox = { innerTextField ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = stringResource(R.string.add_note_placeholder),
                        fontSize = 13.5.sp,
                        color = colors.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                innerTextField()
            }
        },
    )
}

@Composable
private fun firstProblemMessage(problems: Set<EntryProblem>): String? = when {
    EntryProblem.AmountMissing in problems -> stringResource(R.string.add_problem_amount)
    EntryProblem.CategoryMissing in problems -> stringResource(R.string.add_problem_category)
    EntryProblem.AccountMissing in problems -> stringResource(R.string.add_problem_account)
    EntryProblem.ToAccountMissing in problems -> stringResource(R.string.add_problem_to_account)
    EntryProblem.SameAccount in problems -> stringResource(R.string.add_problem_same_account)
    EntryProblem.WhenMissing in problems -> stringResource(R.string.add_problem_when)
    EntryProblem.RateMissing in problems -> stringResource(R.string.add_problem_rate)
    else -> null
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun AddEntryExpensePreview() {
    val foodChildren = listOf(
        CategoryOption("expense.food.meals", "Meals", "food"),
        CategoryOption("expense.food.drinks", "Drinks", "food"),
        CategoryOption("expense.food.snacks", "Snacks & Desserts", "food"),
        CategoryOption("expense.food.groceries", "Groceries", "food"),
    )
    MoneyTheme {
        AddEntryScreen(
            state = AddEntryUiState(
                loading = false,
                type = TransactionType.EXPENSE,
                keypadText = "1250+300",
                amountSen = 1_550L,
                showSum = true,
                categories = listOf(
                    CategoryOption("expense.food", "Food & Drinks", "food", foodChildren),
                    CategoryOption("expense.transport", "Transport", "transport"),
                    CategoryOption("expense.home", "Home", "home"),
                    CategoryOption("expense.bills", "Bills & Subscriptions", "bills"),
                    CategoryOption("expense.shopping", "Shopping", "shopping"),
                    CategoryOption("expense.entertainment", "Entertainment", "entertainment"),
                    CategoryOption("expense.dating", "Dating", "dating"),
                    CategoryOption("expense.social", "Social", "social"),
                    CategoryOption("expense.health", "Care & Health", "health"),
                    CategoryOption("expense.education", "Education", "edu"),
                    CategoryOption("expense.finance", "Insurance & Finance", "finance"),
                    CategoryOption("expense.other", "Other", "other"),
                ),
                selectedTopCategoryId = "expense.food",
                selectedCategoryId = "expense.food.meals",
                accounts = listOf(
                    AccountOption("acc-1", "Savings"),
                    AccountOption("acc-2", "E-wallet"),
                    AccountOption("acc-3", "Cash"),
                ),
                accountId = "acc-2",
                occurredAt = LocalDateTime.of(2026, 12, 19, 13, 7),
                note = "Chicken rice and teh o",
                problems = emptySet(),
            ),
            actions = AddEntryActions(),
        )
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun AddEntryTransferPreview() {
    MoneyTheme {
        AddEntryScreen(
            state = AddEntryUiState(
                loading = false,
                type = TransactionType.TRANSFER,
                keypadText = "5000",
                amountSen = 5_000L,
                showSum = false,
                accounts = listOf(
                    AccountOption("acc-1", "Savings"),
                    AccountOption("acc-2", "E-wallet"),
                    AccountOption("acc-3", "Cash"),
                ),
                accountId = "acc-1",
                toAccountId = "acc-2",
                feeSen = 50L,
                occurredAt = LocalDateTime.of(2026, 12, 19, 13, 7),
                transferShortcuts = listOf(
                    TransferShortcutUi("acc-1", "Savings", "acc-2", "E-wallet", 5_000L),
                    TransferShortcutUi("acc-2", "E-wallet", "acc-3", "Cash", 2_000L),
                ),
                problems = emptySet(),
            ),
            actions = AddEntryActions(),
        )
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun AddEntrySgdPreview() {
    MoneyTheme {
        AddEntryScreen(
            state = AddEntryUiState(
                loading = false,
                type = TransactionType.EXPENSE,
                keypadText = "1200",
                amountSen = 1_200L,
                showSum = false,
                categories = listOf(
                    CategoryOption("expense.food", "Food & Drinks", "food"),
                    CategoryOption("expense.transport", "Transport", "transport"),
                    CategoryOption("expense.shopping", "Shopping", "shopping"),
                    CategoryOption("expense.other", "Other", "other"),
                ),
                selectedTopCategoryId = "expense.food",
                selectedCategoryId = "expense.food",
                accounts = listOf(
                    AccountOption("acc-1", "Savings", MYR),
                    AccountOption("acc-2", "E-wallet", MYR),
                    AccountOption("acc-3", "SGD Cash", SGD),
                ),
                accountId = "acc-2",
                occurredAt = LocalDateTime.of(2026, 12, 19, 13, 7),
                currency = SGD,
                converted = ConvertedAmountUi(sen = 3_851L, currency = MYR),
                usesRate = true,
                rateMicros = 3_209_100L,
                rateDate = LocalDate.of(2026, 12, 18),
                accountCurrency = MYR,
                problems = emptySet(),
            ),
            actions = AddEntryActions(),
        )
    }
}
