package com.codefield.snapledger.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "entries", indices = [Index("time")])
data class EntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountMinor: Long,
    val currency: String,
    val category: String,
    val merchant: String,
    val time: Long,
    val note: String,
    val latitude: Double?,
    val longitude: Double?,
    val source: String,
    val imagePath: String?,
)

@Entity(tableName = "rates", primaryKeys = ["date", "currency"])
data class RateEntity(
    val date: String,
    val currency: String,
    val perEuro: String,
)
