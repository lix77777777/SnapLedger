package com.codefield.snapledger.remote

import com.codefield.snapledger.model.Currency
import com.codefield.snapledger.model.DailyRates
import java.io.IOException
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

fun interface RateSource {
    suspend fun fetch(from: LocalDate, to: LocalDate?): List<DailyRates>
}

class FrankfurterApi(private val baseUrl: String = "https://api.frankfurter.dev/v1") : RateSource {
    override suspend fun fetch(from: LocalDate, to: LocalDate?): List<DailyRates> = withContext(Dispatchers.IO) {
        val connection = URL("$baseUrl/$from..${to ?: ""}?symbols=$SYMBOLS").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/json")
            when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_OK -> parse(connection.inputStream.bufferedReader().use { it.readText() })
                HttpURLConnection.HTTP_NOT_FOUND -> emptyList()
                else -> throw IOException("Frankfurter HTTP $code")
            }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val TIMEOUT_MS = 10_000

        private val SYMBOLS = Currency.entries.filter { it != Currency.EUR }.joinToString(",")

        internal fun parse(json: String): List<DailyRates> {
            val root = try {
                Json.parseToJsonElement(json).jsonObject
            } catch (e: IllegalArgumentException) {
                throw IOException("Frankfurter: not JSON", e)
            }
            val rates = root["rates"] as? JsonObject ?: throw IOException("Frankfurter: no rates")
            val days = if (rates.values.all { it is JsonObject }) {
                rates.mapValues { (_, value) -> value.jsonObject }
            } else {
                val date = root["date"]?.jsonPrimitive?.content ?: throw IOException("Frankfurter: no date")
                mapOf(date to rates)
            }
            return days.mapNotNull { (date, values) -> day(date, values) }.sortedBy { it.date }
        }

        private fun day(date: String, values: JsonObject): DailyRates? {
            val day = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
            val perEuro = values.mapNotNull { (code, value) ->
                val currency = Currency.entries.firstOrNull { it.name == code } ?: return@mapNotNull null
                val rate = value.jsonPrimitive.content.toBigDecimalOrNull() ?: return@mapNotNull null
                currency to rate
            }.toMap()
            return DailyRates(day, perEuro + (Currency.EUR to BigDecimal.ONE))
        }
    }
}
