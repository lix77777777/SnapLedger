package com.codefield.snapledger.logic

import com.codefield.snapledger.model.Category
import com.codefield.snapledger.model.Currency
import com.codefield.snapledger.model.Entry
import com.codefield.snapledger.model.Money
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class CsvLabels(
    val date: String,
    val time: String,
    val merchant: String,
    val category: String,
    val amount: String,
    val currency: String,
    val inHome: String,
    val note: String,
    val latitude: String,
    val longitude: String,
    val categories: Map<Category, String>,
)

object CsvExport {
    private const val BOM = "\uFEFF"
    private const val LINE_END = "\r\n"
    private val DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val TIME = DateTimeFormatter.ofPattern("HH:mm")
    private val FORMULA_START = setOf('=', '+', '-', '@', '\t', '\r')

    fun csv(entries: List<Entry>, home: Currency, rates: RateTable, zone: ZoneId, labels: CsvLabels): String {
        val header = listOf(
            labels.date, labels.time, labels.merchant, labels.category, labels.amount,
            labels.currency, labels.inHome, labels.note, labels.latitude, labels.longitude,
        )
        val rows = entries.sortedWith(compareBy<Entry> { it.time }.thenBy { it.id }).map { entry ->
            val at = Instant.ofEpochMilli(entry.time).atZone(zone)
            val converted = CurrencyConverter.convert(entry.amount, home, rates.ratesFor(at.toLocalDate()))
            listOf(
                DATE.format(at),
                TIME.format(at),
                text(entry.merchant),
                labels.categories[entry.category] ?: entry.category.name,
                plain(entry.amount),
                entry.amount.currency.name,
                converted?.let(::plain).orEmpty(),
                text(entry.note),
                entry.location?.let { coordinate(it.latitude) }.orEmpty(),
                entry.location?.let { coordinate(it.longitude) }.orEmpty(),
            )
        }
        return BOM + (listOf(header) + rows).joinToString(separator = "") { row -> row.joinToString(",") { quote(it) } + LINE_END }
    }

    internal fun plain(money: Money): String = BigDecimal(money.minor).movePointLeft(money.currency.fractionDigits).toPlainString()

    internal fun text(value: String): String = if (value.firstOrNull() in FORMULA_START) "'$value" else value

    internal fun quote(field: String): String =
        if (field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + field.replace("\"", "\"\"") + "\"" else field

    private fun coordinate(value: Double): String = String.format(Locale.US, "%.6f", value)
}
