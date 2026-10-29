package com.codefield.snapledger.system

import com.codefield.snapledger.data.LedgerRepository
import com.codefield.snapledger.logic.RatePlanner
import com.codefield.snapledger.logic.RateTable
import com.codefield.snapledger.model.Entry
import com.codefield.snapledger.remote.RateSource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class RateUpdater(private val source: RateSource, private val repository: LedgerRepository) {
    private val mutex = Mutex()

    suspend fun update(entries: List<Entry>, today: LocalDate, zone: ZoneId, checkNewer: Boolean): Int = mutex.withLock {
        val cached = RateTable(repository.observeRates().first())
        val earliest = entries.minOfOrNull { it.time }?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
        val spans = RatePlanner.missing(cached.first?.date, cached.latest?.date, earliest, today, checkNewer)
        var saved = 0
        for (span in spans) {
            val days = source.fetch(span.from, span.to)
            if (days.isNotEmpty()) repository.saveRates(days)
            saved += days.size
        }
        saved
    }
}
