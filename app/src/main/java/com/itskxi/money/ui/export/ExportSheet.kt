package com.itskxi.money.ui.export

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme

private val SegmentMinHeight = 40.dp
private val PeriodRowMinHeight = 48.dp
private val CheckIconSize = 18.dp
private val ProgressHeight = 3.dp
private val ExportButtonHeight = 48.dp

/**
 * Modal bottom sheet for exporting ledger entries to Excel or CSV.
 *
 * @param state current export options, entry count and progress flag from [ExportViewModel].
 * @param actions callbacks wired to [ExportViewModel] and sheet dismissal.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportSheet(state: ExportUiState, actions: ExportActions) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = actions.onDismiss,
        sheetState = sheetState,
        containerColor = MoneyTheme.colors.bgSurface,
    ) {
        ExportContent(
            state = state,
            actions = actions,
        )
    }
}

/**
 * Body of the Export bottom sheet, split out so previews and screenshot tests can render it
 * without a modal window.
 *
 * @param state current format, period, entry count and busy state.
 * @param actions callbacks for changing format/period and triggering the export.
 * @param modifier optional modifier for the sheet content container.
 */
@Composable
fun ExportContent(
    state: ExportUiState,
    actions: ExportActions,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.export_title),
            style = MoneyTheme.type.pageTitle,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        FormatSegmentedSwitch(
            selected = state.format,
            enabled = !state.busy,
            onSelect = actions.onSetFormat,
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PeriodRadioList(
                selected = state.period,
                enabled = !state.busy,
                onSelect = actions.onSetPeriod,
            )

            val countText = when (val count = state.entries) {
                null -> null
                0 -> stringResource(R.string.export_entries_empty)
                else -> pluralStringResource(R.plurals.export_entries_count, count, count)
            }
            if (countText != null) {
                Text(
                    text = countText,
                    style = MoneyTheme.type.rowMeta.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                    ),
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            } else {
                Spacer(Modifier.height(18.dp))
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.busy) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ProgressHeight)
                        .clip(CircleShape),
                    color = colors.accent,
                    trackColor = colors.bgAccentSoft,
                )
            }

            Button(
                onClick = actions.onExport,
                enabled = state.canExport,
                shape = RoundedCornerShape(MoneyRadius.Tile),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                    disabledContainerColor = colors.bgSubtle,
                    disabledContentColor = colors.inkMuted,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ExportButtonHeight),
            ) {
                Text(
                    text = stringResource(R.string.export_action),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun FormatSegmentedSwitch(
    selected: ExportFormat,
    enabled: Boolean,
    onSelect: (ExportFormat) -> Unit,
) {
    val colors = MoneyTheme.colors
    val containerShape = RoundedCornerShape(MoneyRadius.Tile)
    val pillShape = RoundedCornerShape(10.dp)
    val options = listOf(
        ExportFormat.Excel to R.string.export_format_excel,
        ExportFormat.Csv to R.string.export_format_csv,
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(containerShape)
            .background(colors.bgSubtle)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (format, labelRes) ->
            val active = format == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = SegmentMinHeight)
                    .then(
                        if (active) {
                            Modifier.shadow(
                                elevation = 1.dp,
                                shape = pillShape,
                                ambientColor = colors.inkPrimary.copy(alpha = 0.08f),
                                spotColor = colors.inkPrimary.copy(alpha = 0.08f),
                            )
                        } else {
                            Modifier
                        },
                    )
                    .clip(pillShape)
                    .background(if (active) colors.bgSurface else colors.bgSubtle)
                    .semantics { this.selected = active }
                    .clickable(enabled = enabled, role = Role.Tab) { onSelect(format) }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(labelRes),
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (active) colors.accentInk else colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PeriodRadioList(
    selected: ExportPeriod,
    enabled: Boolean,
    onSelect: (ExportPeriod) -> Unit,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Tile)
    val options = listOf(
        ExportPeriod.ThisMonth to R.string.export_period_this_month,
        ExportPeriod.LastMonth to R.string.export_period_last_month,
        ExportPeriod.ThisYear to R.string.export_period_this_year,
        ExportPeriod.Everything to R.string.export_period_everything,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, shape)
            .selectableGroup(),
    ) {
        options.forEachIndexed { index, (period, labelRes) ->
            val isSelected = period == selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = PeriodRowMinHeight)
                    .background(if (isSelected) colors.bgAccentSoft else colors.bgSurface)
                    .selectable(
                        selected = isSelected,
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = { onSelect(period) },
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(labelRes),
                    fontSize = 14.5.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isSelected) colors.accentInk else colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isSelected) {
                    Icon(
                        imageVector = MoneyIcons.Check,
                        contentDescription = null,
                        tint = colors.accentInk,
                        modifier = Modifier.size(CheckIconSize),
                    )
                }
            }
            if (index < options.lastIndex) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = colors.borderHairline,
                )
            }
        }
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun ExportContentExcelPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            ExportContent(
                state = ExportUiState(
                    format = ExportFormat.Excel,
                    period = ExportPeriod.ThisMonth,
                    entries = 214,
                    busy = false,
                ),
                actions = ExportActions(),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun ExportContentEmptyPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            ExportContent(
                state = ExportUiState(
                    format = ExportFormat.Excel,
                    period = ExportPeriod.LastMonth,
                    entries = 0,
                    busy = false,
                ),
                actions = ExportActions(),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun ExportContentBusyPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            ExportContent(
                state = ExportUiState(
                    format = ExportFormat.Csv,
                    period = ExportPeriod.ThisYear,
                    entries = 214,
                    busy = true,
                ),
                actions = ExportActions(),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
