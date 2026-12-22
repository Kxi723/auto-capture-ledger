package com.itskxi.money.ui.ledger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/** Placeholder until task 015 draws the calendar. */
@Composable
fun LedgerCalendar(
    calendar: LedgerCalendarUi,
    selectedDay: LocalDate?,
    hideAmounts: Boolean,
    onSelectDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        calendar.days.chunked(7).forEach { week ->
            Box(Modifier.fillMaxWidth().height(58.dp).clickable { onSelectDay(week.first().date) }) {
                Text(week.first().date.dayOfMonth.toString())
            }
        }
    }
}

/** Placeholder until task 015 draws the handle. */
@Composable
fun LedgerCalendarHandle(
    open: Boolean,
    showHint: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth().height(16.dp).clickable(onClick = onToggle))
}
