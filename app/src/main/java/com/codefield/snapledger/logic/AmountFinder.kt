package com.codefield.snapledger.logic

import com.codefield.snapledger.model.Currency
import com.codefield.snapledger.model.Money
import kotlin.math.roundToInt

internal data class AmountCandidate(
    val money: Money,
    val lineIndex: Int,
    val score: Int,
    val height: Int,
    val sign: Char? = null,
    val marked: Boolean = false,
    val balance: Boolean = false,
    val labelled: Boolean = false,
    val start: Int = 0,
    val end: Int = 0,
    val grouped: Boolean = false,
    val fraction: Boolean = false,
) {
    val moneyLike: Boolean get() = marked || grouped || fraction || sign != null || labelled
}

internal object AmountFinder {
    private val NUMBER = Regex("""(₩|¥|\$|€|KRW|CNY|RMB|USD|EUR|JPY|人民币)?\s*(\d{1,3}(?:,\d{3})+|\d+)(?:\.(\d{1,2}))?(\d)?(?!\d)\s*(원|元|円|块|KRW|CNY|RMB|USD|EUR|JPY)?""")
    private val MARKERS = Regex("""₩|¥|\$|€|KRW|CNY|RMB|USD|EUR|JPY|人民币|원|元|円|块""")

    private val STRONG = listOf(
        "결제금액", "결제 금액", "승인금액", "이용금액", "총 결제", "총결제", "합계", "총액",
        "实付", "支付金额", "付款金额", "交易金额", "合计", "总计", "total", "amount", "paid",
    )
    private val WEAK = listOf("결제", "금액", "支付", "付款", "金额", "price")
    private val NEGATIVE = listOf(
        "잔액", "누적", "한도", "포인트", "적립", "캐시백", "할인", "부가세", "과세액", "면세액", "거스름", "출금가능", "가능금액",
        "余额", "可用", "积分", "返现", "优惠", "立减", "税额",
        "balance", "limit", "point", "discount", "subtotal",
    )

    private val CJK_GAP = Regex("""(?<=[가-힣一-鿿])\s+(?=[가-힣一-鿿])""")

    private const val COUNT_SUFFIXES = "개명건회일시분초월년个次件人天期号번%"

    fun find(lines: List<String>, heights: List<Int>, documentCurrency: Currency, hasKana: Boolean): List<AmountCandidate> {
        val maxHeight = heights.maxOrNull() ?: 0
        val result = mutableListOf<AmountCandidate>()
        lines.forEachIndexed { index, rawLine ->
            if (DateTimeFinder.isStatusBar(rawLine, index)) return@forEachIndexed
            val line = blank(rawLine, DateTimeFinder.spans(rawLine))
            val label = if (isBareAmount(rawLine)) lines.getOrNull(index - 1).orEmpty() + " " + rawLine else rawLine
            val context = label.lowercase().let { it + "\n" + it.replace(CJK_GAP, "") }
            for (m in NUMBER.findAll(line)) {
                val height = heights.getOrElse(index) { 0 }
                candidate(line, m, index, context, height, maxHeight, documentCurrency, hasKana)?.let { result += it }
            }
        }
        return result.sortedWith(
            compareByDescending<AmountCandidate> { it.score }.thenByDescending { it.height }.thenBy { it.lineIndex }
        )
    }

    private fun candidate(
        line: String,
        m: MatchResult,
        index: Int,
        context: String,
        height: Int,
        maxHeight: Int,
        documentCurrency: Currency,
        hasKana: Boolean,
    ): AmountCandidate? {
        val prefix = m.groupValues[1]
        val integer = m.groupValues[2]
        val decimals = m.groupValues[3]
        val stray = m.groupValues[4]
        val suffix = m.groupValues[5]
        val numberStart = m.groups[2]!!.range.first
        val numberEnd = (m.groups[4] ?: m.groups[3] ?: m.groups[2])!!.range.last + 1
        if (numberStart > 0 && line[numberStart - 1].let { it.isDigit() || it == '.' || it == ',' }) return null
        if (line.getOrNull(numberEnd) == ',' && line.getOrNull(numberEnd + 1)?.isDigit() == true) return null
        val grouped = ',' in integer
        if (stray.isNotEmpty() && (!grouped || decimals.isNotEmpty())) return null

        val hasMarker = prefix.isNotEmpty() || suffix.isNotEmpty()
        if (!hasMarker) {
            if (!grouped && (wordBefore(line, numberStart) || line.getOrNull(numberEnd)?.let { it in 'A'..'Z' } == true)) return null
            if (!grouped && line.getOrNull(numberStart - 1)?.let { it in '가'..'힣' } == true) return null
            val next = line.drop(numberEnd).trimStart().firstOrNull()
            if (next != null && next in COUNT_SUFFIXES) return null
            if (integer.length >= 7 && !grouped) return null
            if (line.getOrNull(numberStart - 1) == '(' && line.getOrNull(numberEnd) == ')') return null
        }
        if (integer.count { it.isDigit() } >= 13) return null

        val currency = currencyOf(prefix.ifEmpty { suffix }, documentCurrency, hasKana)
        val minor = toMinor(integer, decimals, currency) ?: return null
        val markerStart = if (prefix.isNotEmpty()) m.groups[1]!!.range.first else numberStart
        val signAt = signIndex(line, markerStart)
        val sign = signAt?.let { line[it] }
        val labelled = STRONG.any { it in context }
        val balance = NEGATIVE.any { it in context }

        var score = 0
        if (hasMarker) score += 3
        if (sign == '-') score += 2
        when {
            labelled -> score += 4
            WEAK.any { it in context } -> score += 2
        }
        if (balance) score -= 6
        if (minor == 0L) score -= 5
        if (maxHeight > 0) score += (3.0 * height / maxHeight).roundToInt()
        return AmountCandidate(
            Money(minor, currency), index, score, height, sign, hasMarker, balance, labelled,
            start = signAt ?: markerStart, end = m.range.last + 1, grouped = grouped, fraction = decimals.isNotEmpty(),
        )
    }

    private fun signIndex(line: String, start: Int): Int? {
        var i = start - 1
        while (i >= 0 && line[i] == ' ') i--
        if (i < 0 || line[i] != '-' && line[i] != '+') return null
        val before = line.getOrNull(i - 1)
        return if (before == null || before.isWhitespace() || before == ':') i else null
    }

    private fun currencyOf(marker: String, fallback: Currency, hasKana: Boolean): Currency = when (marker) {
        "₩", "원", "KRW" -> Currency.KRW
        "元", "块", "CNY", "RMB", "人民币" -> Currency.CNY
        "円", "JPY" -> Currency.JPY
        "¥" -> if (hasKana) Currency.JPY else Currency.CNY
        "$", "USD" -> Currency.USD
        "€", "EUR" -> Currency.EUR
        else -> fallback
    }

    private fun toMinor(integer: String, decimals: String, currency: Currency): Long? {
        val whole = integer.replace(",", "").toLongOrNull() ?: return null
        val digits = currency.fractionDigits
        if (digits == 0) return whole
        var factor = 1L
        repeat(digits) { factor *= 10 }
        val fraction = decimals.padEnd(digits, '0').take(digits).toLong()
        return whole * factor + fraction
    }

    private fun wordBefore(line: String, start: Int): Boolean =
        line.getOrNull(start - 1)?.isAsciiLetter() == true && line.getOrNull(start - 2)?.isAsciiLetter() == true

    private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'

    private fun isBareAmount(line: String): Boolean = line.replace(MARKERS, "").none { it.isLetter() }

    private fun blank(line: String, spans: List<IntRange>): String {
        if (spans.isEmpty()) return line
        val chars = line.toCharArray()
        for (range in spans) for (i in range) chars[i] = ' '
        return String(chars)
    }
}
