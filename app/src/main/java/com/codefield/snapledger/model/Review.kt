package com.codefield.snapledger.model

import java.time.LocalDate

enum class Persona {
    COFFEE,
    FOODIE,
    COMMUTER,
    SHOPPER,
    HOME_COOK,
    FUN,
    TRAVELER,
    LEARNER,
    HEALTHY,
    HOMEBODY,
    GLOBAL,
    BALANCED,
}

data class FavoritePlace(val merchant: String, val minor: Long, val visits: Int)

data class BusiestDay(val date: LocalDate, val minor: Long, val count: Int)

enum class ReviewCard {
    COVER,
    TOP_CATEGORY,
    BIGGEST,
    FAVORITE_PLACE,
    BUSIEST_DAY,
    VERSUS_LAST_MONTH,
    FIRST_MONTH,
    PERSONA,
    SUMMARY,
}

data class MonthReview(
    val summary: MonthSummary,
    val activeDays: Int,
    val favoritePlace: FavoritePlace?,
    val busiestDay: BusiestDay?,
    val currencies: Set<Currency>,
    val foreignShare: Double,
    val persona: Persona,
    val cards: List<ReviewCard>,
)
