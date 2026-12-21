package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class MealTagTest {

    private fun tag(hour: Int, minute: Int) = MealTag.forTime(LocalTime.of(hour, minute))

    @Test
    fun boundariesFollowCategoriesDoc() {
        assertEquals(MealTag.SUPPER, tag(4, 59))
        assertEquals(MealTag.BREAKFAST, tag(5, 0))
        assertEquals(MealTag.BREAKFAST, tag(10, 59))
        assertEquals(MealTag.LUNCH, tag(11, 0))
        assertEquals(MealTag.LUNCH, tag(15, 59))
        assertEquals(MealTag.DINNER, tag(16, 0))
        assertEquals(MealTag.DINNER, tag(21, 59))
        assertEquals(MealTag.SUPPER, tag(22, 0))
        assertEquals(MealTag.SUPPER, tag(0, 0))
    }
}
