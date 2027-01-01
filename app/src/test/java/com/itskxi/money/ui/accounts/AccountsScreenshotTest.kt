package com.itskxi.money.ui.accounts

import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.geometry.Offset
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.domain.AccountShape
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.IouTotals
import com.itskxi.money.ui.theme.CardSkin
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.ThemePalette
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import android.graphics.Color as AndroidColor

/**
 * Screenshot tests for the Accounts screen states (task 008).
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class AccountsScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    /** A small phone with larger letters. */
    @Test
    @Config(qualifiers = "w360dp-h640dp-xxhdpi")
    fun largeLetters() {
        compose.setContent {
            MoneyTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.3f)) {
                    AccountsScreen(sampleAccountsState(false).let { s -> s.copy(cards = s.cards.mapIndexed { i, c -> c.copy(balanceSen = 1_234_567L, shape = if (i == 1) AccountShape.NOTE else AccountShape.CARD) }) }, AccountsActions())
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-large-letters.png")
    }

    @Test
    fun accountsList() {
        compose.setContent {
            MoneyTheme {
                AccountsScreen(
                    state = sampleAccountsState(hideAmounts = false),
                    actions = AccountsActions(),
                )
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-list.png")
    }

    /** Nine accounts, some with a photo, like the owner has. */
    private fun many(name: String, palette: ThemePalette, open: String? = null) {
        val names = listOf("Savings", "E-wallet", "Travel", "Cash", "Joint", "Transit", "Fixed", "Bonus", "Spare")
        val base = sampleAccountsState(hideAmounts = false)
        val cards = names.mapIndexed { i, n ->
            base.cards[i % 4].copy(id = n, name = n, coverImagePath = if (i % 3 == 0) null else samplePhoto(i), shape = if (n == "Cash") AccountShape.NOTE else AccountShape.CARD)
        }
        compose.setContent { MoneyTheme(palette) { AccountsScreen(base.copy(cards = cards), AccountsActions()) } }
        // The photos are read on another thread.
        Thread.sleep(400)
        compose.waitForIdle()
        if (open != null) {
            compose.onNodeWithContentDescription(open, substring = true).performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    /** Half way between two cards, seen twice: one comes out below the IOUs while it dissolves at the lower end. */
    private fun sliding(name: String, palette: ThemePalette, by: Float) {
        val base = sampleAccountsState(hideAmounts = false)
        val cards = listOf("Savings", "E-wallet", "Travel", "Cash", "Joint").mapIndexed { i, n -> base.cards[i % 4].copy(id = n, name = n, coverImagePath = samplePhoto(i)) }
        compose.setContent { MoneyTheme(palette) { AccountsScreen(base.copy(cards = cards), AccountsActions()) } }
        Thread.sleep(400)
        compose.waitForIdle()
        compose.onNodeWithTag(CARD_DECK_TEST_TAG).performTouchInput {
            down(center)
            repeat(12) { moveBy(Offset(0f, by.dp.toPx() / 12)) }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun fanSlidingDown() = sliding("accounts-fan-sliding", ThemePalette.Light, by = 64f)

    @Test fun fanSlidingUpDark() = sliding("accounts-fan-sliding-dark", ThemePalette.Dark, by = -70f)

    @Test fun fan() = many("accounts-fan", ThemePalette.Light)

    @Test fun fanMiddle() = many("accounts-fan-middle", ThemePalette.Light, open = "Joint")

    @Test fun fanEndDark() = many("accounts-fan-end-dark", ThemePalette.Dark, open = "Spare")

    @Test
    fun order() {
        val cards = sampleAccountsState(hideAmounts = false).cards.mapIndexed { i, c -> c.copy(shape = if (i == 2) AccountShape.NOTE else AccountShape.CARD) }
        compose.setContent { MoneyTheme { AccountOrderContent(cards, {}, Modifier.background(MoneyTheme.colors.bgSurface)) } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-order.png")
    }

    @Test
    fun editorBanknote() {
        compose.setContent {
            MoneyTheme {
                AccountEditorContent(
                    existing = sampleAccountsState(hideAmounts = false).cards[2].copy(shape = AccountShape.NOTE),
                    onCreate = { _, _, _ -> },
                    onUpdate = { _, _ -> },
                    onArchive = {},
                    onChangeCover = { _, _ -> },
                    onRemoveCover = {},
                    modifier = Modifier.background(MoneyTheme.colors.bgSurface),
                )
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-editor-note.png")
    }

    @Test
    fun accountsHidden() {
        compose.setContent {
            MoneyTheme {
                AccountsScreen(
                    state = sampleAccountsState(hideAmounts = true),
                    actions = AccountsActions(),
                )
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-hidden.png")

    }

    @Test
    fun accountsEmpty() {
        compose.setContent {
            MoneyTheme {
                AccountsScreen(
                    state = AccountsUiState(
                        loading = false,
                        hideAmounts = false,
                        totalAssetsSen = 0L,
                        cards = emptyList(),
                    ),
                    actions = AccountsActions(),
                )
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-empty.png")
    }

    @Test
    fun accountsEditor() {
        // ModalBottomSheet renders in a separate Dialog window that onRoot() does not capture
        // reliably in Robolectric, so we render AccountEditorContent directly on a surface.
        compose.setContent {
            MoneyTheme {
                Surface(
                    color = MoneyTheme.colors.bgSurface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    AccountEditorContent(
                        existing = null,
                        onCreate = { _, _, _ -> },
                        onUpdate = { _, _ -> },
                        onArchive = {},
                        onChangeCover = { _, _ -> },
                        onRemoveCover = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-editor.png")
    }

    @Test
    fun accountsEditorEdit() {
        compose.setContent {
            MoneyTheme {
                Surface(color = MoneyTheme.colors.bgSurface, modifier = Modifier.fillMaxSize()) {
                    AccountEditorContent(
                        existing = sampleAccountsState(hideAmounts = false).cards.first(),
                        onCreate = { _, _, _ -> },
                        onUpdate = { _, _ -> },
                        onArchive = {},
                        onChangeCover = { _, _ -> },
                        onRemoveCover = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-editor-edit.png")
    }

    @Test
    fun accountsEditorSgd() {
        compose.setContent {
            MoneyTheme {
                Surface(color = MoneyTheme.colors.bgSurface, modifier = Modifier.fillMaxSize()) {
                    AccountEditorContent(
                        existing = null,
                        onCreate = { _, _, _ -> },
                        onUpdate = { _, _ -> },
                        onArchive = {},
                        onChangeCover = { _, _ -> },
                        onRemoveCover = {},
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        compose.onNodeWithText("SGD (S$)").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-editor-sgd.png")
    }
}

private fun sampleAccountsState(hideAmounts: Boolean): AccountsUiState {
    val cards = listOf(
        AccountCardUi(
            id = "acc-savings",
            name = "Savings",
            type = AccountType.BANK,
            skin = CardSkin.Bank,
            coverImagePath = null,
            last4 = "2048",
            currency = "MYR",
            includeInTotal = true,
            balanceSen = 481_255L,
            monthInSen = 250_000L,
            monthOutSen = 118_730L,
        ),
        AccountCardUi(
            id = "acc-ewallet",
            name = "E-wallet",
            type = AccountType.EWALLET,
            skin = CardSkin.EWallet,
            coverImagePath = null,
            last4 = null,
            currency = "MYR",
            includeInTotal = true,
            balanceSen = 23_640L,
            monthInSen = 0L,
            monthOutSen = 0L,
        ),
        AccountCardUi(
            id = "acc-cash",
            name = "Cash",
            type = AccountType.CASH,
            skin = CardSkin.Cash,
            coverImagePath = null,
            last4 = null,
            currency = "MYR",
            includeInTotal = true,
            balanceSen = 5_800L,
            monthInSen = 0L,
            monthOutSen = 0L,
        ),
        AccountCardUi(
            id = "acc-transit",
            name = "Transit card",
            type = AccountType.TRANSIT_CARD,
            skin = CardSkin.Transit,
            coverImagePath = null,
            last4 = "7731",
            currency = "MYR",
            includeInTotal = true,
            balanceSen = 2_310L,
            monthInSen = 0L,
            monthOutSen = 0L,
        ),
    )
    return AccountsUiState(
        loading = false,
        hideAmounts = hideAmounts,
        totalAssetsSen = cards.sumOf { it.balanceSen },
        cards = cards,
        iouTotals = IouTotals(owedToYouSen = 2_576L, youOweSen = 2_000L),
    )
}

/** A made up card face. */
internal fun samplePhoto(seed: Int): String = File.createTempFile("card", ".png").also { file ->
    file.deleteOnExit()
    val bitmap = Bitmap.createBitmap(793, 500, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val hue = seed * 47f % 360
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(0f, 0f, 793f, 500f, AndroidColor.HSVToColor(floatArrayOf(hue, 0.7f, 0.9f)), AndroidColor.HSVToColor(floatArrayOf(hue + 40, 0.5f, 0.6f)), Shader.TileMode.CLAMP)
    canvas.drawPaint(paint)
    paint.shader = null
    paint.color = AndroidColor.WHITE
    paint.textSize = 56f
    canvas.drawText("SAMPLE BANK", 40f, 90f, paint)
    canvas.drawCircle(680f, 400f, 60f, paint)
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
}.absolutePath
