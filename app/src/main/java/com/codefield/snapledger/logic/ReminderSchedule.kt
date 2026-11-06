package com.codefield.snapledger.logic

import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

object ReminderSchedule {
    const val HOUR = 10

    fun next(now: ZonedDateTime): ZonedDateTime {
        val thisMonth = now.withDayOfMonth(1).withHour(HOUR).truncatedTo(ChronoUnit.HOURS)
        return if (now.isBefore(thisMonth)) thisMonth else thisMonth.plusMonths(1)
    }
}
