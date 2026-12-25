package com.itskxi.money.ui.split

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.PERSON_NAME_MAX
import com.itskxi.money.domain.cleanPersonName
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyMotion
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme

private val ChipMinHeight = 40.dp
private val AddButtonHeight = 52.dp

/**
 * Horizontal chip picker for adding a known person or expanding an inline name field for someone
 * new. When [people] is empty, the name input is shown directly without the chip row.
 *
 * @param people existing people offered as quick-pick chips.
 * @param onPickPerson called with the chosen person's id when a person chip is tapped.
 * @param onAddName called with a non-empty cleaned name when the new-person input is submitted.
 */
@Composable
fun PersonAdder(
    people: List<SplitPersonUi>,
    onPickPerson: (personId: String) -> Unit,
    onAddName: (name: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var addingNew by rememberSaveable { mutableStateOf(false) }
    var focusOnExpand by remember { mutableStateOf(false) }
    var nameInput by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (people.isEmpty()) {
            NewPersonInputRow(
                value = nameInput,
                onValueChange = { updated -> nameInput = updated.take(PERSON_NAME_MAX) },
                onAdd = { clean ->
                    onAddName(clean)
                    nameInput = ""
                },
                autoFocus = false,
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NewPersonChip(
                    expanded = addingNew,
                    onClick = {
                        val opening = !addingNew
                        addingNew = opening
                        focusOnExpand = opening
                        if (!opening) nameInput = ""
                    },
                )
                people.forEach { person ->
                    PersonChip(
                        name = person.name,
                        onClick = { onPickPerson(person.id) },
                    )
                }
            }

            AnimatedVisibility(
                visible = addingNew,
                enter = expandVertically(
                    animationSpec = tween(MoneyMotion.FAST_MILLIS, easing = MoneyMotion.Standard),
                ) + fadeIn(animationSpec = tween(MoneyMotion.FAST_MILLIS)),
                exit = shrinkVertically(
                    animationSpec = tween(MoneyMotion.FAST_MILLIS, easing = MoneyMotion.Standard),
                ) + fadeOut(animationSpec = tween(MoneyMotion.FAST_MILLIS)),
            ) {
                NewPersonInputRow(
                    value = nameInput,
                    onValueChange = { updated -> nameInput = updated.take(PERSON_NAME_MAX) },
                    onAdd = { clean ->
                        onAddName(clean)
                        nameInput = ""
                        addingNew = false
                        focusOnExpand = false
                    },
                    autoFocus = focusOnExpand,
                )
            }
        }
    }
}

/**
 * Inline name text field paired with an Add button, shared by [PersonAdder] and [PaidBackContent].
 *
 * @param value current text in the field.
 * @param onValueChange called when the user edits the name.
 * @param onAdd called with the cleaned name when Add or the keyboard Done key is pressed.
 * @param autoFocus requests focus when the row enters composition.
 */
@Composable
internal fun NewPersonInputRow(
    value: String,
    onValueChange: (String) -> Unit,
    onAdd: (String) -> Unit,
    autoFocus: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val focusRequester = remember { FocusRequester() }
    val cleaned = cleanPersonName(value)

    if (autoFocus) {
        LaunchedEffect(Unit) {
            try {
                focusRequester.requestFocus()
            } catch (_: IllegalStateException) {
                // Input detached before focus could be granted.
            }
        }
    }

    val submit = {
        val valid = cleanPersonName(value)
        if (valid != null) onAdd(valid)
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(stringResource(R.string.split_name_placeholder)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester),
        )
        Button(
            onClick = submit,
            enabled = cleaned != null,
            shape = RoundedCornerShape(MoneyRadius.Tile),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.onAccent,
            ),
            contentPadding = PaddingValues(horizontal = 18.dp),
            modifier = Modifier.height(AddButtonHeight),
        ) {
            Text(
                text = stringResource(R.string.split_add),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

/**
 * Circular initial avatar used in [SplitContent] and [PaidBackContent].
 *
 * @param name person's display name; its first non-whitespace character is uppercased as the label.
 * @param muted uses a subtle neutral fill (for "Me") instead of the accent tint.
 * @param size circle diameter; 28dp by default.
 */
@Composable
internal fun PersonAvatar(
    name: String,
    muted: Boolean = false,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString().orEmpty()
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (muted) colors.bgSubtle else colors.bgAccentSoft),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            fontSize = if (size >= 32.dp) 13.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (muted) colors.inkSecondary else colors.accentInk,
            maxLines = 1,
        )
    }
}

@Composable
private fun NewPersonChip(
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = ChipMinHeight)
            .clip(CircleShape)
            .background(if (expanded) colors.bgAccentSoft else colors.bgSubtle)
            .border(
                width = 1.dp,
                color = if (expanded) colors.accent else colors.borderHairline,
                shape = CircleShape,
            )
            .semantics { selected = expanded }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = MoneyIcons.Plus,
            contentDescription = null,
            tint = colors.accentInk,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = stringResource(R.string.split_new),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.accentInk,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun PersonChip(
    name: String,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = ChipMinHeight)
            .clip(CircleShape)
            .background(colors.bgSubtle)
            .border(1.dp, colors.borderHairline, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun PersonAdderChipsPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            PersonAdder(
                people = listOf(
                    SplitPersonUi("p1", "Alex", 2_000L),
                    SplitPersonUi("p2", "Mei", 0L),
                    SplitPersonUi("p3", "Sam", -500L),
                ),
                onPickPerson = {},
                onAddName = {},
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun PersonAdderEmptyPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            PersonAdder(
                people = emptyList(),
                onPickPerson = {},
                onAddName = {},
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
