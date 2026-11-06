package com.codefield.snapledger.logic

import com.codefield.snapledger.model.Currency
import com.codefield.snapledger.model.Money
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object MoneyFormat {
    fun format(money: Money): String {
        val digits = money.currency.fractionDigits
        val pattern = if (digits == 0) "#,##0" else "#,##0." + "0".repeat(digits)
        val format = DecimalFormat(pattern, DecimalFormatSymbols(Locale.US))
        return symbol(money.currency) + format.format(BigDecimal(money.minor).movePointLeft(digits))
    }

    fun symbol(currency: Currency): String = when (currency) {
        Currency.KRW -> "₩"
        Currency.CNY -> "¥"
        Currency.USD -> "$"
        Currency.JPY -> "JP¥"
        Currency.EUR -> "€"
    }
}
