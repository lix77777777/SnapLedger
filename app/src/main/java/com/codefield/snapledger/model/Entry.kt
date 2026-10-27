package com.codefield.snapledger.model

enum class Category {
    FOOD,
    CAFE,
    GROCERY,
    TRANSPORT,
    SHOPPING,
    HOUSING,
    ENTERTAINMENT,
    HEALTH,
    EDUCATION,
    TRAVEL,
    OTHER,
}

enum class Source { MANUAL, SCREENSHOT }

data class GeoPoint(val latitude: Double, val longitude: Double)

data class Entry(
    val id: Long = 0,
    val amount: Money,
    val category: Category,
    val merchant: String,
    val time: Long,
    val note: String = "",
    val location: GeoPoint? = null,
    val source: Source = Source.MANUAL,
    val imagePath: String? = null,
)
