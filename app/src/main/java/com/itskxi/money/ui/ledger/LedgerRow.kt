package com.itskxi.money.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.accounts.AccountCardFace
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

private val RowEndPadding = 14.dp
private val MiniCardSingleWidth = 104.dp
private val MiniCardSingleHeight = 66.dp
private val MiniCardMaxHeight = 260.dp
private val MiniCardLeftOffset = 4.dp
private val MiniCardTopOffset = 0.dp
private val TransferBackWidth = 104.dp
private val TransferBackHeight = 66.dp
private val TransferFrontWidth = 100.dp
private val TransferFrontHeight = 63.dp
private val TransferBackLeftOffset = 2.dp
private val TransferBackTopOffset = (-2).dp
private val TransferFrontLeftOffset = 8.dp
private val TransferFrontTopOffset = 10.dp
private val CardFadeFullEnd = 40.dp
private val PendingBorderWidth = 0.8.dp
private val PendingRunEdgeGap = 3.dp
private val PendingBetweenHalfGap = 1.dp
private val PendingBadgeCornerRadius = 5.dp
private val PendingSourceIconSize = 11.dp

private const val SingleCardAlpha = 0.50f
private const val TransferBackTiltDegrees = 12f
private const val TransferBackAlpha = 0.45f
private const val TransferFrontAlpha = 0.54f
private const val CardFadeTextStartAlpha = 0.14f
private const val CardFadeMidFraction = 0.30f
private const val CardFadeMidAlpha = 0.05f
private const val CardFadeClearFraction = 0.60f
private const val MaxMergedGroupRows = 5

/**
 * One renderable block inside a day section. Consecutive confirmed non-transfer rows from the same
 * account are grouped into [AccountGroup] so they share one scaled tilted card background.
 */
internal sealed interface LedgerSegment {
    /** Stable key for LazyColumn item reuse. */
    val key: String

    data class Pending(
        val row: LedgerRowUi,
        val topGap: Dp,
        val bottomGap: Dp,
    ) : LedgerSegment {
        override val key: String get() = "pending-${row.id}"
    }

    data class Transfer(val row: LedgerRowUi) : LedgerSegment {
        override val key: String get() = "transfer-${row.id}"
    }

    data class AccountGroup(
        val account: LedgerAccountUi,
        val rows: List<LedgerRowUi>,
    ) : LedgerSegment {
        override val key: String get() = "group-${rows.first().id}"
    }
}

/**
 * Splits one day's rows into render segments, merging up to [MaxMergedGroupRows] consecutive
 * confirmed non-transfer rows that belong to the same account.
 *
 * @param rows one day's rows in display order (newest first).
 * @return segments ready to emit into a LazyColumn.
 */
internal fun segmentDayRows(rows: List<LedgerRowUi>): List<LedgerSegment> {
    if (rows.isEmpty()) return emptyList()
    val raw = mutableListOf<LedgerSegment>()
    for (row in rows) {
        when {
            row.isPending -> raw += LedgerSegment.Pending(row, PendingBetweenHalfGap, PendingBetweenHalfGap)
            row.type == TransactionType.TRANSFER -> raw += LedgerSegment.Transfer(row)
            else -> {
                val previous = raw.lastOrNull()
                if (
                    previous is LedgerSegment.AccountGroup &&
                    previous.account.id == row.account.id &&
                    previous.rows.size < MaxMergedGroupRows
                ) {
                    raw[raw.lastIndex] = previous.copy(rows = previous.rows + row)
                } else {
                    raw += LedgerSegment.AccountGroup(account = row.account, rows = listOf(row))
                }
            }
        }
    }
    return raw.mapIndexed { index, segment ->
        if (segment is LedgerSegment.Pending) {
            val prevPending = index > 0 && raw[index - 1] is LedgerSegment.Pending
            val nextPending = index < raw.lastIndex && raw[index + 1] is LedgerSegment.Pending
            segment.copy(
                topGap = if (prevPending) PendingBetweenHalfGap else PendingRunEdgeGap,
                bottomGap = if (nextPending) PendingBetweenHalfGap else PendingRunEdgeGap,
            )
        } else {
            segment
        }
    }
}

/**
 * Renders one [LedgerSegment] (a merged account group, a transfer row, or a pending card row).
 *
 * @param segment pre-grouped block of one or more rows.
 * @param hideAmounts true when every amount should render as "****".
 * @param onRowClick called when the user taps a row to open its detail sheet.
 * @param onDelete called when the user swipes a row left to delete it.
 * @param onConfirm called when the user swipes a pending row right to confirm it.
 */
@Composable
internal fun LedgerSegmentItem(
    segment: LedgerSegment,
    hideAmounts: Boolean,
    onRowClick: (LedgerRowUi) -> Unit,
    onDelete: (String) -> Unit,
    onConfirm: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (segment) {
        is LedgerSegment.AccountGroup -> AccountGroupBlock(
            group = segment,
            hideAmounts = hideAmounts,
            onRowClick = onRowClick,
            onDelete = onDelete,
            modifier = modifier,
        )
        is LedgerSegment.Transfer -> TransferRowBlock(
            row = segment.row,
            hideAmounts = hideAmounts,
            onClick = { onRowClick(segment.row) },
            onDelete = { onDelete(segment.row.id) },
            modifier = modifier,
        )
        is LedgerSegment.Pending -> PendingRowBlock(
            segment = segment,
            hideAmounts = hideAmounts,
            onClick = { onRowClick(segment.row) },
            onDelete = { onDelete(segment.row.id) },
            onConfirm = { onConfirm(segment.row.id) },
            modifier = modifier,
        )
    }
}

@Composable
private fun AccountGroupBlock(
    group: LedgerSegment.AccountGroup,
    hideAmounts: Boolean,
    onRowClick: (LedgerRowUi) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.bgSurface),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            SingleMiniCardBackground(
                account = group.account,
                rowCount = group.rows.size,
                modifier = Modifier.matchParentSize(),
            )
            Column(modifier = Modifier.fillMaxWidth()) {
                group.rows.forEachIndexed { index, row ->
                    key(row.id) {
                        SwipeableLedgerRow(
                            row = row,
                            isPending = false,
                            hideAmounts = hideAmounts,
                            onClick = { onRowClick(row) },
                            onDelete = { onDelete(row.id) },
                            onConfirm = {},
                        )
                        if (index < group.rows.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = MoneySize.LedgerTextStart),
                                thickness = 1.dp,
                                color = colors.borderHairline,
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
    }
}

@Composable
private fun TransferRowBlock(
    row: LedgerRowUi,
    hideAmounts: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.bgSurface),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            TransferFanCardsBackground(
                fromAccount = row.account,
                toAccount = row.toAccount,
                modifier = Modifier.matchParentSize(),
            )
            SwipeableLedgerRow(
                row = row,
                isPending = false,
                hideAmounts = hideAmounts,
                onClick = onClick,
                onDelete = onDelete,
                onConfirm = {},
            )
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
    }
}

@Composable
private fun PendingRowBlock(
    segment: LedgerSegment.Pending,
    hideAmounts: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val row = segment.row
    val shape = RoundedCornerShape(MoneyRadius.Pending)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.bgSurface)
            .padding(top = segment.topGap, bottom = segment.bottomGap),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 2.dp,
                    shape = shape,
                    ambientColor = colors.pendingShadow,
                    spotColor = colors.pendingShadow,
                )
                .clip(shape)
                .background(colors.pendingBg)
                .border(PendingBorderWidth, colors.pendingBorder, shape),
        ) {
            if (row.type == TransactionType.TRANSFER && row.toAccount != null) {
                TransferFanCardsBackground(
                    fromAccount = row.account,
                    toAccount = row.toAccount,
                    modifier = Modifier.matchParentSize(),
                )
            } else {
                SingleMiniCardBackground(
                    account = row.account,
                    rowCount = 1,
                    modifier = Modifier.matchParentSize(),
                )
            }
            SwipeableLedgerRow(
                row = row,
                isPending = true,
                hideAmounts = hideAmounts,
                onClick = onClick,
                onDelete = onDelete,
                onConfirm = onConfirm,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableLedgerRow(
    row: LedgerRowUi,
    isPending: Boolean,
    hideAmounts: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val currentOnDelete by rememberUpdatedState(onDelete)
    val currentOnConfirm by rememberUpdatedState(onConfirm)
    val dismissState = rememberSwipeToDismissBoxState()

    LaunchedEffect(dismissState.currentValue) {
        when (dismissState.currentValue) {
            SwipeToDismissBoxValue.EndToStart -> {
                currentOnDelete()
                dismissState.snapTo(SwipeToDismissBoxValue.Settled)
            }
            SwipeToDismissBoxValue.StartToEnd -> {
                if (isPending) currentOnConfirm()
                dismissState.snapTo(SwipeToDismissBoxValue.Settled)
            }
            SwipeToDismissBoxValue.Settled -> Unit
        }
    }

    val swipeDirection = dismissState.dismissDirection

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = isPending,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            when (swipeDirection) {
                SwipeToDismissBoxValue.StartToEnd -> if (isPending) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.pendingAccent)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = MoneyIcons.Check,
                            contentDescription = null,
                            tint = colors.onAccent,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = stringResource(R.string.ledger_swipe_confirm),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onAccent,
                        )
                    }
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.swipeDelete)
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Text(
                            text = stringResource(R.string.ledger_swipe_delete),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onAccent,
                        )
                    }
                }
                SwipeToDismissBoxValue.Settled -> Unit
            }
        },
        content = {
            val dragging = swipeDirection != SwipeToDismissBoxValue.Settled
            val rowBackground = when {
                dragging && isPending -> colors.pendingBg
                dragging -> colors.bgSurface
                else -> colors.bgSurface.copy(alpha = 0f)
            }
            LedgerRowForeground(
                row = row,
                isPending = isPending,
                hideAmounts = hideAmounts,
                onClick = onClick,
                modifier = Modifier.background(rowBackground),
            )
        },
    )
}

@Composable
private fun LedgerRowForeground(
    row: LedgerRowUi,
    isPending: Boolean,
    hideAmounts: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val haloColor = if (isPending) colors.pendingBg else colors.bgSurface
    val haloShadow = Shadow(color = haloColor, offset = Offset.Zero, blurRadius = 8f)

    val primaryLabel = when (row.type) {
        TransactionType.EXPENSE, TransactionType.INCOME -> row.categoryName ?: ledgerTypeLabel(row.type)
        else -> ledgerTypeLabel(row)
    }
    // Imported IOUs carry the person's name as their note; do not show it twice.
    val cleanNote = row.note?.trim().orEmpty().takeUnless { it.equals(row.personName, ignoreCase = true) }.orEmpty()
    val titleText = if (cleanNote.isNotEmpty()) {
        stringResource(R.string.ledger_title_with_note, primaryLabel, cleanNote)
    } else {
        primaryLabel
    }

    val timeText = row.occurredAt.format(TimeFormatter)
    val metaText = if (row.type == TransactionType.TRANSFER && row.toAccount != null) {
        stringResource(R.string.ledger_meta_transfer, timeText, row.account.name, row.toAccount.name)
    } else {
        stringResource(R.string.ledger_meta_account, timeText, row.account.name)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(MoneySize.LedgerRow)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = MoneySize.LedgerTextStart, end = RowEndPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = titleText,
                style = MoneyTheme.type.rowTitle.copy(shadow = haloShadow),
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = metaText,
                style = MoneyTheme.type.rowMeta.copy(shadow = haloShadow),
                color = colors.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = ledgerAmountText(row, hideAmounts),
                style = MoneyTheme.type.rowAmount,
                color = ledgerAmountColor(row.type),
                maxLines = 1,
            )
            if (isPending) {
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = ledgerSourceIcon(row.source),
                        contentDescription = null,
                        tint = colors.pendingInk,
                        modifier = Modifier.size(PendingSourceIconSize),
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(PendingBadgeCornerRadius))
                            .background(colors.pendingBadgeBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.ledger_pending_badge),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 11.sp,
                            color = colors.pendingInk,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SingleMiniCardBackground(
    account: LedgerAccountUi,
    rowCount: Int,
    modifier: Modifier = Modifier,
) {
    val maskColor = MoneyTheme.colors.inkPrimary
    val cardHeight = if (rowCount <= 1) {
        MiniCardSingleHeight
    } else {
        (MoneySize.LedgerRow * rowCount * 0.96f + 16.dp).coerceAtMost(MiniCardMaxHeight)
    }
    val cardWidth = if (rowCount <= 1) {
        MiniCardSingleWidth
    } else {
        cardHeight * MoneySize.CARD_ASPECT_RATIO
    }

    Box(
        modifier = modifier.cardHorizontalFade(maskColor),
        contentAlignment = Alignment.TopStart,
    ) {
        Box(
            modifier = Modifier
                .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                .offset(x = MiniCardLeftOffset, y = MiniCardTopOffset)
                .size(width = cardWidth, height = cardHeight)
                .graphicsLayer {
                    rotationZ = MoneySize.ROW_CARD_TILT_DEGREES
                    transformOrigin = TransformOrigin(0f, 0f)
                    alpha = SingleCardAlpha
                },
        ) {
            AccountCardFace(
                name = account.name,
                coverImagePath = account.coverImagePath,
                balanceText = null,
                compact = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun TransferFanCardsBackground(
    fromAccount: LedgerAccountUi,
    toAccount: LedgerAccountUi?,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val maskColor = colors.inkPrimary
    val cardShape = RoundedCornerShape(MoneyRadius.Tile)

    Box(
        modifier = modifier.cardHorizontalFade(maskColor),
        contentAlignment = Alignment.TopStart,
    ) {
        Box(
            modifier = Modifier
                .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                .offset(x = TransferBackLeftOffset, y = TransferBackTopOffset)
                .size(width = TransferBackWidth, height = TransferBackHeight)
                .graphicsLayer {
                    rotationZ = TransferBackTiltDegrees
                    transformOrigin = TransformOrigin(0f, 0f)
                    alpha = TransferBackAlpha
                },
        ) {
            AccountCardFace(
                name = fromAccount.name,
                coverImagePath = fromAccount.coverImagePath,
                balanceText = null,
                compact = true,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (toAccount != null) {
            Box(
                modifier = Modifier
                    .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                    .offset(x = TransferFrontLeftOffset, y = TransferFrontTopOffset)
                    .size(width = TransferFrontWidth, height = TransferFrontHeight)
                    .graphicsLayer {
                        rotationZ = MoneySize.ROW_CARD_TILT_DEGREES
                        transformOrigin = TransformOrigin(0f, 0f)
                        alpha = TransferFrontAlpha
                    },
            ) {
                AccountCardFace(
                    name = toAccount.name,
                    coverImagePath = toAccount.coverImagePath,
                    balanceText = null,
                    compact = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .border(1.dp, colors.onAccent.copy(alpha = 0.85f), cardShape),
                )
            }
        }
    }
}

/**
 * Clips the card layer to its container and fades it smoothly to transparent across the row:
 * solid from 0 to 40dp, 14% at 64dp, 5% at 30% width, and 0% from 60% width onwards.
 */
private fun Modifier.cardHorizontalFade(maskColor: Color): Modifier = this
    .clipToBounds()
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val width = size.width
        if (width > 0f) {
            val stopFull = (CardFadeFullEnd.toPx() / width).coerceIn(0f, 1f)
            val stopTextStart = (MoneySize.LedgerTextStart.toPx() / width).coerceIn(stopFull, 1f)
            val stopMid = CardFadeMidFraction.coerceAtLeast(stopTextStart)
            val stopClear = CardFadeClearFraction.coerceAtLeast(stopMid)
            drawRect(
                brush = Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0f to maskColor,
                        stopFull to maskColor,
                        stopTextStart to maskColor.copy(alpha = CardFadeTextStartAlpha),
                        stopMid to maskColor.copy(alpha = CardFadeMidAlpha),
                        stopClear to maskColor.copy(alpha = 0f),
                        1f to maskColor.copy(alpha = 0f),
                    ),
                ),
                blendMode = BlendMode.DstIn,
            )
        }
    }

/** Formats [row]'s amount with the sign rule for its [TransactionType] and [hideAmounts]. */
internal fun ledgerAmountText(row: LedgerRowUi, hideAmounts: Boolean): String = when (row.type) {
    TransactionType.EXPENSE,
    TransactionType.ADJUST_DOWN,
    TransactionType.LEND,
    TransactionType.REPAY,
    -> formatMoney(-row.amountSen, row.account.currency, hide = hideAmounts)
    TransactionType.INCOME,
    TransactionType.ADJUST_UP,
    TransactionType.COLLECT,
    TransactionType.BORROW,
    -> formatMoney(row.amountSen, row.account.currency, hide = hideAmounts, signed = true)
    TransactionType.TRANSFER -> formatMoney(row.amountSen, row.account.currency, hide = hideAmounts)
}

/** Text colour of a ledger amount by [TransactionType]. */
@Composable
internal fun ledgerAmountColor(type: TransactionType): Color {
    val colors = MoneyTheme.colors
    return when (type) {
        TransactionType.EXPENSE -> colors.inkPrimary
        TransactionType.INCOME -> colors.accentInk
        else -> colors.inkSecondary
    }
}

/** English fallback title for [type] when a row has no category. */
@Composable
internal fun ledgerTypeLabel(type: TransactionType): String = stringResource(
    when (type) {
        TransactionType.EXPENSE -> R.string.ledger_type_expense
        TransactionType.INCOME -> R.string.ledger_type_income
        TransactionType.TRANSFER -> R.string.ledger_type_transfer
        TransactionType.ADJUST_UP, TransactionType.ADJUST_DOWN -> R.string.ledger_type_adjustment
        TransactionType.LEND -> R.string.ledger_type_lend
        TransactionType.COLLECT -> R.string.ledger_type_collect
        TransactionType.BORROW -> R.string.ledger_type_borrow
        TransactionType.REPAY -> R.string.ledger_type_repay
    },
)

/** [ledgerTypeLabel] naming the person of an IOU, e.g. "Lent to Alex". */
@Composable
internal fun ledgerTypeLabel(row: LedgerRowUi): String {
    val person = row.personName ?: return ledgerTypeLabel(row.type)
    return when (row.type) {
        TransactionType.LEND -> stringResource(R.string.ious_entry_lend, person)
        TransactionType.COLLECT -> stringResource(R.string.ious_entry_collect, person)
        TransactionType.BORROW -> stringResource(R.string.ious_entry_borrow, person)
        TransactionType.REPAY -> stringResource(R.string.ious_entry_repay, person)
        else -> ledgerTypeLabel(row.type)
    }
}

/** Monochrome icon representing where a ledger entry came from. */
internal fun ledgerSourceIcon(source: EntrySource): ImageVector = when (source) {
    EntrySource.NOTIFICATION -> MoneyIcons.Bell
    EntrySource.SCREENSHOT -> MoneyIcons.Image
    EntrySource.RECEIPT -> MoneyIcons.Receipt
    EntrySource.VOICE -> MoneyIcons.Mic
    else -> MoneyIcons.Link
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun LedgerRowsPreview() {
    val ewallet = LedgerAccountUi("acc-ewallet", "E-wallet", null, "MYR")
    val savings = LedgerAccountUi("acc-savings", "Savings", null, "MYR")
    val sampleRows = listOf(
        LedgerRowUi(
            id = "p-1",
            type = TransactionType.EXPENSE,
            status = TransactionStatus.PENDING,
            source = EntrySource.NOTIFICATION,
            occurredAt = LocalDateTime.of(2026, 12, 20, 15, 20),
            amountSen = 950L,
            feeSen = 0L,
            categoryName = "Drinks",
            parentCategoryName = "Food & Drinks",
            categoryIconKey = "food",
            note = "Iced latte",
            account = ewallet,
            toAccount = null,
        ),
        LedgerRowUi(
            id = "e-1",
            type = TransactionType.EXPENSE,
            status = TransactionStatus.CONFIRMED,
            source = EntrySource.MANUAL,
            occurredAt = LocalDateTime.of(2026, 12, 20, 13, 7),
            amountSen = 1_320L,
            feeSen = 0L,
            categoryName = "Meals",
            parentCategoryName = "Food & Drinks",
            categoryIconKey = "food",
            note = "Chicken rice",
            account = ewallet,
            toAccount = null,
        ),
        LedgerRowUi(
            id = "e-2",
            type = TransactionType.EXPENSE,
            status = TransactionStatus.CONFIRMED,
            source = EntrySource.MANUAL,
            occurredAt = LocalDateTime.of(2026, 12, 20, 11, 15),
            amountSen = 400L,
            feeSen = 0L,
            categoryName = "Parking",
            parentCategoryName = "Transport",
            categoryIconKey = "transport",
            note = null,
            account = ewallet,
            toAccount = null,
        ),
        LedgerRowUi(
            id = "t-1",
            type = TransactionType.TRANSFER,
            status = TransactionStatus.CONFIRMED,
            source = EntrySource.MANUAL,
            occurredAt = LocalDateTime.of(2026, 12, 20, 9, 30),
            amountSen = 5_000L,
            feeSen = 0L,
            categoryName = null,
            parentCategoryName = null,
            categoryIconKey = null,
            note = null,
            account = savings,
            toAccount = ewallet,
        ),
    )

    MoneyTheme {
        Column(Modifier.background(MoneyTheme.colors.bgSurface)) {
            segmentDayRows(sampleRows).forEach { segment ->
                LedgerSegmentItem(
                    segment = segment,
                    hideAmounts = false,
                    onRowClick = {},
                    onDelete = {},
                    onConfirm = {},
                )
            }
        }
    }
}
