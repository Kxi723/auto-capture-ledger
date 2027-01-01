package com.itskxi.money.ui.ledger

import org.junit.Assert.assertEquals
import com.itskxi.money.ui.theme.rememberBackdrop
import com.itskxi.money.ui.theme.backdrop
import com.itskxi.money.ui.MoneyBottomBar
import com.itskxi.money.ui.MainTab
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.accounts.samplePhoto
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.ThemePalette
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * Screenshot tests for the Ledger screen states (task 010).
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class LedgerScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun ledgerMonth() {
        compose.setContent {
            MoneyTheme {
                LedgerScreen(
                    state = sampleLedgerState(),
                    actions = LedgerActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ledger-month.png")
    }

    @Test
    fun ledgerSingleDays() = capture("ledger-single-days", ThemePalette.Light, singleDaysState())

    @Test
    fun ledgerSingleDaysDark() = capture("ledger-single-days-dark", ThemePalette.Dark, singleDaysState())

    @Test
    fun ledgerMonthDark() = capture("ledger-month-dark", ThemePalette.Dark, sampleLedgerState())

    @Test
    fun ledgerPhotos() = capture("ledger-photos", ThemePalette.Light, photoState())

    @Test
    fun ledgerPhotosDark() = capture("ledger-photos-dark", ThemePalette.Dark, photoState())

    /** The ledger running on below the floating bar, with entries waiting at every place of a panel. */
    private fun shell(name: String, palette: ThemePalette) {
        val rows = sampleRows().mapIndexed { i, row -> if (i == 0 || i == 2 || i == 7) row.copy(status = TransactionStatus.PENDING) else row }
        compose.setContent {
            MoneyTheme(palette) {
                val backdrop = rememberBackdrop()
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().backdrop(backdrop)) { LedgerScreen(sampleLedgerState(rows = rows + calendarExtraRows()), LedgerActions()) }
                    MoneyBottomBar(MainTab.Ledger, {}, {}, Modifier.align(Alignment.BottomCenter), backdrop)
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun shellLight() = shell("shell-light", ThemePalette.Light)

    @Test fun shellDark() = shell("shell-dark", ThemePalette.Dark)

    @Test
    fun confirmingMovesNothing() {
        val waiting = sampleRows().take(4).mapIndexed { i, row -> row.copy(status = if (i == 1) TransactionStatus.PENDING else TransactionStatus.CONFIRMED) }
        var state by mutableStateOf(sampleLedgerState(rows = waiting))
        compose.setContent { MoneyTheme { LedgerScreen(state, LedgerActions()) } }
        fun places() = waiting.map { row -> compose.onNodeWithText(row.note ?: row.categoryName!!, substring = true).fetchSemanticsNode().boundsInRoot }
        val badge = hasStateDescription("Pending")
        val before = places()
        compose.onNode(badge).assertExists()
        state = sampleLedgerState(rows = waiting.map { it.copy(status = TransactionStatus.CONFIRMED) })
        compose.waitForIdle()
        compose.onNode(badge).assertDoesNotExist()
        assertEquals(before, places())
    }

    private fun photoState(): LedgerUiState {
        val photos = listOf(SampleSavings, SampleEWallet, SampleCash).mapIndexed { i, account -> account.id to samplePhoto(i * 2 + 1) }.toMap()
        fun LedgerAccountUi.withPhoto() = copy(coverImagePath = photos[id])
        return sampleLedgerState(rows = sampleRows().map { it.copy(account = it.account.withPhoto(), toAccount = it.toAccount?.withPhoto()) })
    }

    private fun capture(name: String, palette: ThemePalette, state: LedgerUiState) {
        compose.setContent { MoneyTheme(palette) { LedgerScreen(state = state, actions = LedgerActions()) } }
        compose.waitForIdle()
        // The card photos are read on another thread.
        Thread.sleep(400)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test
    fun ledgerAccount() {
        compose.setContent {
            MoneyTheme {
                LedgerScreen(
                    state = sampleLedgerState(accountFilter = SampleEWallet),
                    actions = LedgerActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ledger-account.png")
    }

    @Test
    fun ledgerEmpty() {
        compose.setContent {
            MoneyTheme {
                LedgerScreen(
                    state = LedgerUiState(
                        loading = false,
                        month = YearMonth.of(2026, 11),
                        isCurrentMonth = false,
                        accountFilter = null,
                        summary = LedgerSummary(),
                        pendingCount = 0,
                        days = emptyList(),
                        hideAmounts = false,
                    ),
                    actions = LedgerActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ledger-empty.png")
    }

    @Test
    fun ledgerHidden() {
        compose.setContent {
            MoneyTheme {
                LedgerScreen(
                    state = sampleLedgerState(hideAmounts = true),
                    actions = LedgerActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ledger-hidden.png")
    }

    @Test
    fun ledgerDetail() {
        // ModalBottomSheet renders in a separate Dialog window that onRoot() does not capture
        // reliably in Robolectric, so we render EntryDetailContent directly on a surface.
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    EntryDetailContent(
                        row = sampleRows().first { it.isPending },
                        hideAmounts = false,
                        onConfirm = {},
                        onEdit = {},
                        onDelete = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ledger-detail.png")
    }

    @Test
    fun ledgerDetailWriteOff() {
        val row = sampleRows().first { !it.isPending }.copy(type = TransactionType.WRITE_OFF, personName = "Alex", categoryName = "Other", parentCategoryName = null, categoryIconKey = "other", note = "Moved away", source = EntrySource.MANUAL)
        compose.setContent {
            MoneyTheme {
                Surface(color = MoneyTheme.colors.bgSurface, modifier = Modifier.fillMaxSize()) {
                    EntryDetailContent(row, hideAmounts = false, onConfirm = {}, onEdit = {}, onDelete = {}, modifier = Modifier.padding(top = 16.dp))
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ledger-detail-write-off.png")
    }

    @Test
    fun ledgerDetailVoice() = captureEvidence(
        "ledger-detail-voice",
        LedgerEvidenceUi(recordingPath = "voice.aac", heard = "Chicken rice tadi twelve ringgit, pakai e-wallet", why = "a dish is a meal"),
    )

    @Test
    fun ledgerDetailReceipt() = captureEvidence("ledger-detail-receipt", LedgerEvidenceUi(photoPath = samplePhoto(3), why = "coffee is a drink", whenMissing = true))

    private fun captureEvidence(name: String, evidence: LedgerEvidenceUi) {
        compose.setContent {
            MoneyTheme {
                Surface(color = MoneyTheme.colors.bgSurface, modifier = Modifier.fillMaxSize()) {
                    EntryDetailContent(
                        row = sampleRows().first { it.isPending }.copy(evidence = evidence),
                        hideAmounts = false,
                        onConfirm = {},
                        onEdit = {},
                        onDelete = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        Thread.sleep(400)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test
    fun ledgerDetailSplit() {
        compose.setContent {
            MoneyTheme {
                Surface(color = MoneyTheme.colors.bgSurface, modifier = Modifier.fillMaxSize()) {
                    EntryDetailContent(
                        row = sampleRows().first { it.type == TransactionType.EXPENSE && !it.isPending }
                            .copy(amountSen = 1_400, split = listOf(LedgerSplitUi("Alex", 1_300), LedgerSplitUi("Ben", 1_300))),
                        hideAmounts = false,
                        onConfirm = {},
                        onEdit = {},
                        onDelete = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ledger-detail-split.png")
    }

    @Test
    fun ledgerCalendar() {
        compose.setContent {
            MoneyTheme {
                LedgerScreen(
                    state = sampleCalendarLedgerState(hideAmounts = false),
                    actions = LedgerActions(),
                )
            }
        }
        compose.onNodeWithContentDescription("Open calendar").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ledger-calendar.png")
    }

    @Test
    fun ledgerCalendarDark() = capturePickedDay("ledger-calendar-dark", ThemePalette.Dark, day = null)

    /** The calendar stays above the entries of the picked day. */
    @Test
    fun ledgerCalendarDay() = capturePickedDay("ledger-calendar-day", ThemePalette.Light, SampleToday)

    @Test
    fun ledgerCalendarEmptyDay() = capturePickedDay("ledger-calendar-day-empty", ThemePalette.Dark, SampleToday.plusDays(2))

    private fun capturePickedDay(name: String, palette: ThemePalette, day: LocalDate?) {
        var state by mutableStateOf(sampleCalendarLedgerState(hideAmounts = false))
        compose.setContent {
            MoneyTheme(palette) {
                LedgerScreen(state, LedgerActions(onSelectDay = { state = sampleLedgerState(rows = sampleRows() + calendarExtraRows(), selectedDay = it) }))
            }
        }
        compose.onNodeWithContentDescription("Open calendar").performClick()
        compose.waitForIdle()
        if (day != null) {
            compose.onNodeWithContentDescription("${day.dayOfMonth} Dec", substring = true).performClick()
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Close calendar").assertExists()
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test
    fun ledgerCalendarHidden() {
        compose.setContent {
            MoneyTheme {
                LedgerScreen(
                    state = sampleCalendarLedgerState(hideAmounts = true),
                    actions = LedgerActions(),
                )
            }
        }
        compose.onNodeWithContentDescription("Open calendar").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ledger-calendar-hidden.png")
    }

    @Test
    fun ledgerDay() {
        compose.setContent {
            MoneyTheme {
                LedgerScreen(
                    state = sampleLedgerState(selectedDay = SampleToday),
                    actions = LedgerActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ledger-day.png")
    }

    @Test
    fun ledgerCalendarHint() {
        compose.setContent {
            MoneyTheme {
                LedgerScreen(
                    state = sampleLedgerState(showCalendarHint = true),
                    actions = LedgerActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/ledger-calendar-hint.png")
    }
}

private val SampleMonth = YearMonth.of(2026, 12)
private val SampleToday = LocalDate.of(2026, 12, 20)
private val SampleSavings = LedgerAccountUi("acc-savings", "Savings", null, "MYR")
private val SampleEWallet = LedgerAccountUi("acc-ewallet", "E-wallet", null, "MYR")
private val SampleCash = LedgerAccountUi("acc-cash", "Cash", null, "MYR")

private fun sampleLedgerState(
    accountFilter: LedgerAccountUi? = null,
    selectedDay: LocalDate? = null,
    showCalendarHint: Boolean = false,
    hideAmounts: Boolean = false,
    rows: List<LedgerRowUi> = sampleRows(),
): LedgerUiState {
    val scoped = rows.filter { row ->
        accountFilter == null || row.account.id == accountFilter.id || row.toAccount?.id == accountFilter.id
    }
    val shown = scoped.filter { row ->
        selectedDay == null || row.occurredAt.toLocalDate() == selectedDay
    }
    return LedgerUiState(
        loading = false,
        month = SampleMonth,
        isCurrentMonth = true,
        accountFilter = accountFilter,
        selectedDay = selectedDay,
        calendar = ledgerCalendar(SampleMonth, scoped, SampleToday, accountFilter?.id, around = aroundRows()),
        showCalendarHint = showCalendarHint,
        summary = summarize(scoped, accountFilter?.id),
        pendingCount = scoped.count { it.isPending },
        days = groupByDay(shown, scoped, accountFilter?.id),
        hideAmounts = hideAmounts,
    )
}

private fun sampleCalendarLedgerState(hideAmounts: Boolean): LedgerUiState =
    sampleLedgerState(
        hideAmounts = hideAmounts,
        rows = sampleRows() + calendarExtraRows(),
    )

private fun singleDaysState() = sampleLedgerState(rows = sampleRows().take(2) + sampleRows().first { it.type == TransactionType.INCOME } + calendarExtraRows())

/** Entries just before and after the month, for the days that fill its first and last week. */
private fun aroundRows(): List<LedgerRowUi> = listOf(LocalDate.of(2026, 11, 29) to 1_890L, LocalDate.of(2026, 11, 30) to 10_250L, LocalDate.of(2027, 1, 1) to 760L)
    .map { (date, sen) -> sampleRows().first { it.type == TransactionType.EXPENSE && !it.isPending }.copy(id = "around-$date", occurredAt = date.atTime(9, 0), amountSen = sen) }

private fun calendarExtraRows(): List<LedgerRowUi> {
    fun expense(
        day: Int,
        amountSen: Long,
        status: TransactionStatus = TransactionStatus.CONFIRMED,
    ) = LedgerRowUi(
        id = "tx-cal-$day-$amountSen",
        type = TransactionType.EXPENSE,
        status = status,
        source = if (status == TransactionStatus.PENDING) EntrySource.NOTIFICATION else EntrySource.MANUAL,
        occurredAt = LocalDateTime.of(2026, 12, day, 12, 30),
        amountSen = amountSen,
        feeSen = 0L,
        categoryName = "Meals",
        parentCategoryName = "Food & Drinks",
        categoryIconKey = "food",
        note = null,
        account = SampleEWallet,
        toAccount = null,
    )

    // With Dec 18 (2,450) and Dec 20 (3,320) from sampleRows(), these 15 spending days
    // yield a 90th-percentile reference of 10,000 sen and populate every heat level 1..5.
    return listOf(
        expense(1, 650L),
        expense(2, 1_250L),
        expense(4, 1_800L),
        expense(5, 2_350L),
        expense(6, 2_900L),
        expense(7, 12_400L),
        expense(8, 4_400L),
        expense(10, 5_250L),
        expense(11, 6_100L),
        expense(13, 7_200L),
        expense(14, 8_150L),
        expense(15, 10_000L, status = TransactionStatus.PENDING),
        expense(16, 8_400L),
    )
}

private fun sampleRows(): List<LedgerRowUi> = listOf(
    LedgerRowUi(
        id = "tx-pending-1",
        type = TransactionType.EXPENSE,
        status = TransactionStatus.PENDING,
        source = EntrySource.NOTIFICATION,
        occurredAt = LocalDateTime.of(2026, 12, 20, 15, 20),
        amountSen = 950L,
        feeSen = 0L,
        categoryName = "Drinks",
        parentCategoryName = "Food & Drinks",
        categoryIconKey = "food",
        note = "Iced latte",
        account = SampleEWallet,
        toAccount = null,
    ),
    LedgerRowUi(
        id = "tx-exp-1",
        type = TransactionType.EXPENSE,
        status = TransactionStatus.CONFIRMED,
        source = EntrySource.MANUAL,
        occurredAt = LocalDateTime.of(2026, 12, 20, 13, 7),
        amountSen = 1_320L,
        feeSen = 0L,
        categoryName = "Meals",
        parentCategoryName = "Food & Drinks",
        categoryIconKey = "food",
        note = "Chicken rice",
        account = SampleEWallet,
        toAccount = null,
    ),
    LedgerRowUi(
        id = "tx-exp-2",
        type = TransactionType.EXPENSE,
        status = TransactionStatus.CONFIRMED,
        source = EntrySource.MANUAL,
        occurredAt = LocalDateTime.of(2026, 12, 20, 11, 40),
        amountSen = 400L,
        feeSen = 0L,
        categoryName = "Parking",
        parentCategoryName = "Transport",
        categoryIconKey = "transport",
        note = "Mall basement",
        account = SampleEWallet,
        toAccount = null,
    ),
    LedgerRowUi(
        id = "tx-exp-3",
        type = TransactionType.EXPENSE,
        status = TransactionStatus.CONFIRMED,
        source = EntrySource.MANUAL,
        occurredAt = LocalDateTime.of(2026, 12, 20, 9, 15),
        amountSen = 650L,
        feeSen = 0L,
        categoryName = "Snacks & Desserts",
        parentCategoryName = "Food & Drinks",
        categoryIconKey = "food",
        note = null,
        account = SampleEWallet,
        toAccount = null,
    ),
    LedgerRowUi(
        id = "tx-transfer-1",
        type = TransactionType.TRANSFER,
        status = TransactionStatus.CONFIRMED,
        source = EntrySource.MANUAL,
        occurredAt = LocalDateTime.of(2026, 12, 19, 18, 30),
        amountSen = 5_000L,
        feeSen = 0L,
        categoryName = null,
        parentCategoryName = null,
        categoryIconKey = null,
        note = null,
        account = SampleSavings,
        toAccount = SampleEWallet,
    ),
    LedgerRowUi(
        id = "tx-income-1",
        type = TransactionType.INCOME,
        status = TransactionStatus.CONFIRMED,
        source = EntrySource.MANUAL,
        occurredAt = LocalDateTime.of(2026, 12, 19, 10, 0),
        amountSen = 500_000L,
        feeSen = 0L,
        categoryName = "Salary",
        parentCategoryName = null,
        categoryIconKey = "salary",
        note = "December payroll",
        account = SampleSavings,
        toAccount = null,
    ),
    LedgerRowUi(
        id = "tx-exp-4",
        type = TransactionType.EXPENSE,
        status = TransactionStatus.CONFIRMED,
        source = EntrySource.MANUAL,
        occurredAt = LocalDateTime.of(2026, 12, 18, 19, 25),
        amountSen = 2_450L,
        feeSen = 0L,
        categoryName = "Groceries",
        parentCategoryName = "Food & Drinks",
        categoryIconKey = "food",
        note = "Fresh fruit and milk",
        account = SampleCash,
        toAccount = null,
    ),
    LedgerRowUi(
        id = "tx-adjust-1",
        type = TransactionType.ADJUST_UP,
        status = TransactionStatus.CONFIRMED,
        source = EntrySource.MANUAL,
        occurredAt = LocalDateTime.of(2026, 12, 18, 12, 10),
        amountSen = 1_200L,
        feeSen = 0L,
        categoryName = null,
        parentCategoryName = null,
        categoryIconKey = null,
        note = "Cash recount",
        account = SampleCash,
        toAccount = null,
    ),
)
