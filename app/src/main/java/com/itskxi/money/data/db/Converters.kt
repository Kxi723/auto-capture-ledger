package com.itskxi.money.data.db

import androidx.room.TypeConverter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Stores local date-times as fixed-width text ("2026-12-20T12:40:00"), so string order equals time
 * order and range queries work. Sub-second precision is dropped.
 */
class Converters {
    @TypeConverter
    fun fromLocalDateTime(value: LocalDateTime?): String? =
        value?.truncatedTo(ChronoUnit.SECONDS)?.format(Format)

    @TypeConverter
    fun toLocalDateTime(value: String?): LocalDateTime? = value?.let { LocalDateTime.parse(it, Format) }

    @TypeConverter
    fun fromLocalDate(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun toLocalDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    private companion object {
        val Format: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
    }
}
