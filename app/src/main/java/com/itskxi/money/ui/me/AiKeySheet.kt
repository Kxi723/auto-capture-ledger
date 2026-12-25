package com.itskxi.money.ui.me

import android.content.ActivityNotFoundException
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.data.ai.AiKey
import com.itskxi.money.data.ai.AiModelInfo
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme

private const val KEY_PAGE = "https://aistudio.google.com/apikey"

/** The models to choose from. */
data class AiModelsUi(
    val selectedId: String,
    /** Null while Google is asked, or when it could not be. */
    val models: List<AiModelInfo>? = null,
    val failed: Boolean = false,
)

/** Where the owner types in or removes their own Gemini key. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiKeySheet(
    isSet: Boolean,
    checking: Boolean,
    models: AiModelsUi,
    onSelectModel: (String) -> Unit,
    onSave: (String) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MoneyTheme.colors.bgSurface,
    ) { AiKeyContent(isSet, checking, models, onSelectModel, onSave, onRemove) }
}

/** Body of [AiKeySheet], for screenshot tests. A saved key is never shown. */
@Composable
fun AiKeyContent(
    isSet: Boolean,
    checking: Boolean,
    models: AiModelsUi,
    onSelectModel: (String) -> Unit,
    onSave: (String) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val browser = LocalUriHandler.current
    // Not saveable on purpose: the key should not end up in the saved state of the screen.
    var text by remember { mutableStateOf("") }
    val key = AiKey.clean(text)
    Column(
        modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding()
            .padding(horizontal = 20.dp).padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.ai_key_title), style = MoneyTheme.type.pageTitle, color = colors.inkPrimary)
        Text(stringResource(R.string.ai_key_about), fontSize = 13.sp, lineHeight = 18.sp, color = colors.inkSecondary)
        if (isSet) ModelChoice(models, onSelectModel)
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(if (isSet) R.string.ai_key_replace else R.string.ai_key_field)) },
            singleLine = true,
            enabled = !checking,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
        PrimaryButton(stringResource(if (checking) R.string.ai_key_checking else R.string.ai_key_save), enabled = key != null && !checking) {
            key?.let(onSave)
        }
        TextButton(
            onClick = {
                try {
                    browser.openUri(KEY_PAGE)
                } catch (_: ActivityNotFoundException) {
                    // No browser on this phone.
                } catch (_: IllegalArgumentException) {
                    // The same, as Compose reports it.
                }
            },
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) { Text(stringResource(R.string.ai_key_get), color = colors.accentInk) }
        if (isSet) {
            TextButton(onClick = onRemove, enabled = !checking, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.ai_key_remove), color = colors.swipeDelete)
            }
        }
    }
}

/** Google's current list. A chosen model that is gone stays on top, so it is clear what to replace. */
@Composable
private fun ModelChoice(state: AiModelsUi, onSelect: (String) -> Unit) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Tile)
    val listed = state.models
    val rows = when {
        listed == null -> listOf(AiModelInfo(state.selectedId, state.selectedId))
        listed.none { it.id == state.selectedId } -> listOf(AiModelInfo(state.selectedId, state.selectedId)) + listed
        else -> listed
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.ai_model), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.inkSecondary)
        Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, colors.borderHairline, shape).selectableGroup()) {
            rows.forEachIndexed { index, model ->
                if (index > 0) HorizontalDivider(color = colors.borderHairline)
                val chosen = model.id == state.selectedId
                val hint = when {
                    listed != null && listed.none { it.id == model.id } -> stringResource(R.string.ai_model_unlisted)
                    model.id == AiKey.DEFAULT_MODEL -> stringResource(R.string.ai_model_default, model.id)
                    model.name == model.id -> null
                    else -> model.id
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(selected = chosen, role = Role.RadioButton) { onSelect(model.id) }
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(model.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.inkPrimary)
                        if (hint != null) Text(hint, fontSize = 12.sp, color = colors.inkMuted)
                    }
                    if (chosen) Icon(MoneyIcons.Check, contentDescription = null, tint = colors.accentInk, modifier = Modifier.size(18.dp))
                }
            }
        }
        if (listed == null) {
            Text(
                stringResource(if (state.failed) R.string.ai_models_failed else R.string.ai_models_loading),
                fontSize = 12.sp,
                color = colors.inkMuted,
            )
        }
    }
}
