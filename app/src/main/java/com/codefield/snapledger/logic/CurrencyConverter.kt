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

    val first: DailyRates? get() = sorted.firstOrNull()
    val latest: DailyRates? get() = sorted.lastOrNull()

    companion object {
        val EMPTY = RateTable(emptyList())
    }
}

data class RateQuote(val units: Long, val value: BigDecimal)

object CurrencyConverter {
    private const val MAX_QUOTE_UNITS = 1_000_000L

    fun quote(from: Currency, to: Currency, rates: DailyRates?): RateQuote? {
        val fromRate = rates?.perEuro?.get(from) ?: return null
        val toRate = rates.perEuro[to] ?: return null
        val perUnit = toRate.divide(fromRate, MathContext.DECIMAL64)
        var units = 1L
        while (perUnit.multiply(BigDecimal(units)) < BigDecimal.ONE && units < MAX_QUOTE_UNITS) units *= 10
        return RateQuote(units, perUnit.multiply(BigDecimal(units)).setScale(2, RoundingMode.HALF_EVEN))
    }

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
