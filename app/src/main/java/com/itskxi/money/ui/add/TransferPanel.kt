package com.itskxi.money.ui.add

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyMotion
import com.itskxi.money.ui.theme.MoneyTheme

private val TransferCardCornerRadius = 16.dp
private val AccountButtonCornerRadius = 12.dp
private val AccountButtonMinHeight = 48.dp
private val SwapButtonSize = 44.dp
private val SwapIconSize = 18.dp
private const val SwapAnimationMillis = 240
private val ShortcutChipHeight = 32.dp
private const val TabularNumbers = "tnum"

/**
 * Transfer-tab account selector card (From · Swap · To) and optional frequent-transfer shortcut
 * chips underneath.
 *
 * @param fromAccountName selected source account name, or null when unset.
 * @param toAccountName selected destination account name, or null when unset.
 * @param shortcuts frequent transfer routes; the chip row is hidden when empty.
 * @param onPickFrom opens the source account picker.
 * @param onPickTo opens the destination account picker.
 * @param onSwapAccounts swaps the source and destination accounts.
 * @param onApplyShortcut fills both accounts and the amount from a shortcut chip.
 */
@Composable
fun TransferPanel(
    fromAccountName: String?,
    toAccountName: String?,
    shortcuts: List<TransferShortcutUi>,
    onPickFrom: () -> Unit,
    onPickTo: () -> Unit,
    onSwapAccounts: () -> Unit,
    onApplyShortcut: (TransferShortcutUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val cardShape = RoundedCornerShape(TransferCardCornerRadius)
    var swapTurns by remember { mutableIntStateOf(0) }
    val swapRotation by animateFloatAsState(
        targetValue = swapTurns * 180f,
        animationSpec = tween(durationMillis = SwapAnimationMillis, easing = MoneyMotion.Standard),
        label = "transferSwapRotation",
    )
    val swapDescription = stringResource(R.string.add_transfer_swap_cd)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(colors.bgSurface)
                .border(1.dp, colors.borderHairline, cardShape)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TransferAccountButton(
                label = stringResource(R.string.add_transfer_from),
                accountName = fromAccountName,
                onClick = onPickFrom,
                modifier = Modifier.weight(1f),
            )

            Box(
                modifier = Modifier
                    .size(SwapButtonSize)
                    .clip(CircleShape)
                    .background(colors.bgAccentSoft)
                    .semantics { contentDescription = swapDescription }
                    .clickable(role = Role.Button, onClickLabel = swapDescription) {
                        swapTurns += 1
                        onSwapAccounts()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MoneyIcons.Repeat,
                    contentDescription = null,
                    tint = colors.accentInk,
                    modifier = Modifier
                        .size(SwapIconSize)
                        .graphicsLayer { rotationZ = swapRotation },
                )
            }

            TransferAccountButton(
                label = stringResource(R.string.add_transfer_to),
                accountName = toAccountName,
                onClick = onPickTo,
                modifier = Modifier.weight(1f),
            )
        }

        if (shortcuts.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                shortcuts.forEach { shortcut ->
                    TransferShortcutChip(
                        shortcut = shortcut,
                        onClick = { onApplyShortcut(shortcut) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TransferAccountButton(
    label: String,
    accountName: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(AccountButtonCornerRadius)
    val displayName = accountName ?: stringResource(R.string.add_select_account)

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = AccountButtonMinHeight)
            .clip(shape)
            .background(colors.bgCanvas)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = colors.inkMuted,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = displayName,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = if (accountName != null) colors.inkPrimary else colors.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TransferShortcutChip(
    shortcut: TransferShortcutUi,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val text = stringResource(
        R.string.add_transfer_shortcut,
        shortcut.fromName,
        shortcut.toName,
        formatMoney(shortcut.amountSen, shortcut.currency),
    )

    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = ShortcutChipHeight)
            .clip(CircleShape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderStrong, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = TextStyle(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = TabularNumbers,
            ),
            color = colors.inkSecondary,
            maxLines = 1,
        )
    }
}

@Preview(widthDp = 356, showBackground = true)
@Composable
private fun TransferPanelPreview() {
    MoneyTheme {
        TransferPanel(
            fromAccountName = "Savings",
            toAccountName = "E-wallet",
            shortcuts = listOf(
                TransferShortcutUi("a1", "Savings", "a2", "E-wallet", 5_000L),
                TransferShortcutUi("a2", "E-wallet", "a3", "Cash", 2_000L),
            ),
            onPickFrom = {},
            onPickTo = {},
            onSwapAccounts = {},
            onApplyShortcut = {},
            modifier = Modifier
                .background(MoneyTheme.colors.bgCanvas)
                .padding(8.dp),
        )
    }
}
