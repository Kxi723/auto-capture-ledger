package com.itskxi.money.ui.capture

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.unit.dp
import com.itskxi.money.data.capture.CaptureApp
import com.itskxi.money.domain.BuiltInRule
import com.itskxi.money.domain.PaymentApp
import com.itskxi.money.domain.PaymentRule
import com.itskxi.money.domain.PaymentRules
import com.itskxi.money.domain.RuleOutcome
import com.itskxi.money.domain.RuleResult
import com.itskxi.money.domain.WordPlace
import com.itskxi.money.ui.add.AccountOption
import com.itskxi.money.ui.add.CategoryOption
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.ThemePalette
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/**
 * Screenshot tests for the Auto-add payments page.
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class CaptureScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private fun shoot(name: String, palette: ThemePalette, state: CaptureUiState) {
        compose.setContent { MoneyTheme(palette) { CaptureScreen(state, CaptureActions()) } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private val sample = CaptureUiState(
        loading = false,
        allowed = true,
        ownName = "ALEX SAMPLE TAN",
        ownBankId = "acc-1",
        unread = 2,
        apps = PaymentApp.entries.map { CaptureApp(it.packageName, it.label) } + CaptureApp("com.example.bank", "Sample Bank"),
        accounts = listOf(AccountOption("acc-1", "Savings"), AccountOption("acc-2", "TnG eWallet")),
        sources = listOf(
            PaymentSourceUi("tng_account", "TnG eWallet", "acc-2"),
            PaymentSourceUi("app:com.example.bank", "Sample Bank", "acc-1", anyCurrency = true),
            PaymentSourceUi("card:sample debit card", "Sample Debit Card", null, waiting = 2),
        ),
    )

    private val tng = PaymentApp.TNG.packageName
    private val wallet = PaymentApp.SAMSUNG_WALLET.packageName

    private val rules = RulesUiState(
        loading = false,
        rules = PaymentRules(
            own = listOf(
                PaymentRule("1", tng, "cashback", RuleOutcome(RuleResult.INCOME, categoryId = "cash")),
                PaymentRule("2", wallet, "SAMPLE RELOAD CENTRE", RuleOutcome(RuleResult.TRANSFER, "acc-1", "acc-2")),
                PaymentRule("3", tng, "SAMPLE SHOP", RuleOutcome(RuleResult.EXPENSE, "archived")),
            ),
            changed = mapOf(BuiltInRule.TNG_SENT to RuleOutcome(RuleResult.IGNORE)),
        ),
        unread = listOf(
            RuleSampleUi("a", tng, "Refund", "Your payment of RM12.50 to KOPI STALL was refunded.", LocalDateTime.of(2026, 12, 20, 13, 7)),
            RuleSampleUi("b", "com.example.bank", "Sample Bank", "You spent S$12.50 at SAMPLE SHOP", LocalDateTime.of(2026, 12, 19, 9, 0)),
        ),
        apps = mapOf(tng to "TnG eWallet", wallet to "Samsung Wallet", "com.example.bank" to "Sample Bank", "com.example.ride" to "Sample Ride"),
        accounts = listOf(AccountOption("acc-1", "Savings"), AccountOption("acc-2", "TnG eWallet")),
        incomeCategories = listOf(CategoryOption("cash", "Cashback & Rewards", "cashback")),
    )

    private fun shootForm(name: String, form: RuleForm, palette: ThemePalette = ThemePalette.Light) {
        compose.setContent { MoneyTheme(palette) { Surface(color = MoneyTheme.colors.bgSurface) { RuleFormContent(form, rules, RuleFormActions(), Modifier.padding(top = 20.dp)) } } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private fun shootRules(name: String, palette: ThemePalette) {
        compose.setContent { MoneyTheme(palette) { RulesScreen(rules, RulesActions()) } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test
    fun rulesList() = shootRules("rules-list", ThemePalette.Light)

    @Test
    fun rulesListDark() = shootRules("rules-list-dark", ThemePalette.Dark)

    @Test
    fun ruleFromAMessage() = shootForm(
        "rules-from-message",
        RuleForm(sample = rules.unread[0], words = "was refunded", outcome = RuleOutcome(RuleResult.INCOME, categoryId = "cash"), entryId = "e"),
    )

    @Test
    fun ruleForATransferWithWrongWords() = shootForm(
        "rules-transfer",
        RuleForm(id = "2", sample = rules.unread[0], words = "reload", outcome = RuleOutcome(RuleResult.TRANSFER, "acc-1")),
        ThemePalette.Dark,
    )

    @Test
    fun ruleNew() = shootForm("rules-new", RuleForm(packageName = tng))

    @Test
    fun ruleWithoutAnAmount() = shootForm("rules-no-amount", RuleForm(packageName = "com.example.bank", sample = RuleSampleUi("c", "com.example.bank", "News", "The branch is closed on Friday", LocalDateTime.of(2026, 12, 20, 13, 7)), words = "News"))

    @Test
    fun appPicker() {
        val apps = listOf("Sample Bank", "Sample Ride", "Sample Shop", "Sample Travel").map { CaptureApp("com.example.${it.last()}${it.length}", it) }
        compose.setContent { MoneyTheme { Surface(color = MoneyTheme.colors.bgSurface) { AppPickerContent(apps, {}, Modifier.padding(top = 20.dp)) } } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/apps-picker.png")
    }

    @Test
    fun ruleBuiltIn() = shootForm("rules-built-in", RuleForm(builtIn = BuiltInRule.TNG_SENT, changed = true, words = "has been transferred to", outcome = RuleOutcome(RuleResult.IGNORE)))

    private val spent = RuleSampleUi("d", "com.example.bank", "Sample Bank", "RM12.50 spent at KOPI STALL with card 4321 on 20 Dec", LocalDateTime.of(2026, 12, 20, 13, 7))

    @Test
    fun ruleWithACard() = shootForm(
        "rules-card",
        RuleForm(packageName = spent.packageName, sample = spent, words = "spent at", card = WordPlace.of("", spent.text, false, 7, 7)),
    )

    @Test
    fun ruleWithASender() {
        val sample = spent.copy(text = "RM50.00 received from ALEX SAMPLE on 20 Dec")
        shootForm("rules-sender", RuleForm(packageName = sample.packageName, sample = sample, words = "received from", outcome = RuleOutcome(RuleResult.INCOME), name = WordPlace.of("", sample.text, false, 3, 4)), ThemePalette.Dark)
    }

    @Test
    fun wordPicker() {
        compose.setContent { MoneyTheme { Surface(color = MoneyTheme.colors.bgSurface) { WordPickerContent("Who was paid", spent, {}, Modifier.padding(top = 20.dp), WordRange(false, 3, 4)) } } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/rules-words.png")
    }

    @Test
    fun captureWithoutApps() = shoot("capture-empty", ThemePalette.Light, CaptureUiState(loading = false, allowed = true, accounts = sample.accounts))

    @Test
    fun captureOff() = shoot("capture-off", ThemePalette.Light, CaptureUiState(loading = false))

    @Test
    fun captureOn() = shoot("capture-on", ThemePalette.Light, sample)

    @Test
    fun captureOnDark() = shoot("capture-on-dark", ThemePalette.Dark, sample)
}
