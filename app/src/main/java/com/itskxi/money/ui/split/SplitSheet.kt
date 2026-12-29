package com.itskxi.money.ui.split

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.SplitProblem
import com.itskxi.money.domain.amountInputText
import com.itskxi.money.domain.formatSen
import com.itskxi.money.domain.parseAmountSen
import com.itskxi.money.domain.symbolOf
import com.itskxi.money.ui.HIDDEN_AMOUNT
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme

private val LoadingPlaceholderHeight = 320.dp
private val RowMinHeight = 52.dp
private val AvatarSize = 28.dp
private val AmountBoxWidth = 112.dp
private val AmountBoxMinHeight = 40.dp
private val RemoveButtonSize = 40.dp
private val SaveButtonHeight = 48.dp
private val TextActionMinHeight = 40.dp

/**
 * Modal bottom sheet for splitting an expense between the owner and one or more other people.
 * Dismissal after saving or undoing is driven by [SplitRoute].
 *
 * @param state current bill total, sharer rows, available people and validation problems.
 * @param hideAmounts masks every amount and disables inline amount inputs when true.
 * @param actions callbacks wired to [SplitViewModel] and sheet dismissal.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitSheet(state: SplitUiState, hideAmounts: Boolean, actions: SplitActions) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = actions.onDismiss,
        sheetState = sheetState,
        containerColor = MoneyTheme.colors.bgSurface,
    ) {
        SplitContent(
            state = state,
            hideAmounts = hideAmounts,
            actions = actions,
        )
    }
}

/**
 * Scrollable body of [SplitSheet], kept separate so screenshot tests can render it directly.
 *
 * @param state current split state; renders a blank fixed-height placeholder while loading.
 * @param hideAmounts masks amounts as "RM ***" and locks the share inputs when true.
 * @param actions callbacks for adding/removing people, editing shares, saving and undoing.
 */
@Composable
fun SplitContent(
    state: SplitUiState,
    hideAmounts: Boolean,
    actions: SplitActions,
    modifier: Modifier = Modifier,
) {
    if (state.loading) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(LoadingPlaceholderHeight),
        )
        return
    }

    val colors = MoneyTheme.colors
    val focusManager = LocalFocusManager.current
    val tooMuch = SplitProblem.TooMuch in state.problems
    val hasFixed = state.rows.any { it.fixed }

    Column(
        modifier = modifier
            .fillMaxWidth()
            // Before the scroll so the visible area stops at the keyboard and Save stays reachable.
            .imePadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.split_title),
                style = MoneyTheme.type.pageTitle,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatMoney(state.totalSen, hide = hideAmounts),
                style = MoneyTheme.type.rowAmount.copy(fontSize = 16.sp, lineHeight = 20.sp),
                color = colors.inkSecondary,
                maxLines = 1,
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            OwnerShareRow(
                ownSen = if (tooMuch) 0L else state.ownSen.coerceAtLeast(0L),
                tooMuch = tooMuch,
                hideAmounts = hideAmounts,
            )

            state.rows.forEach { row ->
                key(row.key) {
                    HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
                    SharerRow(
                        row = row,
                        hideAmounts = hideAmounts,
                        onSetAmount = { sen -> actions.onSetAmount(row.key, sen) },
                        onRemove = {
                            focusManager.clearFocus()
                            actions.onRemove(row.key)
                        },
                    )
                }
            }
        }

        if (hasFixed) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd,
            ) {
                TextButton(
                    onClick = {
                        focusManager.clearFocus()
                        actions.onSplitEqually()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = TextActionMinHeight),
                ) {
                    Text(
                        text = stringResource(R.string.split_equally),
                        color = colors.accentInk,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        PersonAdder(
            people = state.people,
            onPickPerson = actions.onAddPerson,
            onAddName = actions.onAddName,
        )

        if (tooMuch && state.rows.isNotEmpty()) {
            Text(
                text = stringResource(R.string.split_error_too_much),
                style = MoneyTheme.type.rowMeta.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
                color = colors.inkSecondary,
            )
        }

        Button(
            onClick = {
                focusManager.clearFocus()
                actions.onSave()
            },
            enabled = state.canSave,
            shape = RoundedCornerShape(MoneyRadius.Tile),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.onAccent,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(SaveButtonHeight),
        ) {
            Text(
                text = stringResource(R.string.split_save),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        if (state.wasSplit) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TextButton(
                    onClick = {
                        focusManager.clearFocus()
                        actions.onUnsplit()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = TextActionMinHeight),
                ) {
                    Text(
                        text = stringResource(R.string.split_undo),
                        color = colors.inkSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun OwnerShareRow(
    ownSen: Long,
    tooMuch: Boolean,
    hideAmounts: Boolean,
) {
    val colors = MoneyTheme.colors
    val meLabel = stringResource(R.string.split_me)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = RowMinHeight)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PersonAvatar(name = meLabel, muted = true, size = AvatarSize)
        Text(
            text = meLabel,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = formatMoney(ownSen, hide = hideAmounts),
            style = MoneyTheme.type.rowAmount.copy(fontSize = 15.sp, lineHeight = 18.sp),
            color = if (tooMuch) colors.inkMuted else colors.inkPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun SharerRow(
    row: SplitRowUi,
    hideAmounts: Boolean,
    onSetAmount: (Long?) -> Unit,
    onRemove: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val focusManager = LocalFocusManager.current
    var focused by remember(row.key) { mutableStateOf(false) }
    var draft by remember(row.key) { mutableStateOf(TextFieldValue("")) }

    val isEditing = focused && !hideAmounts
    val displayedValue = if (isEditing) {
        draft
    } else {
        TextFieldValue(formatSen(row.amountSen))
    }
    val textColor = when {
        isEditing -> colors.inkPrimary
        row.fixed -> colors.inkPrimary
        else -> colors.inkMuted
    }
    val fieldShape = RoundedCornerShape(10.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = RowMinHeight)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PersonAvatar(name = row.name, size = AvatarSize)
        Text(
            text = row.name,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp),
        )

        BasicTextField(
            value = displayedValue,
            onValueChange = { updated ->
                val textChanged = updated.text != displayedValue.text
                if (isEditing || textChanged) {
                    draft = updated
                }
                if (textChanged) {
                    val trimmed = updated.text.trim()
                    if (trimmed.isEmpty()) {
                        onSetAmount(null)
                    } else {
                        val sen = parseAmountSen(trimmed)
                        if (sen != null && sen >= 0L) {
                            onSetAmount(sen)
                        }
                    }
                }
            },
            enabled = !hideAmounts,
            singleLine = true,
            textStyle = MoneyTheme.type.rowAmount.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                textAlign = TextAlign.End,
            ),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = { focusManager.clearFocus() },
            ),
            modifier = Modifier
                .width(AmountBoxWidth)
                .defaultMinSize(minHeight = AmountBoxMinHeight)
                .onFocusChanged { focusState ->
                    val nowFocused = focusState.isFocused
                    if (nowFocused && !focused && !hideAmounts) {
                        val initial = if (row.amountSen > 0L) amountInputText(row.amountSen) else ""
                        draft = TextFieldValue(initial, TextRange(initial.length))
                    }
                    focused = nowFocused
                },
            decorationBox = { innerTextField ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = AmountBoxMinHeight)
                        .clip(fieldShape)
                        .background(if (hideAmounts) colors.bgSubtle else colors.bgCanvas)
                        .border(
                            width = if (isEditing) 1.5.dp else 1.dp,
                            color = if (isEditing) colors.accent else colors.borderHairline,
                            shape = fieldShape,
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!hideAmounts) {
                        Text(
                            text = symbolOf(Currencies.home),
                            style = MoneyTheme.type.rowMeta.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = colors.inkMuted,
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        if (hideAmounts) {
                            Text(
                                text = HIDDEN_AMOUNT,
                                style = MoneyTheme.type.rowAmount.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = colors.inkMuted,
                                maxLines = 1,
                            )
                        } else {
                            innerTextField()
                        }
                    }
                }
            },
        )

        IconButton(
            onClick = onRemove,
            modifier = Modifier.size(RemoveButtonSize),
        ) {
            Icon(
                imageVector = MoneyIcons.X,
                contentDescription = stringResource(R.string.split_remove_cd, row.name),
                tint = colors.inkMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun SplitNewPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            SplitContent(
                state = SplitUiState(
                    loading = false,
                    totalSen = 5_400L,
                    rows = emptyList(),
                    ownSen = 5_400L,
                    people = listOf(
                        SplitPersonUi("p1", "Alex", 2_000L),
                        SplitPersonUi("p2", "Mei", 0L),
                        SplitPersonUi("p3", "Sam", -500L),
                    ),
                    wasSplit = false,
                    problems = setOf(SplitProblem.NoPeople),
                ),
                hideAmounts = false,
                actions = SplitActions(),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun SplitFixedPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            SplitContent(
                state = SplitUiState(
                    loading = false,
                    totalSen = 5_400L,
                    rows = listOf(
                        SplitRowUi("p1", "Alex", 2_400L, fixed = true),
                        SplitRowUi("p2", "Mei", 1_500L, fixed = false),
                    ),
                    ownSen = 1_500L,
                    people = listOf(SplitPersonUi("p3", "Sam", 0L)),
                    wasSplit = true,
                    problems = emptySet(),
                ),
                hideAmounts = false,
                actions = SplitActions(),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun SplitTooMuchPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            SplitContent(
                state = SplitUiState(
                    loading = false,
                    totalSen = 5_400L,
                    rows = listOf(
                        SplitRowUi("p1", "Alex", 3_500L, fixed = true),
                        SplitRowUi("p2", "Mei", 2_500L, fixed = true),
                    ),
                    ownSen = -600L,
                    people = listOf(SplitPersonUi("p3", "Sam", 0L)),
                    wasSplit = false,
                    problems = setOf(SplitProblem.TooMuch),
                ),
                hideAmounts = false,
                actions = SplitActions(),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
