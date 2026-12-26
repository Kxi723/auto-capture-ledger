package com.itskxi.money.ui.split

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.PERSON_NAME_MAX
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyMotion
import com.itskxi.money.ui.theme.MoneyTheme

private val PersonRowMinHeight = 52.dp
private val AvatarSize = 32.dp

/**
 * Modal bottom sheet asking which person paid the owner back for an income entry.
 * Dismissal after picking is handled by [PaidBackRoute].
 *
 * @param people known people; those with a positive balance (owes the owner) are listed first.
 * @param hideAmounts masks owed amounts as "RM ***" when true.
 * @param onPick called with `(personId, name)` for an existing person, or `(null, name)` for someone new.
 * @param onDismiss closes the sheet when dismissed without choosing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaidBackSheet(
    people: List<SplitPersonUi>,
    hideAmounts: Boolean,
    onPick: (personId: String?, name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MoneyTheme.colors.bgSurface,
    ) {
        PaidBackContent(
            people = people,
            hideAmounts = hideAmounts,
            onPick = onPick,
        )
    }
}

/**
 * Scrollable body of [PaidBackSheet], kept separate so screenshot tests can render it directly.
 *
 * @param people known people; stably sorted so people who owe the owner appear first.
 * @param hideAmounts masks owed amounts as "RM ***" when true.
 * @param onPick called with `(id, name)` for a known person or `(null, name)` for a new name.
 */
@Composable
fun PaidBackContent(
    people: List<SplitPersonUi>,
    hideAmounts: Boolean,
    onPick: (personId: String?, name: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val orderedPeople = remember(people) {
        people.sortedBy { if (it.balanceSen > 0L) 0 else 1 }
    }
    var addingNew by rememberSaveable { mutableStateOf(false) }
    var focusOnExpand by remember { mutableStateOf(false) }
    var newName by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.split_paid_back_title),
            style = MoneyTheme.type.pageTitle,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (orderedPeople.isEmpty()) {
            NewPersonInputRow(
                value = newName,
                onValueChange = { updated -> newName = updated.take(PERSON_NAME_MAX) },
                onAdd = { clean -> onPick(null, clean) },
                autoFocus = false,
            )
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                orderedPeople.forEachIndexed { index, person ->
                    if (index > 0) {
                        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
                    }
                    PaidBackPersonRow(
                        person = person,
                        hideAmounts = hideAmounts,
                        onClick = { onPick(person.id, person.name) },
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
                SomeoneNewRow(
                    onClick = {
                        val opening = !addingNew
                        addingNew = opening
                        focusOnExpand = opening
                        if (!opening) newName = ""
                    },
                )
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
                    value = newName,
                    onValueChange = { updated -> newName = updated.take(PERSON_NAME_MAX) },
                    onAdd = { clean -> onPick(null, clean) },
                    autoFocus = focusOnExpand,
                )
            }
        }
    }
}

@Composable
private fun PaidBackPersonRow(
    person: SplitPersonUi,
    hideAmounts: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = PersonRowMinHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PersonAvatar(name = person.name, size = AvatarSize)
        Text(
            text = person.name,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (person.balanceSen > 0L) {
            Text(
                text = stringResource(
                    R.string.split_owes,
                    formatMoney(person.balanceSen, hide = hideAmounts),
                ),
                style = MoneyTheme.type.rowMeta.copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.accentInk,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SomeoneNewRow(onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = PersonRowMinHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(AvatarSize)
                .clip(CircleShape)
                .background(colors.bgSubtle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MoneyIcons.Plus,
                contentDescription = null,
                tint = colors.accentInk,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = stringResource(R.string.split_someone_new),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.accentInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun PaidBackPeoplePreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            PaidBackContent(
                people = listOf(
                    SplitPersonUi("p3", "Sam", 0L),
                    SplitPersonUi("p1", "Alex", 2_000L),
                    SplitPersonUi("p4", "Kai", -1_500L),
                    SplitPersonUi("p2", "Mei", 4_550L),
                ),
                hideAmounts = false,
                onPick = { _, _ -> },
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun PaidBackEmptyPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            PaidBackContent(
                people = emptyList(),
                hideAmounts = false,
                onPick = { _, _ -> },
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
