package com.itskxi.money.ui.ledger

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.itskxi.money.R
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.accounts.DefaultCardSkin
import com.itskxi.money.ui.accounts.LoneLogo
import com.itskxi.money.ui.accounts.loneLogoOf
import com.itskxi.money.ui.accounts.rememberCoverBitmap
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyMotion
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.panelSlice
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.tan
import kotlinx.coroutines.delay

private val TimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

private val RowEndPadding = 14.dp
private val CardLeft = 3.dp
private val CardTop = 2.dp
/** What a card leaves free on the right for the amounts. */
private val AmountRoom = 113.dp + MoneySize.PageSide * 2
private val TransferBackTop = 1.dp
private val TransferFrontTop = 18.dp

/** How much lower the front card is where the logo of the other one lies. */
private val TransferFrontDrop = 14.dp

/** How far the plate of a waiting entry stands out over its panel. */
private val PlateSides = 6.dp
private val PlateEnds = 2.dp
private val PlateLight = 20.dp
private val RowLine = 1.dp
private const val SINK_MILLIS = 350

private const val CARDS_ALPHA = 0.52f

/** On the dark look the same card needs more of itself to be seen. */
private const val DARK_CARDS_ALPHA = 0.60f
private const val TRANSFER_BACK_TILT_DEGREES = 1.5f

/** How strong a card is behind the words, after them, and next to the amounts. */
private const val CARD_BEHIND_WORDS = 0.48f
private const val CARD_AFTER_WORDS = 0.80f
private const val CARD_WORDS_END = 0.20f
private const val CARD_AFTER_WORDS_AT = 0.46f
private const val CARD_END_STRENGTH = 0.50f

/** Size of a lone logo against the one on the card: large, but with less of it cut off by the end of the row. */
private const val LOGO_SCALE = 0.73f

/** Least room between the top edge of the card and a lone logo. */
private val LogoTopGap = 4.dp
private const val MaxMergedGroupRows = 3

/**
 * One renderable block inside a day section. Consecutive non-transfer rows from the same account are grouped into [AccountGroup] so they share one scaled tilted card background.
 */
internal sealed interface LedgerSegment {
    /** Stable key for LazyColumn item reuse. */
    val key: String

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
 * Splits one day's rows into render segments, merging up to [MaxMergedGroupRows] consecutive non-transfer rows that
 * belong to the same account. Entries that wait stay among the others, so nothing moves when one is confirmed.
 *
 * @param rows one day's rows in display order (newest first).
 * @return segments ready to emit into a LazyColumn.
 */
internal fun segmentDayRows(rows: List<LedgerRowUi>): List<LedgerSegment> {
    val segments = mutableListOf<LedgerSegment>()
    for (row in rows) {
        val previous = segments.lastOrNull()
        when {
            row.type == TransactionType.TRANSFER -> segments += LedgerSegment.Transfer(row)
            previous is LedgerSegment.AccountGroup && previous.account.id == row.account.id && previous.rows.size < MaxMergedGroupRows ->
                segments[segments.lastIndex] = previous.copy(rows = previous.rows + row)
            else -> segments += LedgerSegment.AccountGroup(account = row.account, rows = listOf(row))
        }
    }
    return segments
}

/**
 * Renders one [LedgerSegment], a part of the panel of its day.
 *
 * @param segment pre-grouped block of one or more rows.
 * @param firstOfDay true for the part with the upper end of the panel.
 * @param lastOfDay true for the part with its lower end.
 * @param hideAmounts true when every amount should render as "RM ***".
 * @param onRowClick called when the user taps a row to open its detail sheet.
 */
@Composable
internal fun LedgerSegmentItem(
    segment: LedgerSegment,
    hideAmounts: Boolean,
    onRowClick: (LedgerRowUi) -> Unit,
    modifier: Modifier = Modifier,
    firstOfDay: Boolean = false,
    lastOfDay: Boolean = false,
) {
    val rows = when (segment) {
        is LedgerSegment.AccountGroup -> segment.rows
        is LedgerSegment.Transfer -> listOf(segment.row)
    }
    val cards: @Composable (Modifier) -> Unit = { place ->
        when (segment) {
            is LedgerSegment.AccountGroup -> SingleMiniCardBackground(segment.account, rows.size, place)
            is LedgerSegment.Transfer -> TransferFanCardsBackground(segment.row.account, segment.row.toAccount, place)
        }
    }
    val shape = sliceShape(firstOfDay, lastOfDay)
    val waiting = rows.any { it.isPending }
    // Stays on top until a plate has sunk.
    var lifted by remember { mutableStateOf(waiting) }
    LaunchedEffect(waiting) {
        if (!waiting) delay(SINK_MILLIS.toLong())
        lifted = waiting
    }
    Box(
        modifier
            // The light of a plate falls on the rows around it too.
            .zIndex(if (waiting || lifted) 1f else 0f)
            .fillMaxWidth()
            .padding(horizontal = MoneySize.PageSide)
            .panelSlice(firstOfDay, lastOfDay),
    ) {
        cards(Modifier.matchParentSize().clip(shape))
        Column(Modifier.fillMaxWidth()) {
            rows.forEachIndexed { index, row ->
                key(row.id) {
                    Box {
                        // Nothing plays when the page opens; a plate only sinks back once its entry is confirmed.
                        androidx.compose.animation.AnimatedVisibility(
                            visible = row.isPending,
                            enter = EnterTransition.None,
                            exit = fadeOut(tween(SINK_MILLIS)) + scaleOut(tween(SINK_MILLIS, easing = MoneyMotion.Standard), targetScale = 0.965f),
                            // With room for its light: while it fades, nothing outside of this is drawn.
                            modifier = Modifier.matchParentSize().larger(PlateSides + PlateLight, PlateEnds + PlateLight),
                        ) {
                            WaitingPlate(rows.size, top = (MoneySize.LedgerRow + RowLine) * index, cards)
                        }
                        LedgerRowForeground(row, hideAmounts, onClick = { onRowClick(row) })
                    }
                    val next = rows.getOrNull(index + 1)
                    if (next != null || !lastOfDay) RowDivider(hidden = row.isPending || next?.isPending == true)
                }
            }
        }
    }
}

private fun sliceShape(first: Boolean, last: Boolean): Shape {
    val top = if (first) MoneyRadius.Panel else 0.dp
    val bottom = if (last) MoneyRadius.Panel else 0.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

/** Lets this element stand out over its place by [sides] and [ends]. */
private fun Modifier.larger(sides: Dp, ends: Dp): Modifier = layout { measurable, constraints ->
    val x = sides.roundToPx()
    val y = ends.roundToPx()
    val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth + x * 2, constraints.maxHeight + y * 2))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(-x, -y) }
}

/**
 * What lies under an entry that waits for a look: a plate over the panel, lit from below in four colours. The [cards]
 * behind the rows run on inside it, which is why it has to know where among the [rows] it lies.
 */
@Composable
private fun WaitingPlate(rows: Int, top: Dp, cards: @Composable (Modifier) -> Unit) {
    Box(Modifier.fillMaxSize().padding(PlateLight).pendingLight(MoneyRadius.Plate)) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(MoneyRadius.Plate)).background(MoneyTheme.colors.plate)) {
            cards(
                Modifier.layout { measurable, constraints ->
                    val x = PlateSides.roundToPx()
                    val height = ((MoneySize.LedgerRow + RowLine) * rows).roundToPx()
                    val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth - x * 2, height))
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(x, (PlateEnds - top).roundToPx()) }
                },
            )
        }
    }
}

/** Between the rows of a day, from where the text starts. */
@Composable
private fun RowDivider(hidden: Boolean) {
    HorizontalDivider(
        modifier = Modifier.padding(start = MoneySize.LedgerTextStart),
        thickness = RowLine,
        color = if (hidden) Color.Transparent else MoneyTheme.colors.borderHairline,
    )
}

@Composable
private fun LedgerRowForeground(
    row: LedgerRowUi,
    hideAmounts: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val pendingLabel = stringResource(R.string.ledger_pending_badge)
    val haloShadow = Shadow(color = colors.bgSurface, offset = Offset.Zero, blurRadius = 8f)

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
    val metaText = if (row.type == TransactionType.WRITE_OFF) {
        timeText
    } else if (row.type == TransactionType.TRANSFER && row.toAccount != null) {
        stringResource(R.string.ledger_meta_transfer, timeText, row.account.name, row.toAccount.name)
    } else {
        stringResource(R.string.ledger_meta_account, timeText, row.account.name)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(MoneySize.LedgerRow)
            .clickable(role = Role.Button, onClick = onClick)
            // The plate says it to the eye only.
            .then(if (row.isPending) Modifier.semantics { stateDescription = pendingLabel } else Modifier)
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

        Text(
            text = ledgerAmountText(row, hideAmounts),
            style = MoneyTheme.type.rowAmount,
            color = ledgerAmountColor(row.type),
            maxLines = 1,
        )
    }
}

/** One tilted card behind the [rowCount] rows of an account. */
@Composable
private fun SingleMiniCardBackground(
    account: LedgerAccountUi,
    rowCount: Int,
    modifier: Modifier = Modifier,
) {
    Box(modifier.cardLayer()) {
        TiltedCard(account, CardTop, MoneySize.ROW_CARD_TILT_DEGREES, inSight = MoneySize.LedgerRow * rowCount - CardTop)
    }
}

/** The card the money leaves, with the card it goes to fanned out over it and hiding what it covers. */
@Composable
private fun TransferFanCardsBackground(
    fromAccount: LedgerAccountUi,
    toAccount: LedgerAccountUi?,
    modifier: Modifier = Modifier,
) {
    Box(modifier.cardLayer()) {
        TiltedCard(fromAccount, TransferBackTop, TRANSFER_BACK_TILT_DEGREES, inSight = (if (toAccount == null) MoneySize.LedgerRow else TransferFrontTop + TransferFrontDrop) - TransferBackTop)
        if (toAccount != null) {
            TiltedCard(toAccount, TransferFrontTop, MoneySize.ROW_CARD_TILT_DEGREES, inSight = MoneySize.LedgerRow - TransferFrontTop, edge = MoneyTheme.colors.onAccent)
        }
    }
}

/**
 * The face of [account]'s card without its name, which the row says already. It is as wide as the amounts allow and
 * shows its upper part, where most cards carry their mark. When the photo is a logo alone on one colour, the logo
 * moves up to where the card is [inSight], but never over its top edge.
 */
@Composable
private fun TiltedCard(account: LedgerAccountUi, top: Dp, tilt: Float, inSight: Dp, edge: Color? = null) {
    val photo = rememberCoverBitmap(account.coverImagePath)
    val logo = if (photo != null) loneLogoOf(account.coverImagePath) else null
    val shape = RoundedCornerShape(MoneyRadius.Tile)
    val width = LocalConfiguration.current.screenWidthDp.dp - AmountRoom
    val height = width / MoneySize.CARD_ASPECT_RATIO
    // The card slopes down to the right, so less of it is in sight there.
    val room = inSight - width / 2 * tan(Math.toRadians(tilt.toDouble())).toFloat()
    Box(
        Modifier
            .wrapContentSize(align = Alignment.TopStart, unbounded = true)
            .offset(x = CardLeft, y = top)
            .size(width = width, height = height)
            .graphicsLayer {
                rotationZ = tilt
                transformOrigin = TransformOrigin(0f, 0f)
            }
            .clip(shape)
            .drawBehind {
                if (photo == null) drawRect(DefaultCardSkin.brush(size.width, size.height))
                if (photo != null && logo != null) drawLoneLogo(photo, logo, room.toPx().coerceAtMost(size.height))
            }
            .then(if (edge != null) Modifier.border(1.dp, edge, shape) else Modifier),
    ) {
        if (photo != null && logo == null) Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

/** The colour of the card and its logo, in the middle of the top [room] pixels or, when it is higher than that, from the top on. */
private fun DrawScope.drawLoneLogo(photo: ImageBitmap, logo: LoneLogo, room: Float) {
    drawRect(Color(logo.around))
    val from = IntOffset((logo.left * photo.width).toInt(), (logo.top * photo.height).toInt())
    val part = IntSize(((logo.right - logo.left) * photo.width).toInt(), ((logo.bottom - logo.top) * photo.height).toInt())
    val scale = size.width / photo.width * LOGO_SCALE
    val shown = IntSize((part.width * scale).roundToInt(), (part.height * scale).roundToInt())
    val at = IntOffset(((size.width - shown.width) / 2f).roundToInt(), maxOf((room - shown.height) / 2f, LogoTopGap.toPx()).roundToInt())
    drawImage(photo, from, part, at, shown, filterQuality = FilterQuality.High)
}

/**
 * Keeps the cards inside their rows and makes them faint together, so that one card never shines through another:
 * least behind the words, which have to stay readable, and most right after them.
 */
@Composable
private fun Modifier.cardLayer(): Modifier {
    val mask = MoneyTheme.colors.shade
    val layerAlpha = if (MoneyTheme.colors.isDark) DARK_CARDS_ALPHA else CARDS_ALPHA
    return clipToBounds()
        .graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
            alpha = layerAlpha
        }
        .drawWithContent {
            drawContent()
            if (size.width > 0f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to mask.copy(alpha = CARD_BEHIND_WORDS),
                        CARD_WORDS_END to mask.copy(alpha = CARD_BEHIND_WORDS),
                        CARD_AFTER_WORDS_AT to mask.copy(alpha = CARD_AFTER_WORDS),
                        1f to mask.copy(alpha = CARD_END_STRENGTH),
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
}

/** Formats [row]'s amount with the sign rule for its [TransactionType] and [hideAmounts]. */
internal fun ledgerAmountText(row: LedgerRowUi, hideAmounts: Boolean): String = when (row.type) {
    TransactionType.EXPENSE,
    TransactionType.ADJUST_DOWN,
    TransactionType.LEND,
    TransactionType.REPAY,
    TransactionType.WRITE_OFF,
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
        TransactionType.EXPENSE, TransactionType.WRITE_OFF -> colors.expense
        TransactionType.INCOME -> colors.income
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
        TransactionType.WRITE_OFF -> R.string.ledger_type_write_off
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
        TransactionType.WRITE_OFF -> stringResource(R.string.ious_entry_write_off, person)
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
                )
            }
        }
    }
}
