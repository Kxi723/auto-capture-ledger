package com.itskxi.money.ui.me

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.data.db.ImportBatch
import com.itskxi.money.domain.DefaultCategories
import com.itskxi.money.domain.MmFile
import com.itskxi.money.domain.MmKind
import com.itskxi.money.domain.MmRow
import com.itskxi.money.domain.planMoneyManagerImport
import com.itskxi.money.domain.suggestCategory
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/** The import pages with made-up data. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class ImportScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val noon = LocalDateTime.of(2026, 12, 1, 12, 0)

    private fun session(step: ImportStep): ImportSession {
        fun row(line: Int, account: String, category: String, sub: String, kind: MmKind, sen: Long, at: LocalDateTime = noon) =
            MmRow(line, at.plusMinutes(line.toLong()), account, category, sub, kind = kind, amountSen = sen)
        val plan = planMoneyManagerImport(
            MmFile(
                listOf(
                    row(2, "E-wallet", "Food & Dining", "Dining Out", MmKind.EXPENSE, 1250),
                    row(3, "E-wallet", "Transport", "Parking", MmKind.EXPENSE, 300),
                    row(4, "E-wallet", "Social", "Friends", MmKind.EXPENSE, 4000),
                    row(5, "Bank", "Salary", "Basic", MmKind.INCOME, 250000),
                    row(6, "Bank", "E-wallet", "", MmKind.TRANSFER_OUT, 20000),
                    row(7, "Old cash", "Shopping", "Gadgets", MmKind.EXPENSE, 9900, noon.minusYears(3)),
                    row(8, "Bank", "Bills", "Internet", MmKind.EXPENSE, 9900, noon.plusDays(40)),
                ),
                emptyList(),
            ),
            now = noon.plusDays(10),
        )
        val bank = ImportTarget("b", "My bank")
        return ImportSession(
            plan = plan,
            step = step,
            accounts = plan.accounts.map {
                ImportAccountRow(
                    it,
                    target = bank.takeIf { _ -> it.name == "Bank" },
                    archived = it.name == "Old cash",
                    balanceText = if (it.name == "Bank") "2,300.50" else "",
                )
            },
            categories = plan.categories.map {
                val guess = suggestCategory(it.key)
                ImportCategoryRow(it, guess.categoryId, !guess.sure)
            }.sortedByDescending { it.needsCheck },
            targets = listOf(bank),
            choices = DefaultCategories.all.map {
                CategoryEntity(it.code, it.kind, it.parentCode, it.code, it.name, it.iconKey, createdAt = noon, updatedAt = noon)
            },
        )
    }

    private fun shoot(step: ImportStep, name: String) {
        compose.setContent { MoneyTheme { ImportScreen(session(step), busy = false, actions = ImportActions()) } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun overview() = shoot(ImportStep.Overview, "import-1-overview")

    @Test fun accounts() = shoot(ImportStep.Accounts, "import-2-accounts")

    @Test fun categories() = shoot(ImportStep.Categories, "import-3-categories")

    @Test
    fun me() {
        compose.setContent {
            MoneyTheme {
                MeScreen(
                    BackupUiState(driveConnected = true),
                    MeActions(),
                    importState = ImportUiState(lastImport = ImportBatch("x", 4138, noon)),
                )
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/import-0-me.png")
    }
}
