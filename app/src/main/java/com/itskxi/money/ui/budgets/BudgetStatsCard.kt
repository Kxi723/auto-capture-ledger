package com.itskxi.money.ui.budgets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.BudgetStatus
import com.itskxi.money.domain.budgetProgress
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDate
import java.time.YearMonth

private val StatsCardMinHeight = 48.dp

/**
 * Compact overall budget card shown on the Stats tab. Tapping anywhere on the card opens the
 * Budgets screen.
 *
 * @param budget this month's overall budget progress.
 * @param hideAmounts true while amounts are masked as "****".
 * @param onOpen opens the Budgets screen.
 * @param modifier layout modifier from the Stats list.
 */
@Composable
fun BudgetStatsCard(
    budget: BudgetUi,
    hideAmounts: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Card)
    val isOver = budget.progress.status == BudgetStatus.Over

    Column(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = StatsCardMinHeight)
            .shadow(
                elevation = 1.dp,
                shape = shape,
                ambientColor = colors.inkPrimary.copy(alpha = 0.05f),
                spotColor = colors.inkPrimary.copy(alpha = 0.05f),
            )
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, shape)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.budgets_stats_label),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = budgetRemainingText(budget.progress, hideAmounts),
                style = MoneyTheme.type.rowAmount,
                color = if (isOver) colors.accentPressed else colors.inkPrimary,
                maxLines = 1,
            )
        }
        BudgetBar(
            progress = budget.progress,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun BudgetStatsCardPreview() {
    val month = YearMonth.of(2026, 12)
    val today = LocalDate.of(2026, 12, 20)
    MoneyTheme {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MoneyTheme.colors.bgCanvas)
                .padding(16.dp),
        ) {
            BudgetStatsCard(
                budget = BudgetUi(
                    categoryId = null,
                    name = "",
                    iconKey = "bills",
                    progress = budgetProgress(200_000L, 124_050L, month, today),
                ),
                hideAmounts = false,
                onOpen = {},
            )
        }
    }
}
