package com.itskxi.money.ui.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.ui.add.AccountPickerSheet
import com.itskxi.money.ui.add.AccountOption
import com.itskxi.money.domain.PaymentApp
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DayHeaderFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
private val TimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

private val HeaderMinHeight = 52.dp
private val HeaderButtonSize = 48.dp
private val HeaderIconSize = 20.dp
private val ActionButtonMinHeight = 40.dp
private val PrimaryButtonHeight = 46.dp
private val CaptureCardMinHeight = 48.dp

/**
 * The Payment notifications screen: top bar with optional Clear action, notification-access
 * status card, day-grouped list of captured payment notifications, empty state and modal detail
 * sheet. Stateless with respect to persistence; see [CaptureRoute].
 *
 * @param state current loading flag, access permission state and captured notifications.
 * @param actions callbacks wired to [CaptureViewModel], system settings, clipboard and navigation.
 */
@Composable
fun CaptureScreen(
    state: CaptureUiState,
    actions: CaptureActions,
    modifier: Modifier = Modifier,
) {
    val today = remember { LocalDate.now() }
    CaptureScreenContent(
        state = state,
        actions = actions,
        today = today,
        modifier = modifier,
    )
}

/**
 * Internal body of [CaptureScreen] with an injectable [today] reference date so previews and
 * screenshot tests render "Today", "Yesterday" and formatted past dates deterministically.
 */
@Composable
internal fun CaptureScreenContent(
    state: CaptureUiState,
    actions: CaptureActions,
    today: LocalDate,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    var selectedCaptureId by rememberSaveable { mutableStateOf<String?>(null) }
    var askClear by rememberSaveable { mutableStateOf(false) }
    var chooseAccountFor by rememberSaveable { mutableStateOf<String?>(null) }

    val groupedCaptures = remember(state.captures) {
        state.captures.groupBy { it.postedAt.toLocalDate() }.entries.toList()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        CaptureHeader(
            showClear = state.captures.isNotEmpty(),
            onBack = actions.onBack,
            onClear = { askClear = true },
        )

        when {
            state.loading -> Spacer(Modifier.weight(1f))
            state.captures.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    CaptureStatusCard(
                        allowed = state.allowed,
                        onOpenAccessSettings = actions.onOpenAccessSettings,
                    )
                    if (state.accounts.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        PaymentAccounts(state.accounts, state.sources, onChoose = { chooseAccountFor = it })
                    }
                    if (state.allowed) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.capture_empty),
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = colors.inkMuted,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "status-card") {
                        CaptureStatusCard(
                            allowed = state.allowed,
                            onOpenAccessSettings = actions.onOpenAccessSettings,
                        )
                    }

                    if (state.accounts.isNotEmpty()) {
                        item(key = "accounts") {
                            PaymentAccounts(state.accounts, state.sources, onChoose = { chooseAccountFor = it })
                        }
                    }

                    groupedCaptures.forEach { (date, dayCaptures) ->
                        item(key = "day-$date") {
                            Text(
                                text = captureDayLabel(date, today),
                                style = MoneyTheme.type.dayHeader.copy(fontSize = 12.sp, lineHeight = 16.sp),
                                color = colors.inkMuted,
                                maxLines = 1,
                                modifier = Modifier.padding(start = 4.dp, top = 6.dp),
                            )
                        }
                        items(dayCaptures, key = { it.id }) { capture ->
                            CaptureCard(
                                capture = capture,
                                onClick = { selectedCaptureId = capture.id },
                            )
                        }
                    }
                }
            }
        }
    }

    state.sources.firstOrNull { it.key == chooseAccountFor }?.let { source ->
        AccountPickerSheet(
            title = source.label,
            accounts = state.accounts,
            selectedAccountId = source.accountId,
            onSelect = { actions.onChooseAccount(source.key, it) },
            onDismiss = { chooseAccountFor = null },
        )
    }

    if (askClear && state.captures.isNotEmpty()) {
        ClearCapturesDialog(
            onConfirm = {
                askClear = false
                selectedCaptureId = null
                actions.onClear()
            },
            onDismiss = { askClear = false },
        )
    }

    val selectedCapture = selectedCaptureId?.let { id ->
        state.captures.firstOrNull { it.id == id }
    }
    if (selectedCapture != null) {
        CaptureDetailSheet(
            capture = selectedCapture,
            onCopy = actions.onCopy,
            onAdd = { actions.onAddToLedger(selectedCapture.id) },
            onDelete = { actions.onDelete(selectedCapture.id) },
            onDismiss = { selectedCaptureId = null },
        )
    }
}

@Composable
private fun CaptureHeader(
    showClear: Boolean,
    onBack: () -> Unit,
    onClear: () -> Unit,
) {
    val colors = MoneyTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgSurface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = HeaderMinHeight)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(HeaderButtonSize),
            ) {
                Icon(
                    imageVector = MoneyIcons.ChevronLeft,
                    contentDescription = stringResource(R.string.capture_back_cd),
                    tint = colors.inkPrimary,
                    modifier = Modifier.size(HeaderIconSize),
                )
            }
            Text(
                text = stringResource(R.string.capture_title),
                style = MoneyTheme.type.pageTitle,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = if (showClear) 4.dp else 12.dp),
            )
            if (showClear) {
                TextButton(
                    onClick = onClear,
                    modifier = Modifier
                        .defaultMinSize(minHeight = ActionButtonMinHeight)
                        .padding(end = 4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.capture_clear),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accentInk,
                        maxLines = 1,
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
    }
}

/** Which account the payments of each source are recorded in; tap one to change it. */
@Composable
private fun PaymentAccounts(accounts: List<AccountOption>, sources: List<PaymentSourceUi>, onChoose: (sourceKey: String) -> Unit) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Card)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, shape),
    ) {
        sources.forEachIndexed { index, source ->
            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.borderHairline)
            val name = accounts.firstOrNull { it.id == source.accountId }?.name
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { onChoose(source.key) }
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.capture_source_to, source.label),
                    fontSize = 13.5.sp,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = name ?: stringResource(R.string.capture_account_choose),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (name == null) colors.accentInk else colors.inkPrimary,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(MoneyIcons.ChevronDown, contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun CaptureStatusCard(
    allowed: Boolean,
    onOpenAccessSettings: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Card)

    if (!allowed) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 1.dp,
                    shape = shape,
                    ambientColor = colors.inkPrimary.copy(alpha = 0.05f),
                    spotColor = colors.inkPrimary.copy(alpha = 0.05f),
                )
                .clip(shape)
                .background(colors.bgSurface)
                .border(1.dp, colors.borderHairline, shape)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.capture_status_off_title),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 20.sp,
                color = colors.inkPrimary,
            )
            Text(
                text = stringResource(R.string.capture_status_off_body),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.inkSecondary,
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onOpenAccessSettings,
                shape = RoundedCornerShape(MoneyRadius.Tile),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(PrimaryButtonHeight),
            ) {
                Text(
                    text = stringResource(R.string.capture_status_off_action),
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 1.dp,
                    shape = shape,
                    ambientColor = colors.inkPrimary.copy(alpha = 0.05f),
                    spotColor = colors.inkPrimary.copy(alpha = 0.05f),
                )
                .clip(shape)
                .background(colors.bgSurface)
                .border(1.dp, colors.borderHairline, shape)
                .padding(start = 16.dp, top = 14.dp, end = 6.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = MoneyIcons.Check,
                        contentDescription = null,
                        tint = colors.accentInk,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.capture_status_on_title),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 19.sp,
                        color = colors.inkPrimary,
                    )
                }
                Text(
                    text = stringResource(R.string.capture_status_on_body),
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    color = colors.inkSecondary,
                )
            }
            TextButton(
                onClick = onOpenAccessSettings,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.defaultMinSize(minHeight = ActionButtonMinHeight),
            ) {
                Text(
                    text = stringResource(R.string.capture_status_on_action),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentInk,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CaptureCard(
    capture: CaptureUi,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Card)
    val title = capture.title.trim()
    val body = capture.text.trim()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = CaptureCardMinHeight)
            .shadow(
                elevation = 1.dp,
                shape = shape,
                ambientColor = colors.inkPrimary.copy(alpha = 0.05f),
                spotColor = colors.inkPrimary.copy(alpha = 0.05f),
            )
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = capture.app.label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 16.sp,
                color = colors.accentInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            )
            if (capture.status != CaptureStatus.NotRead) {
                val added = capture.status == CaptureStatus.InLedger
                Text(
                    text = stringResource(if (added) R.string.capture_in_ledger else R.string.capture_not_added),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = if (added) FontWeight.Normal else FontWeight.SemiBold,
                    color = if (added) colors.inkMuted else colors.pendingInk,
                    maxLines = 1,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            Text(
                text = capture.postedAt.format(TimeFormatter),
                style = MoneyTheme.type.rowMeta.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = colors.inkMuted,
                maxLines = 1,
            )
        }

        if (title.isNotEmpty()) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 18.sp,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (body.isNotEmpty()) {
            Text(
                text = body,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.inkSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ClearCapturesDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MoneyTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = {
            Text(
                text = stringResource(R.string.capture_clear_dialog_title),
                color = colors.inkPrimary,
                fontWeight = FontWeight.Bold,
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = ActionButtonMinHeight),
            ) {
                Text(
                    text = stringResource(R.string.capture_clear_dialog_cancel),
                    color = colors.inkSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.defaultMinSize(minHeight = ActionButtonMinHeight),
            ) {
                Text(
                    text = stringResource(R.string.capture_clear_dialog_delete),
                    color = colors.swipeDelete,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
    )
}

@Composable
private fun captureDayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(R.string.capture_day_today)
    today.minusDays(1) -> stringResource(R.string.capture_day_yesterday)
    else -> date.format(DayHeaderFormatter)
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun CaptureScreenOffPreview() {
    MoneyTheme {
        CaptureScreen(
            state = CaptureUiState(loading = false, allowed = false),
            actions = CaptureActions(),
        )
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun CaptureScreenEmptyPreview() {
    MoneyTheme {
        CaptureScreen(
            state = CaptureUiState(loading = false, allowed = true),
            actions = CaptureActions(),
        )
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun CaptureScreenListPreview() {
    MoneyTheme {
        CaptureScreenContent(
            state = CaptureUiState(
                loading = false,
                allowed = true,
                captures = listOf(
                    CaptureUi(
                        id = "c1",
                        app = PaymentApp.TNG,
                        title = "Payment successful",
                        text = "You paid RM 4.50 to Kopi Stall via QR Pay.",
                        postedAt = LocalDateTime.of(2026, 12, 21, 13, 7),
                    ),
                    CaptureUi(
                        id = "c2",
                        app = PaymentApp.HLB,
                        title = "",
                        text = "RM 25.00 was debited for a transfer to Sample E-wallet.",
                        postedAt = LocalDateTime.of(2026, 12, 20, 19, 42),
                    ),
                    CaptureUi(
                        id = "c3",
                        app = PaymentApp.SAMSUNG_WALLET,
                        title = "Payment approved",
                        text = "RM 8.20 at Corner Mart with card ending 4321.",
                        postedAt = LocalDateTime.of(2026, 12, 19, 16, 5),
                    ),
                ),
            ),
            actions = CaptureActions(),
            today = LocalDate.of(2026, 12, 21),
        )
    }
}
