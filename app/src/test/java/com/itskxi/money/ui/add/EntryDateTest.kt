package com.itskxi.money.ui.add

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime

/** Which dates the date and time picker takes. */
@RunWith(AndroidJUnit4::class)
class EntryDateTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun pick(start: LocalDate, futureAllowed: Boolean): LocalDate? {
        var picked: LocalDateTime? = null
        compose.setContent {
            MoneyTheme { EntryDateTimePicker(start.atTime(9, 0), { picked = it }, {}, futureAllowed = futureAllowed) }
        }
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("OK").performClick()
        compose.waitForIdle()
        return picked?.toLocalDate()
    }

    @Test
    fun aDateToComeIsKeptWhereItIsAllowed() {
        val later = LocalDate.now().plusDays(40)
        assertEquals(later, pick(later, futureAllowed = true))
    }

    @Test
    fun moreThanAYearAheadIsNotTaken() =
        assertEquals(LocalDate.now().plusYears(1), pick(LocalDate.now().plusYears(2), futureAllowed = true))

    @Test
    fun elsewhereTodayIsTheLastDay() =
        assertEquals(LocalDate.now(), pick(LocalDate.now().plusDays(40), futureAllowed = false))
}
