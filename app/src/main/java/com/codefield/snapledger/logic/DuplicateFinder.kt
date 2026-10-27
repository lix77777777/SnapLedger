package com.codefield.snapledger.logic

import com.codefield.snapledger.model.Entry
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

object DuplicateFinder {
    private const val WINDOW_MILLIS = 10 * 60 * 1000L

    fun find(entries: List<Entry>, draft: Entry, zone: ZoneId): Entry? = entries.firstOrNull { entry ->
        entry.id != draft.id && entry.amount == draft.amount &&
            (abs(entry.time - draft.time) <= WINDOW_MILLIS || (sameDay(entry, draft, zone) && sameMerchant(entry, draft)))
    }

    private fun sameDay(a: Entry, b: Entry, zone: ZoneId): Boolean =
        Instant.ofEpochMilli(a.time).atZone(zone).toLocalDate() == Instant.ofEpochMilli(b.time).atZone(zone).toLocalDate()

    private fun sameMerchant(a: Entry, b: Entry): Boolean =
        a.merchant.isNotBlank() && a.merchant.trim().equals(b.merchant.trim(), ignoreCase = true)
}
