package com.codefield.snapledger.model

enum class Currency(val fractionDigits: Int) {
    KRW(0),
    CNY(2),
    USD(2),
    JPY(0),
    EUR(2),
}

data class Money(val minor: Long, val currency: Currency)
