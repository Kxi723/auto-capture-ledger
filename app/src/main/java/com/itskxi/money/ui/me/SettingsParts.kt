package com.itskxi.money.ui.me

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme

/** Where the words of a row start, so dividers line up with them. */
private val RowTextStart = 48.dp

/** Bar with a back button on top of a page opened from the Me tab. */
@Composable
internal fun SettingsHeader(title: String, onBack: () -> Unit) {
    val colors = MoneyTheme.colors
    Column(Modifier.fillMaxWidth().background(colors.bgSurface)) {
        Row(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp).padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(MoneyIcons.ChevronLeft, stringResource(R.string.page_back_cd), tint = colors.inkPrimary, modifier = Modifier.size(20.dp))
            }
            Text(
                title,
                style = MoneyTheme.type.pageTitle,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
    }
}

/** Rows that belong together, on one card with a small [title] above it. */
@Composable
internal fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Card)
    Column(Modifier.fillMaxWidth()) {
        Text(
            title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.accentInk,
            modifier = Modifier.padding(start = 16.dp, bottom = 6.dp).semantics { heading() },
        )
        Column(
            Modifier.fillMaxWidth().clip(shape).background(colors.bgSurface).border(1.dp, colors.borderHairline, shape),
            content = content,
        )
    }
}

@Composable
internal fun RowDivider(start: Boolean = true) =
    HorizontalDivider(Modifier.padding(start = if (start) RowTextStart else 16.dp), color = MoneyTheme.colors.borderHairline)

/** A row that opens something; [value] is its current state in a word or two, in red when [alert]. */
@Composable
internal fun PageRow(icon: ImageVector, title: String, value: String? = null, alert: Boolean = false, onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.inkPrimary, modifier = Modifier.weight(1f))
        if (value != null) {
            Text(value, fontSize = 13.sp, color = if (alert) colors.danger else colors.inkMuted, modifier = Modifier.padding(horizontal = 6.dp))
        }
        Icon(
            MoneyIcons.ChevronLeft,
            contentDescription = null,
            tint = colors.inkMuted,
            modifier = Modifier.size(16.dp).graphicsLayer { scaleX = -1f },
        )
    }
}

/**
 * Something that wants attention, on top of the page: red when it stopped working, or [calm] for good news.
 *
 * @param progress shows a bar, 0..1, while it is being dealt with.
 * @param onDismiss adds a cross to give it up.
 */
@Composable
internal fun NoticeCard(
    title: String,
    hint: String,
    onClick: () -> Unit,
    calm: Boolean = false,
    progress: Float? = null,
    onDismiss: (() -> Unit)? = null,
) {
    val colors = MoneyTheme.colors
    val tint = if (calm) colors.accentInk else colors.danger
    val shape = RoundedCornerShape(MoneyRadius.Card)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, tint.copy(alpha = 0.45f), shape)
            .clickable(enabled = progress == null, role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, end = if (onDismiss == null) 16.dp else 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (calm) MoneyIcons.Download else MoneyIcons.Info, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.inkPrimary)
            Text(hint, fontSize = 12.sp, lineHeight = 16.sp, color = colors.inkSecondary)
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress },
                    color = colors.accent,
                    trackColor = colors.bgSubtle,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        }
        if (onDismiss != null) {
            IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                Icon(MoneyIcons.X, stringResource(R.string.me_notice_dismiss_cd), tint = colors.inkMuted, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/** A row that is turned on or off by tapping anywhere on it. */
@Composable
internal fun SwitchRow(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit, icon: ImageVector? = null, enabled: Boolean = true) {
    val colors = MoneyTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .defaultMinSize(minHeight = 52.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) RowIcon(icon)
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.inkPrimary)
            Text(hint, fontSize = 12.sp, lineHeight = 16.sp, color = colors.inkMuted)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = colors.accent, checkedThumbColor = colors.onAccent),
        )
    }
}

/** A row with a few choices side by side. */
@Composable
internal fun ChoiceRow(icon: ImageVector, title: String, choices: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val colors = MoneyTheme.colors
    val outer = RoundedCornerShape(12.dp)
    val inner = RoundedCornerShape(9.dp)
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp).padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.inkPrimary, modifier = Modifier.weight(1f))
        Row(Modifier.clip(outer).background(colors.bgSubtle).padding(3.dp).selectableGroup()) {
            choices.forEachIndexed { index, choice ->
                val on = index == selected
                Text(
                    choice,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (on) colors.onAccent else colors.inkSecondary,
                    modifier = Modifier
                        .clip(inner)
                        .background(if (on) colors.accent else colors.bgSubtle)
                        .selectable(selected = on, role = Role.RadioButton) { onSelect(index) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun RowIcon(icon: ImageVector) {
    Icon(icon, contentDescription = null, tint = MoneyTheme.colors.accentInk, modifier = Modifier.size(20.dp))
    Spacer(Modifier.width(12.dp))
}

@Composable
internal fun PrimaryButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(MoneyRadius.Tile),
        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
        modifier = Modifier.fillMaxWidth().height(46.dp),
    ) { Text(text, fontWeight = FontWeight.Bold) }
}

@Composable
internal fun SecondaryButton(text: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth()) {
    val colors = MoneyTheme.colors
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(MoneyRadius.Tile),
        border = BorderStroke(1.dp, colors.borderStrong),
        modifier = modifier.height(44.dp),
    ) { Text(text, color = colors.accentInk, fontWeight = FontWeight.SemiBold) }
}
