package com.itskxi.money.ui.budgets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.itskxi.money.R
import com.itskxi.money.domain.BudgetProgress
import com.itskxi.money.domain.BudgetStatus
import com.itskxi.money.domain.budgetProgress
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDate
import java.time.YearMonth

private val BarHeight = 8.dp
private val MarkerOverhang = 3.dp
private val TotalBarHeight = BarHeight + MarkerOverhang * 2
private val MarkerStrokeWidth = 1.5.dp
private val MarkerDashLength = 2.dp
private val MarkerGapLength = 3.25.dp

/**
 * Horizontal budget progress bar with a vertical dashed pace marker showing how much would be
 * spent evenly by today.
 *
 * The bar itself is 8dp tall inside a 14dp canvas so the pace marker can extend 3dp above and
 * below without clipping. When [progress] is over budget the fill uses `accentPressed`; the
 * pace marker is hidden when [BudgetProgress.expectedShare] is 0 or 1.
 *
 * @param progress current budget progress, pace share and status.
 * @param modifier layout modifier; callers typically pass `Modifier.fillMaxWidth()`.
 */
@Composable
fun BudgetBar(
    progress: BudgetProgress,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val trackColor = colors.bgSubtle
    val fillColor = if (progress.status == BudgetStatus.Over) colors.accentPressed else colors.accent
    val markerColor = colors.inkSecondary
    val onFillColor = colors.onAccent
    val clampedUsed = progress.usedShare.coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .height(TotalBarHeight)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = clampedUsed,
                    range = 0f..1f,
                )
            },
    ) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas

        val barHeightPx = BarHeight.toPx()
        val barTop = (size.height - barHeightPx) / 2f
        val radius = barHeightPx / 2f
        val cornerRadius = CornerRadius(radius, radius)

        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, barTop),
            size = Size(size.width, barHeightPx),
            cornerRadius = cornerRadius,
        )

        val fillWidth = size.width * clampedUsed
        if (fillWidth > 0f) {
            val trackPath = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = 0f,
                        top = barTop,
                        right = size.width,
                        bottom = barTop + barHeightPx,
                        cornerRadius = cornerRadius,
                    ),
                )
            }
            clipPath(trackPath) {
                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(0f, barTop),
                    size = Size(fillWidth, barHeightPx),
                    cornerRadius = cornerRadius,
                )
            }
        }

        val expectedShare = progress.expectedShare
        if (expectedShare > 0f && expectedShare < 1f) {
            val strokeWidthPx = MarkerStrokeWidth.toPx()
            val halfStroke = strokeWidthPx / 2f
            val maxX = (size.width - halfStroke).coerceAtLeast(halfStroke)
            val markerX = (size.width * expectedShare).coerceIn(halfStroke, maxX)
            val endY = (size.height - halfStroke).coerceAtLeast(halfStroke)
            // On the filled part the dark dashes would disappear, so a light line lies under them.
            if (markerX < fillWidth) {
                drawLine(
                    color = onFillColor,
                    start = Offset(markerX, barTop),
                    end = Offset(markerX, barTop + barHeightPx),
                    strokeWidth = strokeWidthPx * 2,
                )
            }
            drawLine(
                color = markerColor,
                start = Offset(markerX, halfStroke),
                end = Offset(markerX, endY),
                strokeWidth = strokeWidthPx,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(MarkerDashLength.toPx(), MarkerGapLength.toPx()),
                    0f,
                ),
            )
        }
    }
}

/** Formats the remaining or overspent label for [progress], e.g. "RM 759.50 left" or "RM 40.50 over". */
@Composable
internal fun budgetRemainingText(progress: BudgetProgress, hideAmounts: Boolean): String =
    if (progress.leftSen < 0L) {
        stringResource(R.string.budgets_over, formatMoney(-progress.leftSen, hide = hideAmounts))
    } else {
        stringResource(R.string.budgets_left, formatMoney(progress.leftSen, hide = hideAmounts))
    }

@Preview(widthDp = 340, showBackground = true)
@Composable
private fun BudgetBarPreview() {
    val month = YearMonth.of(2026, 12)
    val today = LocalDate.of(2026, 12, 20)
    MoneyTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MoneyTheme.colors.bgSurface)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BudgetBar(
                progress = budgetProgress(200_000L, 110_000L, month, today),
                modifier = Modifier.fillMaxWidth(),
            )
            BudgetBar(
                progress = budgetProgress(60_000L, 48_000L, month, today),
                modifier = Modifier.fillMaxWidth(),
            )
            BudgetBar(
                progress = budgetProgress(25_000L, 26_200L, month, today),
                modifier = Modifier.fillMaxWidth(),
            )
            BudgetBar(
                progress = budgetProgress(50_000L, 35_000L, month, LocalDate.of(2026, 12, 31)),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
