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
private val KeyGap = 7.dp
private val KeyHeight = 44.dp
private val SaveKeyHeight = KeyHeight * 2 + KeyGap
private val KeyCornerRadius = 12.dp
private val BackspaceIconSize = 20.dp
private const val PressedScale = 0.95f
private const val PressAnimationMillis = 80
private const val TabularNumbers = "tnum"

/**
 * Custom 4-by-4 numeric keypad anchored to the bottom of the add-entry sheet.
 *
 * Keys send characters matching [AmountKeypad] constants via [onKey]. Long-pressing backspace
 * sends [AmountKeypad.CLEAR]. Tapping Save while [canSave] is false invokes [onBlockedSave]
 * instead of [onSave] so the screen can explain what is missing.
 *
 * @param enabled false when no accounts exist yet and the keypad is locked.
 * @param canSave true when the current form is valid and ready to save.
 * @param onKey called for digits, dot, plus, backspace and clear.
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
    val dotDescription = stringResource(R.string.add_key_dot_cd)
    val backspaceDescription = stringResource(R.string.add_key_backspace_cd)
    val plusDescription = stringResource(R.string.add_key_plus_cd)
    val clearDescription = stringResource(R.string.add_key_clear_cd)
    val saveLabel = stringResource(R.string.add_key_save)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.bgSurface),
    ) {
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
        // Four equal columns guarantee Save matches the width of the Backspace and Plus keys above.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = KeypadHorizontalPadding, vertical = KeypadVerticalPadding),
            horizontalArrangement = Arrangement.spacedBy(KeyGap),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(KeyGap),
            ) {
                DigitKey(label = "7", enabled = enabled, onClick = { onKey('7') })
                DigitKey(label = "4", enabled = enabled, onClick = { onKey('4') })
                DigitKey(label = "1", enabled = enabled, onClick = { onKey('1') })
                DigitKey(
                    label = ".",
                    contentDescription = dotDescription,
                    enabled = enabled,
                    onClick = { onKey(AmountKeypad.DOT) },
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(KeyGap),
            ) {
                DigitKey(label = "8", enabled = enabled, onClick = { onKey('8') })
                DigitKey(label = "5", enabled = enabled, onClick = { onKey('5') })
                DigitKey(label = "2", enabled = enabled, onClick = { onKey('2') })
                DigitKey(label = "0", enabled = enabled, onClick = { onKey('0') })
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(KeyGap),
            ) {
                DigitKey(label = "9", enabled = enabled, onClick = { onKey('9') })
                DigitKey(label = "6", enabled = enabled, onClick = { onKey('6') })
                DigitKey(label = "3", enabled = enabled, onClick = { onKey('3') })
                OperatorTextKey(
                    label = "C",
                    contentDescription = clearDescription,
                    enabled = enabled,
                    onClick = { onKey(AmountKeypad.CLEAR) },
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(KeyGap),
            ) {
                KeypadButton(
                    height = KeyHeight,
                    background = colors.bgSubtle,
                    pressedBackground = colors.bgAccentSoft,
                    enabled = enabled,
                    contentDescription = backspaceDescription,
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
                OperatorTextKey(
                    label = "+",
                    contentDescription = plusDescription,
                    enabled = enabled,
                    onClick = { onKey(AmountKeypad.PLUS) },
                )
                val saveReady = enabled && canSave
                KeypadButton(
                    height = SaveKeyHeight,
                    background = if (saveReady) colors.accent else colors.bgSubtle,
                    pressedBackground = if (saveReady) colors.accentPressed else colors.bgSubtle,
                    enabled = enabled,
                    contentDescription = saveLabel,
                    onClick = {
                        if (canSave) onSave() else onBlockedSave()
                    },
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
