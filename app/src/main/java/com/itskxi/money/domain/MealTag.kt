package com.itskxi.money.domain

import java.time.LocalTime

/**
 * Meal period tag applied to Food & Drinks entries from their time (docs/CATEGORIES.md).
 * Meals are tags, not categories, so stats can still split breakfast, lunch, dinner and supper.
 */
enum class MealTag(val label: String) {
    BREAKFAST("Breakfast"),
    LUNCH("Lunch"),
    DINNER("Dinner"),
    SUPPER("Supper"),
    ;

    companion object {
        private val BreakfastStart: LocalTime = LocalTime.of(5, 0)
        private val LunchStart: LocalTime = LocalTime.of(11, 0)
        private val DinnerStart: LocalTime = LocalTime.of(16, 0)
        private val SupperStart: LocalTime = LocalTime.of(22, 0)

        /**
         * @param time local time of the entry.
         * @return Breakfast 05:00–10:59, Lunch 11:00–15:59, Dinner 16:00–21:59, Supper 22:00–04:59.
         */
        fun forTime(time: LocalTime): MealTag = when {
            time < BreakfastStart -> SUPPER
            time < LunchStart -> BREAKFAST
            time < DinnerStart -> LUNCH
            time < SupperStart -> DINNER
            else -> SUPPER
        }
    }
}
