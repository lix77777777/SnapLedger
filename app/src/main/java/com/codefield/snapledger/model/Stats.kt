package com.codefield.snapledger.model

import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

data class DailyRates(val date: LocalDate, val perEuro: Map<Currency, BigDecimal>)

data class CategoryTotal(val category: Category, val minor: Long, val share: Double)

data class MerchantTotal(val merchant: String, val minor: Long, val count: Int)

data class MonthSummary(
    val month: YearMonth,
    val currency: Currency,
    val totalMinor: Long,
    val entryCount: Int,
    val byCategory: List<CategoryTotal>,
    val byDay: Map<LocalDate, Long>,
    val topMerchants: List<MerchantTotal>,
    val biggest: Entry?,
    val biggestMinor: Long,
    val previousTotalMinor: Long?,
    val unconvertedCount: Int,
)
