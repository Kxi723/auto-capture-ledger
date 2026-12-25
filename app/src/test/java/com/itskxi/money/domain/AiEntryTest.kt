package com.itskxi.money.domain

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime

@RunWith(AndroidJUnit4::class)
class AiEntryTest {
    private val now = LocalDateTime.of(2026, 12, 25, 14, 30, 20)
    private val minute = now.withSecond(0)
    private val choices = AiChoices(
        expense = listOf(AiChoice("food-id", "Food"), AiChoice("meals-id", "Food > Meals")),
        income = listOf(AiChoice("salary-id", "Salary")),
        accounts = listOf(AiChoice("wallet-id", "Wallet")),
    )

    private fun read(vararg rows: String) = parseAiEntries("""{"entries":[${rows.joinToString(",")}]}""", choices, now)

    @Test
    fun readsEverythingGiven() {
        val entry = read(
            """{"type":"expense","amount":"1,012.50","currency":"SGD","category":"E2","account":"A1","date":"2026-12-24","time":"19:05","note":" Dinner "}""",
        ).single()
        assertEquals(
            AiEntry(TransactionType.EXPENSE, 101_250, SGD, "meals-id", "wallet-id", LocalDateTime.of(2026, 12, 24, 19, 5), "Dinner"),
            entry,
        )
    }

    @Test
    fun missingPartsAreNotGuessed() {
        val entry = read("""{"type":"income","amount":"5","category":null,"note":null}""").single()
        assertEquals(AiEntry(TransactionType.INCOME, 500, MYR, null, null, minute, null), entry)
    }

    @Test
    fun trustsNothingOdd() {
        assertEquals(emptyList<AiEntry>(), read("""{"type":"expense","amount":"-5.00"}""", """{"type":"expense","amount":"about 5"}""", """{"type":"expense","amount":"0"}""", """{"amount":"5"}"""))
        // A code of the other kind, or outside the list.
        assertEquals(listOf(null, null, null), read("""{"type":"expense","amount":"5","category":"I1"}""", """{"type":"expense","amount":"5","category":"E9"}""", """{"type":"expense","amount":"5","category":"meals-id"}""").map { it.categoryId })
        for (date in listOf("2027-01-02", "2019-01-01", "25/12/2026")) {
            assertEquals(date, minute, read("""{"type":"expense","amount":"5","date":"$date","time":"08:00"}""").single().occurredAt)
        }
        // Later today has not happened yet.
        assertEquals(minute, read("""{"type":"expense","amount":"5","date":"2026-12-25","time":"23:00"}""").single().occurredAt)
        for (answer in listOf("", "Sorry", "[]", """{"entries":{}}""")) assertEquals(emptyList<AiEntry>(), parseAiEntries(answer, choices, now))
        assertEquals(1, parseAiEntries("```json\n{\"entries\":[{\"type\":\"expense\",\"amount\":\"5\"}]}\n```", choices, now).size)
    }

    @Test
    fun theQuestionHoldsNamesButNoIds() {
        val voice = aiPrompt(AiInput.Voice, choices, now)
        assertTrue("E2 expense: Food > Meals" in voice && "A1: Wallet" in voice)
        assertFalse("-id" in voice)
        assertFalse("Wallet" in aiPrompt(AiInput.Receipt, choices, now))
    }
}
