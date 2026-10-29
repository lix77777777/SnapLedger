package com.codefield.snapledger.logic

import java.time.LocalDate

data class DateSpan(val from: LocalDate, val to: LocalDate?)

object RatePlanner {
    private const val LOOKBACK_DAYS = 7L

    fun missing(cachedFirst: LocalDate?, cachedLast: LocalDate?, earliest: LocalDate?, today: LocalDate, checkNewer: Boolean): List<DateSpan> {
        val start = (earliest ?: today).minusDays(LOOKBACK_DAYS)
        if (cachedFirst == null || cachedLast == null) return listOf(DateSpan(start, null))
        val spans = mutableListOf<DateSpan>()
        if (earliest != null && earliest.isBefore(cachedFirst)) spans += DateSpan(start, cachedFirst)
        if (checkNewer && cachedLast.isBefore(today)) spans += DateSpan(cachedLast, null)
        return spans
    }
}
