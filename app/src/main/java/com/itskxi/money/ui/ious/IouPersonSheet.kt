package com.itskxi.money.ui.ious

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.PERSON_NAME_MAX
import com.itskxi.money.domain.cleanPersonName
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme

private val SaveButtonHeight = 48.dp
private val RowMinHeight = 48.dp
private val RemoveButtonMinHeight = 40.dp
private val MergeAvatarSize = 32.dp

/**
 * Modal bottom sheet for renaming a person, merging them into someone else, or removing them
 * when they have no entries.
 *
 * @param person person being edited.
 * @param otherPeople everyone else on the list, offered as merge targets.
 * @param hideAmounts true when amounts are masked as "****".
 * @param onRename saves a new name for [person].
 * @param onMerge moves every entry of [person] to the chosen target after confirmation.
 * @param onDeletePerson removes [person] (only available when their timeline is empty).
 * @param onDismiss closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IouPersonSheet(
    person: IouPersonUi,
    otherPeople: List<IouPersonUi>,
    hideAmounts: Boolean,
    onRename: (personId: String, name: String) -> Unit,
    onMerge: (fromId: String, intoId: String) -> Unit,
    onDeletePerson: (personId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MoneyTheme.colors.bgSurface,
    ) {
        IouPersonSheetContent(
            person = person,
            otherPeople = otherPeople,
            hideAmounts = hideAmounts,
            onRename = { id, newName ->
                onRename(id, newName)
                onDismiss()
            },
            onMerge = { fromId, intoId ->
                onMerge(fromId, intoId)
                onDismiss()
            },
            onDeletePerson = { id ->
                onDeletePerson(id)
                onDismiss()
            },
        )
    }
}

/**
 * Scrollable sheet body shared by [IouPersonSheet] and screenshot tests.
 *
 * @param person person being edited.
 * @param otherPeople other people that [person] can be merged into.
 * @param hideAmounts true while amounts are masked.
 * @param onRename called with the person's id and the entered name.
 * @param onMerge called after confirming a merge target.
 * @param onDeletePerson called when Remove person is tapped (only shown with no entries).
 */
@Composable
fun IouPersonSheetContent(
    person: IouPersonUi,
    otherPeople: List<IouPersonUi>,
    hideAmounts: Boolean,
    onRename: (personId: String, name: String) -> Unit,
    onMerge: (fromId: String, intoId: String) -> Unit,
    onDeletePerson: (personId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    var name by rememberSaveable(person.id) { mutableStateOf(person.name) }
    var mergeExpanded by rememberSaveable(person.id) { mutableStateOf(false) }
    var mergeTarget by remember { mutableStateOf<IouPersonUi?>(null) }

    val cleanedName = cleanPersonName(name)
    val canSaveName = cleanedName != null && cleanedName != person.name

    Column(
        modifier = modifier
            .fillMaxWidth()
            // Before the scroll, so the visible area ends at the keyboard and Save can be reached.
            .imePadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(R.string.ious_person_edit_title),
            style = MoneyTheme.type.pageTitle,
            color = colors.inkPrimary,
        )

        OutlinedTextField(
            value = name,
            onValueChange = { updated ->
                if (updated.length <= PERSON_NAME_MAX) name = updated
            },
            label = { Text(stringResource(R.string.ious_form_name_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = { onRename(person.id, name) },
            enabled = canSaveName,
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
                text = stringResource(R.string.ious_person_save_name),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        if (otherPeople.isNotEmpty()) {
            val containerShape = RoundedCornerShape(MoneyRadius.Tile)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(containerShape)
                    .background(colors.bgCanvas)
                    .border(1.dp, colors.borderHairline, containerShape),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = RowMinHeight)
                        .clickable(role = Role.Button) { mergeExpanded = !mergeExpanded }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.ious_person_merge),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (mergeExpanded) MoneyIcons.ChevronUp else MoneyIcons.ChevronDown,
                        contentDescription = null,
                        tint = colors.inkMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }

                if (mergeExpanded) {
                    otherPeople.forEach { target ->
                        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
                        MergeTargetRow(
                            target = target,
                            hideAmounts = hideAmounts,
                            onClick = { mergeTarget = target },
                        )
                    }
                }
            }
        }

        if (person.entries.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TextButton(
                    onClick = { onDeletePerson(person.id) },
                    modifier = Modifier.defaultMinSize(minHeight = RemoveButtonMinHeight),
                ) {
                    Text(
                        text = stringResource(R.string.ious_person_remove),
                        color = colors.swipeDelete,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    val confirming = mergeTarget
    if (confirming != null) {
        AlertDialog(
            onDismissRequest = { mergeTarget = null },
            containerColor = colors.bgSurface,
            title = {
                Text(
                    text = stringResource(
                        R.string.ious_person_merge_title,
                        person.name,
                        confirming.name,
                    ),
                    color = colors.inkPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.ious_person_merge_body, confirming.name),
                    color = colors.inkSecondary,
                )
            },
            dismissButton = {
                TextButton(onClick = { mergeTarget = null }) {
                    Text(
                        text = stringResource(R.string.ious_person_cancel),
                        color = colors.inkSecondary,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        mergeTarget = null
                        onMerge(person.id, confirming.id)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.ious_person_merge_confirm),
                        color = colors.accentInk,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        )
    }
}

@Composable
private fun MergeTargetRow(
    target: IouPersonUi,
    hideAmounts: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val balanceColor = when {
        target.balanceSen > 0L -> colors.accentInk
        target.balanceSen < 0L -> colors.inkSecondary
        else -> colors.inkMuted
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = RowMinHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(MergeAvatarSize)
                .clip(CircleShape)
                .background(colors.bgAccentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = target.initial,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = colors.accentInk,
            )
        }
        Text(
            text = target.name,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = iouPersonBalanceText(target.balanceSen, hideAmounts),
            style = MoneyTheme.type.rowMeta.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            color = balanceColor,
            maxLines = 1,
        )
    }
}

@Preview(widthDp = 384, heightDp = 520, showBackground = true)
@Composable
private fun IouPersonSheetPreview() {
    val alex = IouPersonUi("p1", "Alex", 2_576L, emptyList())
    val others = listOf(
        IouPersonUi("p2", "Mei", -2_000L, emptyList()),
        IouPersonUi("p3", "Sam", 0L, emptyList()),
    )
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            IouPersonSheetContent(
                person = alex,
                otherPeople = others,
                hideAmounts = false,
                onRename = { _, _ -> },
                onMerge = { _, _ -> },
                onDeletePerson = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
