package com.itskxi.money.ui.ious

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.IouTotals
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** Local date format used in the people list and timeline bubbles: "20 Dec 2026". */
internal val IouDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

private val HeaderMinHeight = 52.dp
private val HeaderButtonSize = 48.dp
private val HeaderIconSize = 20.dp
private val PersonCardMinHeight = 64.dp
private val AvatarSize = 42.dp
private val SettledRowMinHeight = 40.dp
private val EmptyActionHeight = 44.dp

/** Short entry type label shown on person cards and timeline bubbles. */
@Composable
internal fun iouEntryTypeLabel(type: TransactionType): String = stringResource(
    when (type) {
        TransactionType.LEND -> R.string.ious_type_lent
        TransactionType.BORROW -> R.string.ious_type_borrowed
        TransactionType.COLLECT -> R.string.ious_type_received
        TransactionType.REPAY -> R.string.ious_type_paid_back
        TransactionType.WRITE_OFF -> R.string.ious_type_written_off
        else -> R.string.ious_type_lent
    },
)

/**
 * Action label used on timeline buttons and form type selectors.
 *
 * @param options the kinds offered together, all four of IOU_MONEY_TYPES or those that fit a balance. Beside settling a debt, lending is lending more.
 */
@Composable
internal fun iouActionTypeLabel(type: TransactionType, options: List<TransactionType>): String = stringResource(
    when (type) {
        TransactionType.COLLECT -> R.string.ious_action_collect
        TransactionType.REPAY -> R.string.ious_action_repay
        TransactionType.WRITE_OFF -> R.string.ious_action_write_off
        TransactionType.LEND -> if (options.size < 4 && TransactionType.COLLECT in options) R.string.ious_action_lend_more else R.string.ious_action_lend
        TransactionType.BORROW -> if (options.size < 4 && TransactionType.REPAY in options) R.string.ious_action_borrow_more else R.string.ious_action_borrow
        else -> R.string.ious_action_lend
    },
)

/** Single-line balance text for a person: "Owes you RM 5.76", "You owe RM 20.00" or "Settled". */
@Composable
internal fun iouPersonBalanceText(balanceSen: Long, hideAmounts: Boolean): String = when {
    balanceSen > 0L -> stringResource(
        R.string.ious_timeline_owes_you,
        formatMoney(balanceSen, hide = hideAmounts),
    )
    balanceSen < 0L -> stringResource(
        R.string.ious_timeline_you_owe,
        formatMoney(abs(balanceSen), hide = hideAmounts),
    )
    else -> stringResource(R.string.ious_status_settled)
}

/**
 * The IOUs people list: top bar, totals summary strip, open balance cards and collapsible
 * settled section.
 *
 * @param state current IOUs list state and display preferences.
 * @param onBack navigates back to the Accounts tab.
 * @param onAddIou opens the new-IOU form with no person preselected.
 * @param onOpenPerson opens the tapped person's timeline.
 */
@Composable
fun IouPeopleList(
    state: IousUiState,
    onBack: () -> Unit,
    onAddIou: () -> Unit,
    onOpenPerson: (personId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val hasOpen = state.open.isNotEmpty()
    val hasSettled = state.settled.isNotEmpty()
    var settledExpanded by rememberSaveable(hasOpen) { mutableStateOf(!hasOpen) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        IouListHeader(
            onBack = onBack,
            onAddIou = onAddIou,
        )

        when {
            state.loading -> Spacer(Modifier.weight(1f))
            !hasOpen && !hasSettled -> {
                IouEmptyState(
                    onAddIou = onAddIou,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "summary") {
                        IouSummaryStrip(
                            totals = state.totals,
                            hideAmounts = state.hideAmounts,
                        )
                    }

                    items(state.open, key = { it.id }) { person ->
                        IouPersonCard(
                            person = person,
                            settled = false,
                            hideAmounts = state.hideAmounts,
                            onClick = { onOpenPerson(person.id) },
                        )
                    }

                    if (hasSettled) {
                        item(key = "settled-header") {
                            SettledSectionHeader(
                                count = state.settled.size,
                                expanded = settledExpanded,
                                onToggle = { settledExpanded = !settledExpanded },
                            )
                        }
                        if (settledExpanded) {
                            items(state.settled, key = { it.id }) { person ->
                                IouPersonCard(
                                    person = person,
                                    settled = true,
                                    hideAmounts = state.hideAmounts,
                                    onClick = { onOpenPerson(person.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IouListHeader(
    onBack: () -> Unit,
    onAddIou: () -> Unit,
) {
    val colors = MoneyTheme.colors
    Column(modifier = Modifier.fillMaxWidth().background(colors.bgSurface)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = HeaderMinHeight)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(HeaderButtonSize),
            ) {
                Icon(
                    imageVector = MoneyIcons.ChevronLeft,
                    contentDescription = stringResource(R.string.ious_back_cd),
                    tint = colors.inkPrimary,
                    modifier = Modifier.size(HeaderIconSize),
                )
            }
            Text(
                text = stringResource(R.string.ious_title),
                style = MoneyTheme.type.pageTitle,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onAddIou,
                modifier = Modifier.size(HeaderButtonSize),
            ) {
                Icon(
                    imageVector = MoneyIcons.Plus,
                    contentDescription = stringResource(R.string.ious_add_cd),
                    tint = colors.accentInk,
                    modifier = Modifier.size(HeaderIconSize),
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
    }
}

@Composable
private fun IouSummaryStrip(
    totals: IouTotals,
    hideAmounts: Boolean,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Tile)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .shadow(
                elevation = 1.dp,
                shape = shape,
                ambientColor = colors.shade.copy(alpha = 0.06f),
                spotColor = colors.shade.copy(alpha = 0.06f),
            )
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, shape)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IouSummaryCell(
            label = stringResource(R.string.ious_summary_owed_to_you),
            value = formatMoney(totals.owedToYouSen, hide = hideAmounts),
            valueColor = colors.accentInk,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .padding(vertical = 2.dp)
                .background(colors.borderHairline),
        )
        IouSummaryCell(
            label = stringResource(R.string.ious_summary_you_owe),
            value = formatMoney(totals.youOweSen, hide = hideAmounts),
            valueColor = colors.inkPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun IouSummaryCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            color = MoneyTheme.colors.inkMuted,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MoneyTheme.type.rowAmount.copy(fontSize = 14.5.sp, lineHeight = 18.sp),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun IouPersonCard(
    person: IouPersonUi,
    settled: Boolean,
    hideAmounts: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Card)
    val last = person.lastEntry

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = PersonCardMinHeight)
            .shadow(
                elevation = 1.dp,
                shape = shape,
                ambientColor = colors.shade.copy(alpha = 0.05f),
                spotColor = colors.shade.copy(alpha = 0.05f),
            )
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(AvatarSize)
                .clip(CircleShape)
                .background(if (settled) colors.bgSubtle else colors.bgAccentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = person.initial,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = if (settled) colors.inkSecondary else colors.accentInk,
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = person.name,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (last != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.ious_meta_sep,
                        last.occurredAt.format(IouDateFormatter),
                        iouEntryTypeLabel(last.type),
                    ),
                    style = MoneyTheme.type.rowMeta.copy(fontSize = 12.sp, lineHeight = 15.sp),
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (settled) {
            Text(
                text = stringResource(R.string.ious_status_settled),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.inkMuted,
                maxLines = 1,
            )
        } else {
            val owesYou = person.balanceSen > 0L
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(
                        if (owesYou) R.string.ious_status_owes_you else R.string.ious_status_you_owe,
                    ),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    color = colors.inkMuted,
                    maxLines = 1,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = formatMoney(abs(person.balanceSen), hide = hideAmounts),
                    style = MoneyTheme.type.rowAmount.copy(fontSize = 14.5.sp, lineHeight = 18.sp),
                    color = if (owesYou) colors.accentInk else colors.inkPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SettledSectionHeader(
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val toggleLabel = stringResource(
        if (expanded) R.string.ious_settled_collapse_cd else R.string.ious_settled_expand_cd,
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SettledRowMinHeight)
            .clip(RoundedCornerShape(MoneyRadius.Tile))
            .clickable(
                role = Role.Button,
                onClickLabel = toggleLabel,
                onClick = onToggle,
            )
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.ious_settled_header, count),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.inkMuted,
            maxLines = 1,
        )
        Icon(
            imageVector = if (expanded) MoneyIcons.ChevronUp else MoneyIcons.ChevronDown,
            contentDescription = null,
            tint = colors.inkMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun IouEmptyState(
    onAddIou: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.ious_empty_title),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.inkSecondary,
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onAddIou,
            shape = RoundedCornerShape(MoneyRadius.Tile),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.onAccent,
            ),
            modifier = Modifier.height(EmptyActionHeight),
        ) {
            Text(
                text = stringResource(R.string.ious_empty_action),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun IouPeopleListPreview() {
    val alex = IouPersonUi(
        id = "p-alex",
        name = "Alex",
        balanceSen = 2_576L,
        entries = listOf(
            IouEntryUi(
                id = "e-1",
                type = TransactionType.LEND,
                occurredAt = LocalDateTime.of(2026, 12, 20, 12, 30),
                amountSen = 2_576L,
                accountId = "acc-ewallet",
                accountName = "E-wallet",
                note = "Lunch",
            ),
        ),
    )
    val mei = IouPersonUi(
        id = "p-mei",
        name = "Mei",
        balanceSen = -2_000L,
        entries = listOf(
            IouEntryUi(
                id = "e-2",
                type = TransactionType.BORROW,
                occurredAt = LocalDateTime.of(2026, 12, 18, 19, 10),
                amountSen = 2_000L,
                accountId = "acc-savings",
                accountName = "Savings",
                note = "Movie tickets",
            ),
        ),
    )
    val sam = IouPersonUi(
        id = "p-sam",
        name = "Sam",
        balanceSen = 0L,
        entries = listOf(
            IouEntryUi(
                id = "e-3",
                type = TransactionType.COLLECT,
                occurredAt = LocalDateTime.of(2026, 12, 10, 14, 0),
                amountSen = 1_500L,
                accountId = "acc-ewallet",
                accountName = "E-wallet",
                note = null,
            ),
        ),
    )
    MoneyTheme {
        IouPeopleList(
            state = IousUiState(
                loading = false,
                totals = IouTotals(owedToYouSen = 2_576L, youOweSen = 2_000L),
                open = listOf(alex, mei),
                settled = listOf(sam),
            ),
            onBack = {},
            onAddIou = {},
            onOpenPerson = {},
        )
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun IouPeopleListEmptyPreview() {
    MoneyTheme {
        IouPeopleList(
            state = IousUiState(loading = false),
            onBack = {},
            onAddIou = {},
            onOpenPerson = {},
        )
    }
}
