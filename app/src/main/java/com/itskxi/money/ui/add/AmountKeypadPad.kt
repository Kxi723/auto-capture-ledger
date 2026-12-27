package com.itskxi.money.ui.add

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.AmountKeypad
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyTheme

private val KeypadHorizontalPadding = 12.dp
private val KeypadVerticalPadding = 8.dp
private val KeyGap = 6.dp
private val KeyHeight = 45.dp
private val KeyCornerRadius = 12.dp
private val BackspaceIconSize = 20.dp
private const val PressedScale = 0.95f
private const val PressAnimationMillis = 80
private const val TabularNumbers = "tnum"

/**
 * The number pad at the bottom of the add sheet: five columns with the digits, "+", "\u2212", "\u00D7" and "\u00F7". There
 * is no decimal point, because amounts are typed from the last sen on (see [AmountKeypad]).
 *
 * Long-pressing backspace sends [AmountKeypad.CLEAR]. Tapping Save while [canSave] is false invokes [onBlockedSave]
 * instead of [onSave] so the screen can explain what is missing.
 *
 * @param enabled false when no accounts exist yet and the keypad is locked.
 * @param canSave true when the current form is valid and ready to save.
 * @param onKey called for digits and the keys of [AmountKeypad].
 * @param onSave called when Save is tapped while [canSave] is true.
 * @param onBlockedSave called when Save is tapped while [enabled] is true and [canSave] is false.
 */
@Composable
fun AmountKeypadPad(
    enabled: Boolean,
    canSave: Boolean,
    onKey: (Char) -> Unit,
    onSave: () -> Unit,
    onBlockedSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val saveLabel = stringResource(R.string.add_key_save)

    @Composable
    fun Digits(vararg labels: String) = labels.forEach { label ->
        DigitKey(label = label, enabled = enabled, onClick = { onKey(if (label == "00") AmountKeypad.DOUBLE_ZERO else label.single()) })
    }

    Column(modifier = modifier.fillMaxWidth().background(colors.bgSurface)) {
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = KeypadHorizontalPadding, vertical = KeypadVerticalPadding),
            horizontalArrangement = Arrangement.spacedBy(KeyGap),
        ) {
            KeyColumn { Digits("7", "4", "1", "00") }
            KeyColumn { Digits("8", "5", "2", "0") }
            KeyColumn {
                Digits("9", "6", "3")
                OperatorTextKey("=", stringResource(R.string.add_key_equals_cd), enabled) { onKey(AmountKeypad.EQUALS) }
            }
            KeyColumn {
                OperatorTextKey("\u00F7", stringResource(R.string.add_key_divide_cd), enabled) { onKey(AmountKeypad.DIVIDE) }
                OperatorTextKey("\u00D7", stringResource(R.string.add_key_times_cd), enabled) { onKey(AmountKeypad.TIMES) }
                OperatorTextKey("\u2212", stringResource(R.string.add_key_minus_cd), enabled) { onKey(AmountKeypad.MINUS) }
                OperatorTextKey("+", stringResource(R.string.add_key_plus_cd), enabled) { onKey(AmountKeypad.PLUS) }
            }
            KeyColumn {
                KeypadButton(
                    height = KeyHeight,
                    background = colors.bgSubtle,
                    pressedBackground = colors.bgAccentSoft,
                    enabled = enabled,
                    contentDescription = stringResource(R.string.add_key_backspace_cd),
                    onClick = { onKey(AmountKeypad.BACKSPACE) },
                    onLongClick = { onKey(AmountKeypad.CLEAR) },
                ) {
                    Icon(
                        imageVector = MoneyIcons.Backspace,
                        contentDescription = null,
                        tint = if (enabled) colors.inkSecondary else colors.inkMuted,
                        modifier = Modifier.size(BackspaceIconSize),
                    )
                }
                OperatorTextKey("C", stringResource(R.string.add_key_clear_cd), enabled) { onKey(AmountKeypad.CLEAR) }
                val saveReady = enabled && canSave
                KeypadButton(
                    height = KeyHeight * 2 + KeyGap,
                    background = if (saveReady) colors.accent else colors.bgSubtle,
                    pressedBackground = if (saveReady) colors.accentPressed else colors.bgSubtle,
                    enabled = enabled,
                    contentDescription = saveLabel,
                    onClick = { if (canSave) onSave() else onBlockedSave() },
                ) {
                    Text(
                        text = saveLabel,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (saveReady) colors.onAccent else colors.inkMuted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.KeyColumn(keys: @Composable () -> Unit) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(KeyGap)) { keys() }
}

@Composable
private fun DigitKey(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    contentDescription: String = label,
) {
    val colors = MoneyTheme.colors
    KeypadButton(
        height = KeyHeight,
        background = colors.bgCanvas,
        pressedBackground = colors.bgSubtle,
        enabled = enabled,
        contentDescription = contentDescription,
        onClick = onClick,
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = TabularNumbers,
            ),
            color = if (enabled) colors.inkPrimary else colors.inkMuted,
            maxLines = 1,
        )
    }
}

@Composable
private fun OperatorTextKey(
    label: String,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    KeypadButton(
        height = KeyHeight,
        background = colors.bgSubtle,
        pressedBackground = colors.bgAccentSoft,
        enabled = enabled,
        contentDescription = contentDescription,
        onClick = onClick,
    ) {
        Text(
            text = label,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) colors.inkSecondary else colors.inkMuted,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeypadButton(
    height: Dp,
    background: Color,
    pressedBackground: Color,
    enabled: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(KeyCornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) PressedScale else 1f,
        animationSpec = tween(durationMillis = PressAnimationMillis),
        label = "keypadPressScale",
    )
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            enabled = enabled,
            role = Role.Button,
            onClickLabel = contentDescription,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    } else {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            enabled = enabled,
            role = Role.Button,
            onClickLabel = contentDescription,
            onClick = onClick,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (pressed && enabled) pressedBackground else background)
            .semantics { this.contentDescription = contentDescription }
            .then(clickModifier),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun AmountKeypadPadPreview() {
    MoneyTheme {
        AmountKeypadPad(
            enabled = true,
            canSave = true,
            onKey = {},
            onSave = {},
            onBlockedSave = {},
        )
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun AmountKeypadPadDisabledPreview() {
    MoneyTheme {
        AmountKeypadPad(
            enabled = false,
            canSave = false,
            onKey = {},
            onSave = {},
            onBlockedSave = {},
        )
    }
}
