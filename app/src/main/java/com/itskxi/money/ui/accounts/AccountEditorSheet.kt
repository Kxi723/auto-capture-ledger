package com.itskxi.money.ui.accounts

import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.ACCOUNT_NAME_MAX
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountProblem
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.parseAmountSen
import com.itskxi.money.domain.problems
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.CardSkin
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme

private val SwatchWidth = 48.dp
private val SwatchHeight = 34.dp
private val SwatchCornerRadius = 9.dp
private val SwatchRingCornerRadius = 11.dp
private val SaveButtonHeight = 48.dp
private const val PreviewCardWidthFraction = 0.60f

/**
 * Returns a launcher for the system single-image photo picker, or a no-op lambda in preview
 * environments where no [LocalActivityResultRegistryOwner] is present.
 */
@Composable
internal fun rememberImagePickerLauncher(onPicked: (Uri) -> Unit): () -> Unit {
    if (LocalActivityResultRegistryOwner.current == null) return {}
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) onPicked(uri)
    }
    return {
        launcher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }
}

/**
 * Modal bottom sheet for creating a new account or editing an existing one.
 *
 * @param existing account being edited, or null to create a new account.
 * @param onCreate saves a newly created account with its opening balance and optional cover URI.
 * @param onUpdate saves edits to an existing account.
 * @param onArchive archives the edited account after user confirmation.
 * @param onChangeCover immediately replaces the edited account's cover photo.
 * @param onRemoveCover removes the edited account's cover photo and returns to its preset skin.
 * @param onDismiss closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountEditorSheet(
    existing: AccountCardUi?,
    onCreate: (draft: AccountDraft, openingBalanceSen: Long, coverUri: Uri?) -> Unit,
    onUpdate: (accountId: String, draft: AccountDraft) -> Unit,
    onArchive: (accountId: String) -> Unit,
    onChangeCover: (accountId: String, source: Uri) -> Unit,
    onRemoveCover: (accountId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MoneyTheme.colors.bgSurface,
    ) {
        AccountEditorContent(
            existing = existing,
            onCreate = { draft, openingSen, coverUri ->
                onCreate(draft, openingSen, coverUri)
                onDismiss()
            },
            onUpdate = { id, draft ->
                onUpdate(id, draft)
                onDismiss()
            },
            onArchive = { id ->
                onArchive(id)
                onDismiss()
            },
            onChangeCover = onChangeCover,
            onRemoveCover = onRemoveCover,
        )
    }
}

/**
 * Scrollable form body shared by [AccountEditorSheet] and screenshot tests.
 *
 * @param existing account being edited, or null when creating a new account.
 * @param onCreate called when Save is tapped in create mode with valid inputs.
 * @param onUpdate called when Save is tapped in edit mode with valid inputs.
 * @param onArchive called after the user confirms archiving in edit mode.
 * @param onChangeCover called immediately when a photo is picked in edit mode.
 * @param onRemoveCover called when "Remove photo" is tapped in edit mode.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountEditorContent(
    existing: AccountCardUi?,
    onCreate: (draft: AccountDraft, openingBalanceSen: Long, coverUri: Uri?) -> Unit,
    onUpdate: (accountId: String, draft: AccountDraft) -> Unit,
    onArchive: (accountId: String) -> Unit,
    onChangeCover: (accountId: String, source: Uri) -> Unit,
    onRemoveCover: (accountId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val isEdit = existing != null
    val initialType = existing?.type ?: AccountType.BANK

    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var nameTouched by remember(existing?.id) { mutableStateOf(false) }
    var type by remember(existing?.id) { mutableStateOf(initialType) }
    var skin by remember(existing?.id) { mutableStateOf(existing?.skin ?: initialType.defaultSkin) }
    var skinPickedManually by remember(existing?.id) { mutableStateOf(isEdit) }
    var pickedCoverUri by remember(existing?.id) { mutableStateOf<Uri?>(null) }
    var last4 by remember(existing?.id) { mutableStateOf(existing?.last4.orEmpty()) }
    var openingText by remember(existing?.id) { mutableStateOf("") }
    var includeInTotal by remember(existing?.id) { mutableStateOf(existing?.includeInTotal ?: true) }
    var showArchiveConfirm by remember(existing?.id) { mutableStateOf(false) }

    val launchPhotoPicker = rememberImagePickerLauncher { uri ->
        if (existing != null) {
            onChangeCover(existing.id, uri)
        } else {
            pickedCoverUri = uri
        }
    }

    val draft = AccountDraft(
        name = name,
        type = type,
        skinKey = skin.key,
        last4 = last4.ifBlank { null },
        includeInTotal = includeInTotal,
    )
    val draftProblems = draft.problems()
    val openingSen: Long? = when {
        isEdit -> 0L
        openingText.isBlank() -> 0L
        else -> parseAmountSen(openingText)
    }
    val canSave = draftProblems.isEmpty() && openingSen != null
    val showNameError = nameTouched && AccountProblem.NameEmpty in draftProblems
    val showLast4Error = AccountProblem.Last4Invalid in draftProblems
    val showOpeningError = !isEdit && openingText.isNotBlank() && openingSen == null
    val hasPhotoSelected = if (existing != null) {
        existing.coverImagePath != null
    } else {
        pickedCoverUri != null
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(
                if (isEdit) R.string.accounts_editor_edit_title else R.string.accounts_editor_new_title,
            ),
            style = MoneyTheme.type.pageTitle,
            color = colors.inkPrimary,
        )

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            AccountCardFront(
                name = name,
                type = type,
                skin = skin,
                coverImagePath = existing?.coverImagePath,
                last4 = last4.ifBlank { null },
                currency = existing?.currency ?: "MYR",
                showFlipHint = false,
                compact = true,
                modifier = Modifier
                    .fillMaxWidth(PreviewCardWidthFraction)
                    .aspectRatio(MoneySize.CARD_ASPECT_RATIO),
            )
        }

        OutlinedTextField(
            value = name,
            onValueChange = { updated ->
                if (updated.length <= ACCOUNT_NAME_MAX) {
                    name = updated
                    nameTouched = true
                }
            },
            label = { Text(stringResource(R.string.accounts_editor_name_label)) },
            singleLine = true,
            isError = showNameError,
            supportingText = if (showNameError) {
                { Text(stringResource(R.string.accounts_editor_name_empty_error)) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EditorSectionLabel(stringResource(R.string.accounts_editor_type_label))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                AccountType.entries.forEach { option ->
                    val isSelected = option == type
                    TypeChip(
                        type = option,
                        selected = isSelected,
                        onClick = {
                            type = option
                            if (!isEdit && !skinPickedManually) {
                                skin = option.defaultSkin
                            }
                        },
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EditorSectionLabel(stringResource(R.string.accounts_editor_face_label))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                CardSkin.entries.forEach { option ->
                    val isSelected = !hasPhotoSelected && option == skin
                    SkinSwatch(
                        skin = option,
                        selected = isSelected,
                        onClick = {
                            skin = option
                            skinPickedManually = true
                            if (!isEdit) {
                                pickedCoverUri = null
                            }
                        },
                    )
                }
                PhotoSwatch(
                    selected = hasPhotoSelected,
                    onClick = launchPhotoPicker,
                )
            }
            if (existing != null && existing.coverImagePath != null) {
                TextButton(
                    onClick = { onRemoveCover(existing.id) },
                ) {
                    Text(
                        text = stringResource(R.string.accounts_editor_remove_photo),
                        color = colors.accentInk,
                    )
                }
            }
        }

        OutlinedTextField(
            value = last4,
            onValueChange = { updated ->
                if (updated.length <= 4) {
                    last4 = updated
                }
            },
            label = { Text(stringResource(R.string.accounts_editor_last4_label)) },
            singleLine = true,
            isError = showLast4Error,
            supportingText = if (showLast4Error) {
                { Text(stringResource(R.string.accounts_editor_last4_error)) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

        if (!isEdit) {
            OutlinedTextField(
                value = openingText,
                onValueChange = { openingText = it },
                label = { Text(stringResource(R.string.accounts_editor_opening_label)) },
                prefix = { Text(stringResource(R.string.accounts_currency_rm)) },
                singleLine = true,
                isError = showOpeningError,
                supportingText = {
                    Text(
                        stringResource(
                            if (showOpeningError) {
                                R.string.accounts_editor_amount_error
                            } else {
                                R.string.accounts_editor_opening_hint
                            },
                        ),
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.accounts_editor_include_total),
                style = MoneyTheme.type.rowTitle.copy(fontSize = 14.sp),
                color = colors.inkPrimary,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = includeInTotal,
                onCheckedChange = { includeInTotal = it },
                colors = SwitchDefaults.colors(
                    checkedTrackColor = colors.accent,
                    checkedThumbColor = colors.onAccent,
                ),
            )
        }

        Button(
            onClick = {
                if (existing != null) {
                    onUpdate(existing.id, draft)
                } else if (openingSen != null) {
                    onCreate(draft, openingSen, pickedCoverUri)
                }
            },
            enabled = canSave,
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
                text = stringResource(R.string.accounts_editor_save),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        if (existing != null) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TextButton(onClick = { showArchiveConfirm = true }) {
                    Text(
                        text = stringResource(R.string.accounts_editor_archive),
                        color = colors.inkSecondary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    if (showArchiveConfirm && existing != null) {
        AlertDialog(
            onDismissRequest = { showArchiveConfirm = false },
            containerColor = colors.bgSurface,
            title = {
                Text(
                    text = stringResource(R.string.accounts_archive_dialog_title, existing.name),
                    color = colors.inkPrimary,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.accounts_archive_dialog_body),
                    color = colors.inkSecondary,
                )
            },
            dismissButton = {
                TextButton(onClick = { showArchiveConfirm = false }) {
                    Text(
                        text = stringResource(R.string.accounts_dialog_cancel),
                        color = colors.inkSecondary,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showArchiveConfirm = false
                        onArchive(existing.id)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.accounts_archive_dialog_confirm),
                        color = colors.accentInk,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        )
    }
}

@Composable
private fun EditorSectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = MoneyTheme.colors.inkSecondary,
    )
}

@Composable
private fun TypeChip(
    type: AccountType,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val container = if (selected) colors.accent else colors.bgSubtle
    val content = if (selected) colors.onAccent else colors.inkSecondary
    val border = if (selected) null else BorderStroke(1.dp, colors.borderHairline)

    Surface(
        shape = CircleShape,
        color = container,
        border = border,
        modifier = Modifier
            .clip(CircleShape)
            .semantics { this.selected = selected }
            .clickable(role = Role.RadioButton, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = type.icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = stringResource(type.labelRes),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = content,
            )
        }
    }
}

@Composable
private fun SkinSwatch(
    skin: CardSkin,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val description = stringResource(R.string.accounts_editor_face_skin_cd, skin.key)
    val outerShape = RoundedCornerShape(SwatchRingCornerRadius)
    val innerShape = RoundedCornerShape(SwatchCornerRadius)

    Box(
        modifier = Modifier
            .then(
                if (selected) {
                    Modifier.border(2.dp, colors.accent, outerShape)
                } else {
                    Modifier.border(1.dp, colors.borderHairline, outerShape)
                },
            )
            .padding(3.dp)
            .size(width = SwatchWidth, height = SwatchHeight)
            .clip(innerShape)
            .drawBehind { drawRect(skin.brush(size.width, size.height)) }
            .semantics {
                contentDescription = description
                this.selected = selected
            }
            .clickable(role = Role.RadioButton, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = MoneyIcons.Check,
                contentDescription = null,
                tint = skin.content,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun PhotoSwatch(
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val description = stringResource(R.string.accounts_editor_face_photo_cd)
    val outerShape = RoundedCornerShape(SwatchRingCornerRadius)
    val innerShape = RoundedCornerShape(SwatchCornerRadius)
    val bg = if (selected) colors.bgAccentSoft else colors.bgSubtle
    val fg = if (selected) colors.accentInk else colors.inkSecondary

    Box(
        modifier = Modifier
            .then(
                if (selected) {
                    Modifier.border(2.dp, colors.accent, outerShape)
                } else {
                    Modifier.border(1.dp, colors.borderHairline, outerShape)
                },
            )
            .padding(3.dp)
            .height(SwatchHeight)
            .clip(innerShape)
            .background(bg)
            .semantics {
                contentDescription = description
                this.selected = selected
            }
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = if (selected) MoneyIcons.Check else MoneyIcons.Image,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = stringResource(R.string.accounts_editor_face_photo),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = fg,
            )
        }
    }
}

@Preview(widthDp = 384, heightDp = 760, showBackground = true)
@Composable
private fun AccountEditorCreatePreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            AccountEditorContent(
                existing = null,
                onCreate = { _, _, _ -> },
                onUpdate = { _, _ -> },
                onArchive = {},
                onChangeCover = { _, _ -> },
                onRemoveCover = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(widthDp = 384, heightDp = 720, showBackground = true)
@Composable
private fun AccountEditorEditPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            AccountEditorContent(
                existing = AccountCardUi(
                    id = "preview-1",
                    name = "Savings",
                    type = AccountType.BANK,
                    skin = CardSkin.Bank,
                    coverImagePath = null,
                    last4 = "2048",
                    currency = "MYR",
                    includeInTotal = true,
                    balanceSen = 481_255L,
                    monthInSen = 250_000L,
                    monthOutSen = 118_730L,
                ),
                onCreate = { _, _, _ -> },
                onUpdate = { _, _ -> },
                onArchive = {},
                onChangeCover = { _, _ -> },
                onRemoveCover = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
