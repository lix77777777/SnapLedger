package com.codefield.snapledger.logic

import com.codefield.snapledger.model.Currency
import com.codefield.snapledger.model.DailyRates
import com.codefield.snapledger.model.Money
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate

class RateTable(days: Collection<DailyRates>) {
    private val sorted = days.sortedBy { it.date }

    fun ratesFor(date: LocalDate): DailyRates? = sorted.lastOrNull { !it.date.isAfter(date) } ?: sorted.firstOrNull()

    companion object {
        val EMPTY = RateTable(emptyList())
    }
}

object CurrencyConverter {
    fun convert(money: Money, to: Currency, rates: DailyRates?): Money? {
        if (money.currency == to) return money
        val from = rates?.perEuro?.get(money.currency) ?: return null
        val target = rates.perEuro[to] ?: return null
        val major = BigDecimal(money.minor).movePointLeft(money.currency.fractionDigits)
        val converted = major.divide(from, MathContext.DECIMAL64).multiply(target)
        val minor = converted.movePointRight(to.fractionDigits).setScale(0, RoundingMode.HALF_EVEN)
        return Money(minor.longValueExact(), to)
    }
}
