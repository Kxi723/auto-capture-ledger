package com.itskxi.money.ui.capture

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.domain.PaymentApp
import com.itskxi.money.ui.add.AccountOption
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Screenshot tests for the Payment notifications screen and detail sheet (task 020).
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class CaptureScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun captureOff() {
        compose.setContent {
            MoneyTheme {
                CaptureScreen(
                    state = CaptureUiState(
                        loading = false,
                        allowed = false,
                        captures = emptyList(),
                    ),
                    actions = CaptureActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/capture-off.png")
    }

    @Test
    fun captureEmpty() {
        compose.setContent {
            MoneyTheme {
                CaptureScreen(
                    state = CaptureUiState(
                        loading = false,
                        allowed = true,
                        captures = emptyList(),
                    ),
                    actions = CaptureActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/capture-empty.png")
    }

    @Test
    fun captureList() {
        compose.setContent {
            MoneyTheme {
                CaptureScreenContent(
                    state = CaptureUiState(
                        loading = false,
                        allowed = true,
                        captures = sampleCaptures(),
                        accounts = listOf(AccountOption("acc-1", "Savings"), AccountOption("acc-2", "TnG eWallet")),
                        sources = listOf(
                            PaymentSourceUi("tng_account", "TnG eWallet", "acc-2"),
                            PaymentSourceUi("card:sample debit card", "Sample Debit Card", null),
                        ),
                    ),
                    actions = CaptureActions(),
                    today = SampleToday,
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/capture-list.png")
    }

    @Test
    fun captureDetail() {
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    CaptureDetailContent(
                        capture = sampleDetailCapture(),
                        onCopy = {},
                        onDelete = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/capture-detail.png")
    }
}

private val SampleToday: LocalDate = LocalDate.of(2026, 12, 21)

private fun sampleCaptures(): List<CaptureUi> = listOf(
    CaptureUi(
        id = "cap-1",
        app = PaymentApp.TNG,
        title = "Payment successful",
        text = "You paid RM 4.50 to Kopi Stall via QR Pay.",
        postedAt = LocalDateTime.of(2026, 12, 21, 13, 7),
        status = CaptureStatus.InLedger,
    ),
    CaptureUi(
        id = "cap-2",
        app = PaymentApp.SAMSUNG_WALLET,
        title = "Card payment",
        text = "RM 12.80 at Morning Bakery with card ending 4321.",
        postedAt = LocalDateTime.of(2026, 12, 21, 9, 15),
        status = CaptureStatus.CanAdd,
    ),
    CaptureUi(
        id = "cap-3",
        app = PaymentApp.HLB,
        title = "",
        text = "RM 25.00 was debited for a transfer to Sample E-wallet. Never share your TAC.",
        postedAt = LocalDateTime.of(2026, 12, 20, 19, 42),
    ),
    CaptureUi(
        id = "cap-4",
        app = PaymentApp.TNG,
        title = "Payment successful",
        text = "You paid RM 14.90 to Noodle House. Your wallet balance has been updated and the receipt is saved in history.",
        postedAt = LocalDateTime.of(2026, 12, 20, 12, 30),
    ),
    CaptureUi(
        id = "cap-5",
        app = PaymentApp.SAMSUNG_WALLET,
        title = "Payment approved",
        text = "RM 8.20 at Corner Mart.",
        postedAt = LocalDateTime.of(2026, 12, 19, 16, 5),
    ),
)

private fun sampleDetailCapture(): CaptureUi = CaptureUi(
    id = "cap-detail",
    app = PaymentApp.TNG,
    title = "Payment successful",
    text = "You paid RM 4.50 to Kopi Stall on 20 Dec 2026 at 13:07. Ref 884210.",
    postedAt = LocalDateTime.of(2026, 12, 20, 13, 7),
    status = CaptureStatus.CanAdd,
)
