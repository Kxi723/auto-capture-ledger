package com.itskxi.money.ui.add

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.AmountKeypad
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyMotion
import com.itskxi.money.ui.theme.MoneyTheme
import kotlin.math.abs

private val KeypadHorizontalPadding = 12.dp
private val KeypadVerticalPadding = 8.dp
private val KeyGap = 8.dp
private val OperatorWidth = 64.dp

/** More than the width of a key: anything shorter is a finger that slipped. */
private val SwipeDistance = 110.dp

/** How many times farther to the side than up or down a swipe goes. */
private const val LEVEL = 2.5f

/** Height of the keys with the space around them; more room makes them taller, up to the second. */
internal val KeypadMinHeight = 220.dp
internal val KeypadMaxHeight = 290.dp
private val KeyCornerRadius = 14.dp
private val BackspaceIconSize = 23.dp
private const val PressedScale = 0.95f
private const val PressAnimationMillis = 80
private const val TabularNumbers = "tnum"

/**
 * The number pad at the bottom of the add sheet: the digits, backspace, "C" and Save. There is no decimal point, because
 * amounts are typed from the last sen on (see [AmountKeypad]).
 *
 * "+", "\u2212", "\u00D7" and "\u00F7" wait beyond the right edge, so that the digits are large. A swipe across the keys, to
 * either side, brings them in and sends them away again; so does the key beside 0, which is "=" while they are there.
 *
 * Long-pressing backspace sends [AmountKeypad.CLEAR]. Tapping Save while [canSave] is false invokes [onBlockedSave]
 * instead of [onSave] so the screen can explain what is missing.
 *
 * @param enabled false when no accounts exist yet and the keypad is locked.
 * @param canSave true when the current form is valid and ready to save.
 * @param onKey called for digits and the keys of [AmountKeypad].
 * @param onSave called when Save is tapped while [canSave] is true.
 * @param onBlockedSave called when Save is tapped while [enabled] is true and [canSave] is false.
 * @param height of the keys with the space around them, without the phone's navigation bar.
 */
@Composable
fun AmountKeypadPad(
    enabled: Boolean,
    canSave: Boolean,
    onKey: (Char) -> Unit,
    onSave: () -> Unit,
    onBlockedSave: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = KeypadMinHeight,
) {
    val colors = MoneyTheme.colors
    var calculating by rememberSaveable { mutableStateOf(false) }
    // 0 while the operators are away, 1 when they are in.
    val operators by animateFloatAsState(if (calculating) 1f else 0f, tween(MoneyMotion.FAST_MILLIS, easing = MoneyMotion.Standard), label = "operators")
    val key = (height - KeypadVerticalPadding * 2 - KeyGap * 3) / 4

    Column(modifier = modifier.fillMaxWidth().background(colors.bgSurface)) {
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(enabled) { if (enabled) awaitWideSwipes { calculating = !calculating } }
                .navigationBarsPadding()
                .padding(horizontal = KeypadHorizontalPadding, vertical = KeypadVerticalPadding),
        ) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
                KeyColumn {
                    listOf('7', '4', '1').forEach { DigitKey(it, key, enabled, onKey) }
                    OperatorTextKey("C", stringResource(R.string.add_key_clear_cd), key, enabled) { onKey(AmountKeypad.CLEAR) }
                }
                KeyColumn { listOf('8', '5', '2', '0').forEach { DigitKey(it, key, enabled, onKey) } }
                KeyColumn {
                    listOf('9', '6', '3').forEach { DigitKey(it, key, enabled, onKey) }
                    if (calculating) {
                        OperatorTextKey("=", stringResource(R.string.add_key_equals_cd), key, enabled) {
                            onKey(AmountKeypad.EQUALS)
                            calculating = false
                        }
                    } else {
                        OperatorTextKey("+ \u2212\n\u00D7 \u00F7", stringResource(R.string.add_key_calculate_cd), key, enabled, small = true) { calculating = true }
                    }
                }
                KeyColumn {
                    KeypadButton(
                        height = key,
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
                    SaveKey(key * 3 + KeyGap * 2, enabled, canSave, onSave, onBlockedSave)
                }
            }
            if (operators > 0f) {
                Box(Modifier.width((OperatorWidth + KeyGap) * operators).clipToBounds()) {
                    // Keeps its full width while it slides in, so that nothing in it is squeezed.
                    Column(
                        Modifier.wrapContentWidth(Alignment.Start, unbounded = true).padding(start = KeyGap).width(OperatorWidth),
                        verticalArrangement = Arrangement.spacedBy(KeyGap),
                    ) {
                        OperatorTextKey("\u00F7", stringResource(R.string.add_key_divide_cd), key, enabled) { onKey(AmountKeypad.DIVIDE) }
                        OperatorTextKey("\u00D7", stringResource(R.string.add_key_times_cd), key, enabled) { onKey(AmountKeypad.TIMES) }
                        OperatorTextKey("\u2212", stringResource(R.string.add_key_minus_cd), key, enabled) { onKey(AmountKeypad.MINUS) }
                        OperatorTextKey("+", stringResource(R.string.add_key_plus_cd), key, enabled) { onKey(AmountKeypad.PLUS) }
                    }
                }
            }
        }
    }
}

/**
 * Calls [onSwipe] for a long, level swipe. Until it is one the keys keep the finger to themselves, so a tap that slides a
 * little still types its digit, and typing fast never counts as a swipe.
 */
private suspend fun PointerInputScope.awaitWideSwipes(onSwipe: () -> Unit) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    var swiped = false
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull { it.id == down.id } ?: break
        if (!change.pressed) {
            if (swiped) change.consume()
            break
        }
        val moved = change.position - down.position
        if (!swiped && event.changes.size == 1 && abs(moved.x) > SwipeDistance.toPx() && abs(moved.x) > abs(moved.y) * LEVEL) {
            swiped = true
            onSwipe()
        }
        if (swiped) change.consume()
    }
}

@Composable
private fun SaveKey(height: Dp, enabled: Boolean, canSave: Boolean, onSave: () -> Unit, onBlockedSave: () -> Unit) {
    val colors = MoneyTheme.colors
    val label = stringResource(R.string.add_key_save)
    val ready = enabled && canSave
    KeypadButton(
        height = height,
        background = if (ready) colors.accent else colors.bgSubtle,
        pressedBackground = if (ready) colors.accentPressed else colors.bgSubtle,
        enabled = enabled,
        contentDescription = label,
        onClick = { if (canSave) onSave() else onBlockedSave() },
    ) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (ready) colors.onAccent else colors.inkMuted, maxLines = 1)
    }
}

@Composable
private fun RowScope.KeyColumn(keys: @Composable () -> Unit) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(KeyGap)) { keys() }
}

@Composable
private fun DigitKey(digit: Char, height: Dp, enabled: Boolean, onKey: (Char) -> Unit) {
    val colors = MoneyTheme.colors
    KeypadButton(
        height = height,
        background = colors.bgCanvas,
        pressedBackground = colors.bgSubtle,
        enabled = enabled,
        contentDescription = digit.toString(),
        onClick = { onKey(digit) },
    ) {
        Text(
            text = digit.toString(),
            style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = TabularNumbers),
            color = if (enabled) colors.inkPrimary else colors.inkMuted,
            maxLines = 1,
        )
    }
}

/** @param small true for the key that stands for all four operators. */
@Composable
private fun OperatorTextKey(label: String, contentDescription: String, height: Dp, enabled: Boolean, small: Boolean = false, onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    KeypadButton(
        height = height,
        background = colors.bgSubtle,
        pressedBackground = colors.bgAccentSoft,
        enabled = enabled,
        contentDescription = contentDescription,
        onClick = onClick,
    ) {
        Text(
            text = label,
            fontSize = if (small) 14.sp else 19.sp,
            lineHeight = if (small) 16.sp else 22.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) colors.inkSecondary else colors.inkMuted,
            textAlign = TextAlign.Center,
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
