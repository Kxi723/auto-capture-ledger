package com.itskxi.money.ui.me

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.ThemePalette

/** Lets the owner pick one of the blue palettes; it applies at once, so the sheet stays open to compare. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeSheet(selected: ThemePalette, onSelect: (ThemePalette) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MoneyTheme.colors.bgSurface,
    ) { ThemeContent(selected, onSelect) }
}

/** Body of [ThemeSheet], for previews and screenshot tests. */
@Composable
fun ThemeContent(selected: ThemePalette, onSelect: (ThemePalette) -> Unit, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp).selectableGroup()) {
        Text(
            stringResource(R.string.me_theme),
            style = MoneyTheme.type.pageTitle,
            color = colors.inkPrimary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        )
        ThemePalette.entries.forEach { palette ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(selected = palette == selected, role = Role.RadioButton) { onSelect(palette) }
                    .defaultMinSize(minHeight = 56.dp)
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(Modifier.clip(CircleShape)) {
                    listOf(palette.colors.accent, palette.colors.bgAccentTint, palette.colors.bgAccentSoft).forEach {
                        Box(Modifier.size(width = 16.dp, height = 28.dp).background(it))
                    }
                }
                Text(
                    palette.displayName,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.inkPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (palette == selected) {
                    Icon(MoneyIcons.Check, contentDescription = null, tint = colors.accentInk, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun ThemeContentPreview() {
    MoneyTheme { ThemeContent(ThemePalette.DustyBlue, {}) }
}
