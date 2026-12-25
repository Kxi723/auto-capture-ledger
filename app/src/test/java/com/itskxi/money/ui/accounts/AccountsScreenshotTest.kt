package com.itskxi.money.ui.accounts

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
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
    private fun many(name: String, palette: ThemePalette, layout: AccountsLayout, draw: String? = null) {
        val names = listOf("Savings", "E-wallet", "Travel", "Cash", "Joint", "Transit", "Fixed", "Bonus", "Spare")
        val base = sampleAccountsState(hideAmounts = false)
        val cards = names.mapIndexed { i, n ->
            base.cards[i % 4].copy(id = n, name = n, coverImagePath = if (i % 3 == 0) null else photo(i))
        }
        compose.setContent { MoneyTheme(palette) { AccountsScreen(base.copy(cards = cards), AccountsActions(), layout = layout) } }
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("E-wallet").fetchSemanticsNodes().isNotEmpty() || layout == AccountsLayout.List }
        Thread.sleep(300)
        compose.waitForIdle()
        if (draw != null) {
            compose.onNodeWithText(draw, ignoreCase = true, useUnmergedTree = true).performClick()
            compose.waitForIdle()
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    /** A made up card face. */
    private fun photo(seed: Int): String = File.createTempFile("card", ".png").also { file ->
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

    @Test fun stack() = many("accounts-stack", ThemePalette.Light, AccountsLayout.Stack)

    @Test fun stackDrawn() = many("accounts-stack-drawn", ThemePalette.Light, AccountsLayout.Stack, draw = "Cash")

    @Test fun stackDark() = many("accounts-stack-dark", ThemePalette.Dark, AccountsLayout.Stack, draw = "Savings")

    @Test fun rows() = many("accounts-rows", ThemePalette.Light, AccountsLayout.List)

    @Test fun rowsDark() = many("accounts-rows-dark", ThemePalette.Dark, AccountsLayout.List)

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
