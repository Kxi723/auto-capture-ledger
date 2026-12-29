package com.itskxi.money.ui.ledger

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.ADD_SHEET_TYPES
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.MYR
import com.itskxi.money.domain.SGD
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.rateText
import com.itskxi.money.domain.symbolOf
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DetailDateTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, d MMM yyyy, HH:mm", Locale.ENGLISH)

private val HeroIconCircleSize = 42.dp
private val HeroIconSize = 20.dp
private val ActionButtonHeight = 48.dp

/**
 * Modal bottom sheet showing full details for one ledger entry along with Confirm (for pending
 * rows), Edit (when editable in the add form), and Delete actions.
 *
 * @param row entry to inspect.
 * @param hideAmounts true when every amount should render as "RM ***".
 * @param onConfirm confirms a pending entry and dismisses the sheet.
 * @param onEdit opens the add sheet for this entry and dismisses the sheet.
 * @param onDelete deletes this entry (Route provides Undo) and dismisses the sheet.
 * @param onDismiss closes the sheet without taking an action.
 * @param onSplit opens the Split bill sheet for this expense and dismisses the sheet.
 * @param onPaidBack asks who paid the owner back with this income and dismisses the sheet.
 * @param onChangeRule opens the rule behind an entry made from a notification and dismisses the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryDetailSheet(
    row: LedgerRowUi,
    hideAmounts: Boolean,
    onConfirm: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    onSplit: () -> Unit = {},
    onPaidBack: () -> Unit = {},
    onChangeRule: () -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MoneyTheme.colors.bgSurface,
    ) {
        EntryDetailContent(
            row = row,
            hideAmounts = hideAmounts,
            onConfirm = {
                onConfirm()
                onDismiss()
            },
            onEdit = {
                onEdit()
                onDismiss()
            },
            onDelete = {
                onDelete()
                onDismiss()
            },
            onSplit = {
                onSplit()
                onDismiss()
            },
            onPaidBack = {
                onPaidBack()
                onDismiss()
            },
            onChangeRule = {
                onChangeRule()
                onDismiss()
            },
        )
    }
}

/**
 * Body of [EntryDetailSheet], exposed directly so previews and screenshot tests can render it
 * without a separate modal dialog window.
 *
 * @param row entry to display.
 * @param hideAmounts true when every amount should render as "RM ***".
 * @param onConfirm called when Confirm is tapped on a pending entry.
 * @param onEdit called when Edit is tapped on an editable entry.
 * @param onDelete called when Delete is tapped.
 * @param onSplit called when Split bill is tapped on an expense.
 * @param onPaidBack called when Paid back is tapped on income.
 * @param onChangeRule called when Change rule is tapped beside the source.
 */
@Composable
fun EntryDetailContent(
    row: LedgerRowUi,
    hideAmounts: Boolean,
    onConfirm: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onSplit: () -> Unit = {},
    onPaidBack: () -> Unit = {},
    onChangeRule: () -> Unit = {},
) {
    val colors = MoneyTheme.colors
    val canEdit = row.type in ADD_SHEET_TYPES
    val isWriteOff = row.type == TransactionType.WRITE_OFF
    val titleText = row.categoryName.takeUnless { isWriteOff } ?: ledgerTypeLabel(row)
    val categoryPath = if (row.parentCategoryName != null && row.categoryName != null) {
        stringResource(R.string.ledger_detail_category_path, row.parentCategoryName, row.categoryName)
    } else {
        null
    }
    val cleanNote = row.note?.trim().orEmpty()
    val showFee = row.type == TransactionType.TRANSFER && row.feeSen > 0L
    val showSource = row.source != EntrySource.MANUAL

    val detailRows = buildList {
        if (row.type == TransactionType.TRANSFER) {
            add(DetailField(label = stringResource(R.string.ledger_detail_from), value = row.account.name))
            row.toAccount?.let { to ->
                add(DetailField(label = stringResource(R.string.ledger_detail_to), value = to.name))
            }
        } else if (!isWriteOff) {
            add(DetailField(label = stringResource(R.string.ledger_detail_account), value = row.account.name))
        }
        if (row.split.isNotEmpty()) {
            add(
                DetailField(
                    label = stringResource(R.string.split_total),
                    value = formatMoney(row.totalPaidSen, hide = hideAmounts),
                    tabular = true,
                ),
            )
            row.split.forEach { part ->
                add(
                    DetailField(
                        label = stringResource(R.string.split_with),
                        value = stringResource(R.string.split_person_amount, part.personName, formatMoney(part.amountSen, hide = hideAmounts)),
                        tabular = true,
                    ),
                )
            }
        }
        val originalCurrency = row.originalCurrency
        val originalAmount = row.originalAmountMinor
        if (originalCurrency != null && originalAmount != null) {
            add(
                DetailField(
                    label = stringResource(R.string.ledger_detail_original),
                    value = formatMoney(originalAmount, originalCurrency, hide = hideAmounts),
                    tabular = true,
                ),
            )
        }
        val toAmountSen = row.toAmountSen
        if (toAmountSen != null) {
            add(
                DetailField(
                    label = stringResource(R.string.ledger_detail_received),
                    value = formatMoney(toAmountSen, row.toAccount?.currency ?: Currencies.home, hide = hideAmounts),
                    tabular = true,
                ),
            )
        }
        val fxRateMicros = row.fxRateMicros
        if (fxRateMicros != null) {
            add(
                DetailField(
                    label = stringResource(R.string.ledger_detail_rate),
                    value = stringResource(R.string.ledger_detail_rate_value, row.foreign.orEmpty(), symbolOf(Currencies.home), rateText(fxRateMicros)),
                    tabular = true,
                ),
            )
        }
        add(
            DetailField(
                label = stringResource(R.string.ledger_detail_time),
                value = row.occurredAt.format(DetailDateTimeFormatter),
                tabular = true,
            ),
        )
        if (cleanNote.isNotEmpty()) {
            add(DetailField(label = stringResource(R.string.ledger_detail_note), value = cleanNote))
        }
        if (showFee) {
            add(
                DetailField(
                    label = stringResource(R.string.ledger_detail_fee),
                    value = formatMoney(row.feeSen, row.account.currency, hide = hideAmounts),
                    tabular = true,
                ),
            )
        }
        if (showSource) {
            add(
                DetailField(
                    label = stringResource(R.string.ledger_detail_source),
                    value = entrySourceLabel(row.source),
                    icon = ledgerSourceIcon(row.source),
                    valueColor = colors.inkPrimary,
                    action = if (row.source == EntrySource.NOTIFICATION) stringResource(R.string.rules_change) else null,
                ),
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(HeroIconCircleSize)
                        .clip(CircleShape)
                        .background(if (row.isPending) colors.bgAccentSoft else colors.bgSubtle),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = detailIcon(row),
                        contentDescription = null,
                        tint = colors.accentInk,
                        modifier = Modifier.size(HeroIconSize),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = titleText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 20.sp,
                        color = colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (categoryPath != null) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = categoryPath,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            color = colors.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (row.isPending) {
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(colors.bgAccentSoft)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.ledger_pending_badge),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 12.sp,
                                color = colors.accentInk,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.width(12.dp))

            Text(
                text = ledgerAmountText(row, hideAmounts),
                style = MoneyTheme.type.rowAmount.copy(fontSize = 20.sp, lineHeight = 24.sp),
                color = ledgerAmountColor(row.type),
                maxLines = 1,
            )
        }

        row.evidence?.let { EvidenceBlock(it, Modifier.padding(bottom = 14.dp)) }

        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)

        detailRows.forEachIndexed { index, field ->
            DetailKeyValueRow(field = field, onAction = onChangeRule)
            if (index < detailRows.lastIndex) {
                HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
            }
        }

        Spacer(Modifier.height(18.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (row.isPending) {
                // Without a time it cannot be confirmed yet; the form asks for it.
                val asksWhen = row.evidence?.whenMissing == true
                Button(
                    onClick = if (asksWhen) onEdit else onConfirm,
                    shape = RoundedCornerShape(MoneyRadius.Tile),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ActionButtonHeight),
                ) {
                    Icon(
                        imageVector = if (asksWhen) MoneyIcons.Clock else MoneyIcons.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(if (asksWhen) R.string.ai_set_time_first else R.string.ledger_detail_confirm),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canEdit) DetailAction(R.string.ledger_detail_edit, colors.accentInk, onEdit)
                if (row.canSplit) DetailAction(R.string.split_title, colors.accentInk, onSplit)
                if (row.canBePaidBack) DetailAction(R.string.split_paid_back, colors.accentInk, onPaidBack)
                DetailAction(R.string.ledger_detail_delete, colors.danger, onDelete)
            }
        }
    }
}

/** One of the buttons that share a line. */
@Composable
private fun RowScope.DetailAction(label: Int, color: Color, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(MoneyRadius.Tile),
        border = BorderStroke(1.dp, MoneyTheme.colors.borderStrong),
        contentPadding = PaddingValues(horizontal = 6.dp),
        modifier = Modifier.weight(1f).height(ActionButtonHeight),
    ) {
        Text(stringResource(label), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
    }
}

private data class DetailField(
    val label: String,
    val value: String,
    val icon: ImageVector? = null,
    val tabular: Boolean = false,
    val valueColor: Color? = null,
    /** Words to tap after the value. */
    val action: String? = null,
)

@Composable
private fun DetailKeyValueRow(field: DetailField, onAction: () -> Unit) {
    val colors = MoneyTheme.colors
    val resolvedValueColor = field.valueColor ?: colors.inkPrimary
    val valueStyle = if (field.tabular) {
        MoneyTheme.type.rowAmount.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
    } else {
        MoneyTheme.type.rowTitle.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = field.label,
            fontSize = 13.sp,
            color = colors.inkMuted,
            modifier = Modifier.padding(end = 16.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            if (field.icon != null) {
                Icon(
                    imageVector = field.icon,
                    contentDescription = null,
                    tint = resolvedValueColor,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = field.value,
                style = valueStyle,
                color = resolvedValueColor,
                textAlign = TextAlign.End,
            )
            if (field.action != null) {
                Text(
                    text = field.action,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.accentInk,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = onAction)
                        .padding(start = 10.dp, top = 6.dp, bottom = 6.dp),
                )
            }
        }
    }
}

private fun detailIcon(row: LedgerRowUi): ImageVector = when (row.type) {
    TransactionType.TRANSFER -> MoneyIcons.Transfer
    TransactionType.ADJUST_UP, TransactionType.ADJUST_DOWN -> MoneyIcons.Repeat
    else -> MoneyIcons.byKey(row.categoryIconKey)
}

@Composable
private fun entrySourceLabel(source: EntrySource): String = stringResource(
    when (source) {
        EntrySource.MANUAL -> R.string.ledger_source_manual
        EntrySource.NOTIFICATION -> R.string.ledger_source_notification
        EntrySource.SCREENSHOT -> R.string.ledger_source_screenshot
        EntrySource.RECEIPT -> R.string.ledger_source_receipt
        EntrySource.VOICE -> R.string.ledger_source_voice
        EntrySource.RECURRING -> R.string.ledger_source_recurring
        EntrySource.IMPORT -> R.string.ledger_source_import
    },
)

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun EntryDetailPendingPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            EntryDetailContent(
                row = LedgerRowUi(
                    id = "preview-1",
                    type = TransactionType.EXPENSE,
                    status = TransactionStatus.PENDING,
                    source = EntrySource.NOTIFICATION,
                    occurredAt = LocalDateTime.of(2026, 12, 20, 13, 7),
                    amountSen = 1_320L,
                    feeSen = 0L,
                    categoryName = "Meals",
                    parentCategoryName = "Food & Drinks",
                    categoryIconKey = "food",
                    note = "Chicken rice and iced tea",
                    account = LedgerAccountUi("acc-ewallet", "E-wallet", null, "MYR"),
                    toAccount = null,
                ),
                hideAmounts = false,
                onConfirm = {},
                onEdit = {},
                onDelete = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun EntryDetailTransferPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            EntryDetailContent(
                row = LedgerRowUi(
                    id = "preview-2",
                    type = TransactionType.TRANSFER,
                    status = TransactionStatus.CONFIRMED,
                    source = EntrySource.MANUAL,
                    occurredAt = LocalDateTime.of(2026, 12, 19, 9, 45),
                    amountSen = 5_000L,
                    feeSen = 50L,
                    categoryName = null,
                    parentCategoryName = null,
                    categoryIconKey = null,
                    note = "Monthly top-up",
                    account = LedgerAccountUi("acc-savings", "Savings", null, "MYR"),
                    toAccount = LedgerAccountUi("acc-ewallet", "E-wallet", null, "MYR"),
                ),
                hideAmounts = false,
                onConfirm = {},
                onEdit = {},
                onDelete = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun EntryDetailForeignCurrencyPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            EntryDetailContent(
                row = LedgerRowUi(
                    id = "preview-3",
                    type = TransactionType.EXPENSE,
                    status = TransactionStatus.CONFIRMED,
                    source = EntrySource.MANUAL,
                    occurredAt = LocalDateTime.of(2026, 12, 19, 13, 7),
                    amountSen = 3_851L,
                    feeSen = 0L,
                    categoryName = "Meals",
                    parentCategoryName = "Food & Drinks",
                    categoryIconKey = "food",
                    note = "Laksa",
                    account = LedgerAccountUi("acc-ewallet", "E-wallet", null, MYR),
                    toAccount = null,
                    originalAmountMinor = 1_200L,
                    originalCurrency = SGD,
                    fxRateMicros = 3_209_100L,
                ),
                hideAmounts = false,
                onConfirm = {},
                onEdit = {},
                onDelete = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
