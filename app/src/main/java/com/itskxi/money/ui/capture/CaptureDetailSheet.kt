package com.itskxi.money.ui.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.PaymentApp
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FullDateTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH)

private val PrimaryButtonHeight = 48.dp
private val DeleteButtonMinHeight = 40.dp

/**
 * Modal bottom sheet showing one captured notification in full together with an editable,
 * digit-masked sample that can be copied or deleted.
 *
 * @param capture captured notification to inspect.
 * @param onCopy copies the edited sample text without dismissing the sheet.
 * @param onAdd records the payment and closes the sheet; offered only when it is not in the ledger.
 * @param onDelete deletes this captured notification and closes the sheet.
 * @param onDismiss closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaptureDetailSheet(
    capture: CaptureUi,
    onCopy: (text: String) -> Unit,
    onAdd: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MoneyTheme.colors.bgSurface,
    ) {
        CaptureDetailContent(
            capture = capture,
            onCopy = onCopy,
            onAdd = {
                onAdd()
                onDismiss()
            },
            onDelete = {
                onDelete()
                onDismiss()
            },
        )
    }
}

/**
 * Scrollable body of [CaptureDetailSheet], exposed directly so previews and screenshot tests can
 * render it without a separate modal dialog window.
 *
 * @param capture captured notification to display.
 * @param onCopy called with the current edited sample text when Copy sample is tapped.
 * @param onDelete called when Delete is tapped.
 * @param onAdd called when Add to ledger is tapped.
 */
@Composable
fun CaptureDetailContent(
    capture: CaptureUi,
    onCopy: (text: String) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onAdd: () -> Unit = {},
) {
    val colors = MoneyTheme.colors
    var sampleText by rememberSaveable(capture.id) { mutableStateOf(capture.sample) }
    val canCopy = sampleText.isNotBlank()
    val rawTitle = capture.title.trim()
    val rawText = capture.text.trim()

    Column(
        modifier = modifier
            .fillMaxWidth()
            // Before the scroll, so the visible area ends at the keyboard and buttons stay reachable.
            .imePadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = capture.app.label,
                style = MoneyTheme.type.pageTitle,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = capture.postedAt.format(FullDateTimeFormatter),
                style = MoneyTheme.type.rowMeta.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
                color = colors.inkMuted,
                maxLines = 1,
            )
        }

        if (rawTitle.isNotEmpty() || rawText.isNotEmpty()) {
            val rawShape = RoundedCornerShape(MoneyRadius.Tile)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(rawShape)
                    .background(colors.bgCanvas)
                    .border(1.dp, colors.borderHairline, rawShape)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (rawTitle.isNotEmpty()) {
                    Text(
                        text = rawTitle,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 19.sp,
                        color = colors.inkPrimary,
                    )
                }
                if (rawText.isNotEmpty()) {
                    Text(
                        text = rawText,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = colors.inkSecondary,
                    )
                }
            }
        }

        if (capture.status == CaptureStatus.CanAdd) {
            Button(
                onClick = onAdd,
                shape = RoundedCornerShape(MoneyRadius.Tile),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                modifier = Modifier.fillMaxWidth().height(PrimaryButtonHeight),
            ) {
                Text(stringResource(R.string.capture_detail_add), fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.capture_detail_sample_label),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.inkSecondary,
            )
            OutlinedTextField(
                value = sampleText,
                onValueChange = { sampleText = it },
                minLines = 4,
                shape = RoundedCornerShape(MoneyRadius.Tile),
                textStyle = MoneyTheme.type.rowTitle.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Normal,
                    lineHeight = 19.sp,
                    color = colors.inkPrimary,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(R.string.capture_detail_sample_hint),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = colors.inkMuted,
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Button(
                onClick = { onCopy(sampleText) },
                enabled = canCopy,
                shape = RoundedCornerShape(MoneyRadius.Tile),
                // Second to Add to ledger when that is offered.
                colors = if (capture.status == CaptureStatus.CanAdd) {
                    ButtonDefaults.buttonColors(containerColor = colors.bgAccentSoft, contentColor = colors.accentInk)
                } else {
                    ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(PrimaryButtonHeight),
            ) {
                Text(
                    text = stringResource(R.string.capture_detail_copy),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            TextButton(
                onClick = onDelete,
                modifier = Modifier.defaultMinSize(minHeight = DeleteButtonMinHeight),
            ) {
                Text(
                    text = stringResource(R.string.capture_detail_delete),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.swipeDelete,
                )
            }
        }
    }
}

@Preview(widthDp = 384, heightDp = 620, showBackground = true)
@Composable
private fun CaptureDetailContentPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            CaptureDetailContent(
                capture = CaptureUi(
                    id = "cap-preview",
                    app = PaymentApp.TNG,
                    title = "Payment successful",
                    text = "You paid RM 4.50 to Kopi Stall on 20 Dec 2026 at 13:07. Ref 884210.",
                    postedAt = LocalDateTime.of(2026, 12, 20, 13, 7),
                ),
                onCopy = {},
                onDelete = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
