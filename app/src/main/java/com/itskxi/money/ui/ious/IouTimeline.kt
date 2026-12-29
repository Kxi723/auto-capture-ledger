package com.itskxi.money.ui.ious

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.iouTypeOptions
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDateTime

private val HeaderMinHeight = 56.dp
private val HeaderButtonSize = 48.dp
private val HeaderIconSize = 20.dp
private val FooterButtonHeight = 44.dp
private val BubbleMinWidth = 136.dp
private const val BubbleMaxWidthFraction = 0.78f

/**
 * One person's chat-style IOU timeline: header with name and balance, scrollable bubbles from
 * oldest to newest (anchored at the bottom), and two quick-action buttons at the bottom.
 *
 * @param person the person whose timeline is shown.
 * @param hideAmounts true when amounts are masked as "RM ***".
 * @param onBack returns to the people list.
 * @param onEditPerson opens the edit-person sheet.
 * @param onEditEntry opens the form sheet in edit mode for the tapped bubble.
 * @param onAddWithType opens the form sheet preselected for this person and entry type.
 */
@Composable
fun IouTimeline(
    person: IouPersonUi,
    hideAmounts: Boolean,
    onBack: () -> Unit,
    onEditPerson: () -> Unit,
    onEditEntry: (IouEntryUi) -> Unit,
    onAddWithType: (TransactionType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val actions = remember(person.balanceSen) { iouTypeOptions(person.balanceSen) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        IouTimelineHeader(
            person = person,
            hideAmounts = hideAmounts,
            onBack = onBack,
            onEditPerson = onEditPerson,
        )

        if (person.entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.ious_timeline_empty),
                    fontSize = 14.5.sp,
                    color = colors.inkMuted,
                )
            }
        } else {
            val listState = rememberLazyListState()
            var initialized by remember(person.id) { mutableStateOf(false) }
            var previousCount by remember(person.id) { mutableIntStateOf(person.entries.size) }

            LaunchedEffect(person.id, person.entries.size) {
                val bottomIndex = person.entries.size
                if (!initialized) {
                    listState.scrollToItem(bottomIndex)
                    initialized = true
                } else if (person.entries.size > previousCount) {
                    listState.animateScrollToItem(bottomIndex)
                }
                previousCount = person.entries.size
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val maxBubbleWidth = maxWidth * BubbleMaxWidthFraction
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(person.entries, key = { it.id }) { entry ->
                        IouChatBubbleRow(
                            entry = entry,
                            hideAmounts = hideAmounts,
                            maxBubbleWidth = maxBubbleWidth,
                            onClick = { onEditEntry(entry) },
                        )
                    }
                    item(key = "bottom-anchor") {
                        Spacer(Modifier.height(1.dp))
                    }
                }
            }
        }

        IouTimelineFooter(
            primaryType = actions[0],
            secondaryType = actions[1],
            onSelectType = onAddWithType,
        )
    }
}

@Composable
private fun IouTimelineHeader(
    person: IouPersonUi,
    hideAmounts: Boolean,
    onBack: () -> Unit,
    onEditPerson: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val subtitleColor = when {
        person.balanceSen > 0L -> colors.accentInk
        person.balanceSen < 0L -> colors.inkSecondary
        else -> colors.inkMuted
    }

    Column(modifier = Modifier.fillMaxWidth().background(colors.bgSurface)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = HeaderMinHeight)
                .padding(horizontal = 4.dp, vertical = 4.dp),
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

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 2.dp),
            ) {
                Text(
                    text = person.name,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 20.sp,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = iouPersonBalanceText(person.balanceSen, hideAmounts),
                    style = MoneyTheme.type.dayHeader.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onEditPerson,
                modifier = Modifier.size(HeaderButtonSize),
            ) {
                Icon(
                    imageVector = MoneyIcons.Edit,
                    contentDescription = stringResource(R.string.ious_edit_person_cd),
                    tint = colors.inkSecondary,
                    modifier = Modifier.size(HeaderIconSize),
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
    }
}

@Composable
private fun IouChatBubbleRow(
    entry: IouEntryUi,
    hideAmounts: Boolean,
    maxBubbleWidth: Dp,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val isOut = entry.isOut
    val bubbleShape = if (isOut) {
        RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp)
    } else {
        RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 16.dp)
    }
    val containerColor = if (isOut) colors.accent else colors.bgSurface
    val primaryColor = if (isOut) colors.onAccent else colors.inkPrimary
    val labelColor = if (isOut) colors.onAccent.copy(alpha = 0.85f) else colors.inkSecondary
    val noteColor = if (isOut) colors.onAccent.copy(alpha = 0.92f) else colors.inkSecondary
    val metaColor = if (isOut) colors.onAccent.copy(alpha = 0.78f) else colors.inkMuted
    val dateText = entry.occurredAt.format(IouDateFormatter)
    val metaText = if (entry.accountName.isNotBlank()) {
        stringResource(R.string.ious_meta_sep, dateText, entry.accountName)
    } else {
        dateText
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isOut) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = BubbleMinWidth, max = maxBubbleWidth)
                .shadow(
                    elevation = 1.dp,
                    shape = bubbleShape,
                    ambientColor = colors.shade.copy(alpha = 0.06f),
                    spotColor = colors.shade.copy(alpha = 0.06f),
                )
                .clip(bubbleShape)
                .background(containerColor)
                .then(
                    if (!isOut) {
                        Modifier.border(1.dp, colors.borderHairline, bubbleShape)
                    } else {
                        Modifier
                    },
                )
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 13.dp, vertical = 10.dp),
        ) {
            Text(
                text = iouEntryTypeLabel(entry.type),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 14.sp,
                color = labelColor,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = formatMoney(entry.amountSen, hide = hideAmounts),
                style = MoneyTheme.type.rowAmount.copy(fontSize = 17.sp, lineHeight = 21.sp),
                color = primaryColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!entry.note.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = entry.note,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    color = noteColor,
                )
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = metaText,
                style = MoneyTheme.type.rowMeta.copy(fontSize = 11.sp, lineHeight = 14.sp),
                color = metaColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun IouTimelineFooter(
    primaryType: TransactionType,
    secondaryType: TransactionType,
    onSelectType: (TransactionType) -> Unit,
) {
    val colors = MoneyTheme.colors
    val buttonShape = RoundedCornerShape(MoneyRadius.Tile)

    Column(modifier = Modifier.fillMaxWidth().background(colors.bgSurface)) {
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { onSelectType(primaryType) },
                shape = buttonShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(FooterButtonHeight),
            ) {
                Text(
                    text = iouActionTypeLabel(primaryType, listOf(primaryType, secondaryType)),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            OutlinedButton(
                onClick = { onSelectType(secondaryType) },
                shape = buttonShape,
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = colors.bgSubtle,
                    contentColor = colors.inkPrimary,
                ),
                border = BorderStroke(1.dp, colors.borderStrong),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(FooterButtonHeight),
            ) {
                Text(
                    text = iouActionTypeLabel(secondaryType, listOf(primaryType, secondaryType)),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun IouTimelineOwesYouPreview() {
    val alex = IouPersonUi(
        id = "p-alex",
        name = "Alex",
        balanceSen = 2_576L,
        entries = listOf(
            IouEntryUi(
                id = "e-1",
                type = TransactionType.LEND,
                occurredAt = LocalDateTime.of(2026, 12, 12, 13, 15),
                amountSen = 3_500L,
                accountId = "acc-ewallet",
                accountName = "E-wallet",
                note = "Group lunch split",
            ),
            IouEntryUi(
                id = "e-2",
                type = TransactionType.COLLECT,
                occurredAt = LocalDateTime.of(2026, 12, 15, 18, 40),
                amountSen = 2_000L,
                accountId = "acc-savings",
                accountName = "Savings",
                note = null,
            ),
            IouEntryUi(
                id = "e-3",
                type = TransactionType.LEND,
                occurredAt = LocalDateTime.of(2026, 12, 20, 11, 20),
                amountSen = 1_076L,
                accountId = "acc-ewallet",
                accountName = "E-wallet",
                note = "Coffee and parking",
            ),
        ),
    )
    MoneyTheme {
        IouTimeline(
            person = alex,
            hideAmounts = false,
            onBack = {},
            onEditPerson = {},
            onEditEntry = {},
            onAddWithType = {},
        )
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun IouTimelineYouOwePreview() {
    val mei = IouPersonUi(
        id = "p-mei",
        name = "Mei",
        balanceSen = -2_000L,
        entries = listOf(
            IouEntryUi(
                id = "e-1",
                type = TransactionType.BORROW,
                occurredAt = LocalDateTime.of(2026, 12, 18, 19, 10),
                amountSen = 2_000L,
                accountId = "acc-savings",
                accountName = "Savings",
                note = "Concert parking",
            ),
        ),
    )
    MoneyTheme {
        IouTimeline(
            person = mei,
            hideAmounts = false,
            onBack = {},
            onEditPerson = {},
            onEditEntry = {},
            onAddWithType = {},
        )
    }
}
