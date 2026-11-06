package com.codefield.snapledger.data

import com.codefield.snapledger.data.db.EntryDao
import com.codefield.snapledger.data.db.RateDao
import com.codefield.snapledger.model.DailyRates
import com.codefield.snapledger.model.Entry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class LedgerRepository(
    private val entries: EntryDao,
    private val rates: RateDao,
) {
    fun observeEntries(): Flow<List<Entry>> = entries.observeAll().map { rows -> rows.mapNotNull(EntryMapper::toModel) }

    suspend fun get(id: Long): Entry? = entries.get(id)?.let(EntryMapper::toModel)

    suspend fun add(entry: Entry): Long = entries.insert(EntryMapper.toEntity(entry.copy(id = 0)))

    suspend fun addAll(list: List<Entry>) = entries.insertAll(list.map { EntryMapper.toEntity(it.copy(id = 0)) })

    suspend fun update(entry: Entry) = entries.update(EntryMapper.toEntity(entry))

    suspend fun restore(entry: Entry) {
        entries.insert(EntryMapper.toEntity(entry))
    }

    suspend fun delete(id: Long) = entries.delete(id)

    suspend fun replaceAll(list: List<Entry>) {
        entries.deleteAll()
        addAll(list)
    }

    fun observeRates(): Flow<List<DailyRates>> = rates.observeAll().map(RateMapper::toModel)

    suspend fun saveRates(days: List<DailyRates>) = rates.upsertAll(days.flatMap(RateMapper::toEntities))
}
