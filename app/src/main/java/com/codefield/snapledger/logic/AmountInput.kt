package com.codefield.snapledger.logic

import com.codefield.snapledger.model.Currency
import com.codefield.snapledger.model.Money

object AmountInput {
    private val PATTERN = Regex("""\d{1,3}(?:,\d{3})+(?:\.\d+)?|\d+(?:\.\d+)?|\.\d+""")

    fun parse(text: String, currency: Currency): Money? {
        val cleaned = TextNormalizer.normalize(text).trim().replace(" ", "")
        if (!PATTERN.matches(cleaned)) return null
        val parts = cleaned.replace(",", "").split('.')
        val whole = parts[0].ifEmpty { "0" }.toLongOrNull() ?: return null
        val fraction = parts.getOrNull(1).orEmpty()
        val digits = currency.fractionDigits
        if (fraction.length > digits) return null
        var factor = 1L
        repeat(digits) { factor *= 10 }
        val minor = whole * factor + (fraction.padEnd(digits, '0').ifEmpty { "0" }).toLong()
        return if (minor > 0) Money(minor, currency) else null
    }

    fun format(money: Money): String {
        val digits = money.currency.fractionDigits
        if (digits == 0) return money.minor.toString()
        var factor = 1L
        repeat(digits) { factor *= 10 }
        val fraction = (money.minor % factor).toString().padStart(digits, '0')
        return "${money.minor / factor}.$fraction"
    }
}
