package com.codefield.snapledger.logic

import java.time.DayOfWeek
import java.time.YearMonth

object CalendarHeat {
    const val LEVELS = 4

    fun leadingBlanks(month: YearMonth, firstDay: DayOfWeek): Int = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7

    fun rows(month: YearMonth, firstDay: DayOfWeek): Int = (leadingBlanks(month, firstDay) + month.lengthOfMonth() + 6) / 7

    fun dayAt(month: YearMonth, firstDay: DayOfWeek, index: Int): Int? =
        (index - leadingBlanks(month, firstDay) + 1).takeIf { it in 1..month.lengthOfMonth() }

    fun level(minor: Long, maxMinor: Long): Int {
        if (minor <= 0 || maxMinor <= 0) return 0
        return ((LEVELS * minor + maxMinor - 1) / maxMinor).toInt().coerceIn(1, LEVELS)
    }
}
