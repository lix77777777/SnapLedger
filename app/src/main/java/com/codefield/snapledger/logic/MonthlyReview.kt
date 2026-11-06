package com.codefield.snapledger.logic

import com.codefield.snapledger.model.BusiestDay
import com.codefield.snapledger.model.Category
import com.codefield.snapledger.model.CategoryTotal
import com.codefield.snapledger.model.Currency
import com.codefield.snapledger.model.Entry
import com.codefield.snapledger.model.FavoritePlace
import com.codefield.snapledger.model.MonthReview
import com.codefield.snapledger.model.Persona
import com.codefield.snapledger.model.ReviewCard
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

object MonthlyReview {
    private val PERSONA_THRESHOLDS = listOf(
        Triple(Category.CAFE, 0.15, Persona.COFFEE),
        Triple(Category.FOOD, 0.40, Persona.FOODIE),
        Triple(Category.TRANSPORT, 0.25, Persona.COMMUTER),
        Triple(Category.SHOPPING, 0.30, Persona.SHOPPER),
        Triple(Category.GROCERY, 0.25, Persona.HOME_COOK),
        Triple(Category.ENTERTAINMENT, 0.20, Persona.FUN),
        Triple(Category.TRAVEL, 0.30, Persona.TRAVELER),
        Triple(Category.EDUCATION, 0.15, Persona.LEARNER),
        Triple(Category.HEALTH, 0.20, Persona.HEALTHY),
        Triple(Category.HOUSING, 0.40, Persona.HOMEBODY),
    )

    private const val GLOBAL_THRESHOLD = 0.20

    fun build(entries: List<Entry>, month: YearMonth, home: Currency, rates: RateTable, zone: ZoneId): MonthReview {
        val summary = MonthlyStats.summarize(entries, month, home, rates, zone)
        val converted = MonthlyStats.converted(entries, month, home, rates, zone)
        val total = converted.sumOf { it.second }
        val foreign = converted.filter { it.first.amount.currency != home }.sumOf { it.second }
        val foreignShare = if (total == 0L) 0.0 else foreign.toDouble() / total
        val currencies = entries.filter { YearMonth.from(date(it.time, zone)) == month }.map { it.amount.currency }.toSet()
        val busiest = summary.byDay.maxByOrNull { it.value }?.let { (day, minor) ->
            BusiestDay(day, minor, converted.count { date(it.first.time, zone) == day })
        }
        val persona = persona(summary.byCategory, foreignShare, currencies.size)
        val review = MonthReview(
            summary = summary,
            activeDays = summary.byDay.size,
            favoritePlace = favoritePlace(converted),
            busiestDay = busiest,
            currencies = currencies,
            foreignShare = foreignShare,
            persona = persona,
            cards = emptyList(),
        )
        return review.copy(cards = cards(review))
    }

    fun defaultMonth(entries: List<Entry>, today: LocalDate, zone: ZoneId): YearMonth {
        val previous = YearMonth.from(today).minusMonths(1)
        return if (entries.any { YearMonth.from(date(it.time, zone)) == previous }) previous else YearMonth.from(today)
    }

    fun persona(byCategory: List<CategoryTotal>, foreignShare: Double, currencyCount: Int): Persona {
        val scores = PERSONA_THRESHOLDS.mapNotNull { (category, threshold, persona) ->
            val share = byCategory.firstOrNull { it.category == category }?.share ?: return@mapNotNull null
            persona to share / threshold
        }.toMutableList()
        if (currencyCount >= 2) scores += Persona.GLOBAL to foreignShare / GLOBAL_THRESHOLD
        return scores.filter { it.second >= 1.0 }.maxByOrNull { it.second }?.first ?: Persona.BALANCED
    }

    fun cards(review: MonthReview): List<ReviewCard> {
        val summary = review.summary
        if (summary.entryCount == 0) return listOf(ReviewCard.COVER)
        return buildList {
            add(ReviewCard.COVER)
            if (summary.byCategory.isNotEmpty()) add(ReviewCard.TOP_CATEGORY)
            if (summary.biggest != null) add(ReviewCard.BIGGEST)
            if (review.favoritePlace != null) add(ReviewCard.FAVORITE_PLACE)
            if (review.busiestDay != null) add(ReviewCard.BUSIEST_DAY)
            add(if (summary.previousTotalMinor != null) ReviewCard.VERSUS_LAST_MONTH else ReviewCard.FIRST_MONTH)
            add(ReviewCard.PERSONA)
            add(ReviewCard.SUMMARY)
        }
    }

    private fun favoritePlace(converted: List<Pair<Entry, Long>>): FavoritePlace? =
        converted.filter { it.first.merchant.isNotBlank() }
            .groupBy { it.first.merchant.trim() }
            .map { (name, list) -> FavoritePlace(name, list.sumOf { it.second }, list.size) }
            .maxWithOrNull(compareBy<FavoritePlace> { it.visits }.thenBy { it.minor })

    private fun date(time: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
}
