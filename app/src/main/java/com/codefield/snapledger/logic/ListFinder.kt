package com.codefield.snapledger.logic

import com.codefield.snapledger.model.Money
import com.codefield.snapledger.model.OcrLine
import java.time.ZoneId

internal data class ListRow(val amount: Money, val income: Boolean, val merchant: String?, val time: Long?)

internal object ListFinder {
    private const val SIMILAR_HEIGHT = 0.7

    private const val MIN_ROWS = 3

    private const val ROW_TAIL = 2

    fun find(texts: List<String>, lines: List<OcrLine>, candidates: List<AmountCandidate>, now: Long, zone: ZoneId): List<ListRow> {
        val usable = candidates.filterNot { it.balance }
        val signed = similarSize(usable.filter { it.sign != null })
        val marked = similarSize(usable.filter { it.marked })
        val rows = similarSize(usable.filter { isRow(texts[it.lineIndex], it) })
        val picked = when {
            signed.size >= 2 -> signed
            rows.size >= MIN_ROWS && rows.size > marked.size -> rows
            else -> marked
        }
        val amounts = picked.groupBy { it.lineIndex }.values.map { same -> same.maxBy { it.score } }
            .sortedBy { it.lineIndex }
        if (amounts.size < 2) return emptyList()
        if (amounts.any { it.labelled } && !amounts.all { it.labelled }) return emptyList()

        val names = amounts.map { MerchantFinder.onLine(texts[it.lineIndex], it.start) }
        val blocks = blocks(amounts.map { it.lineIndex }, lines, names.map { it != null })
        return amounts.mapIndexed { i, amount ->
            ListRow(
                amount = amount.money,
                income = amount.sign == '+',
                merchant = names[i] ?: MerchantFinder.near(texts, blocks[i], amount.lineIndex),
                time = DateTimeFinder.findInBlock(texts, blocks[i], now, zone),
            )
        }
    }

    private fun isRow(text: String, amount: AmountCandidate): Boolean =
        (amount.grouped || amount.marked) && atLineEnd(text, amount) && MerchantFinder.onLine(text, amount.start) != null

    fun isAmountRow(text: String, amount: AmountCandidate): Boolean =
        (amount.grouped || amount.marked || amount.sign != null) && atLineEnd(text, amount)

    private fun atLineEnd(text: String, amount: AmountCandidate): Boolean =
        text.drop(amount.end).count { !it.isWhitespace() } <= ROW_TAIL

    private fun similarSize(amounts: List<AmountCandidate>): List<AmountCandidate> {
        val max = amounts.maxOfOrNull { it.height } ?: return emptyList()
        return amounts.filter { it.height >= max * SIMILAR_HEIGHT }
    }

    private fun blocks(amountLines: List<Int>, lines: List<OcrLine>, named: List<Boolean>): List<IntRange> {
        val cuts = amountLines.zipWithNext().mapIndexed { i, (upper, lower) ->
            val order = if (named[i]) (lower - 1 downTo upper).toList() else (upper until lower).toList()
            order.maxBy { gapBelow(lines, it) } + 1
        }
        val above = amountLines[1] - cuts.first()
        val below = cuts.last() - 1 - amountLines[amountLines.size - 2]
        return amountLines.indices.map { i ->
            val first = if (i == 0) maxOf(0, amountLines[0] - above) else cuts[i - 1]
            val last = if (i == amountLines.lastIndex) minOf(lines.lastIndex, amountLines[i] + below) else cuts[i] - 1
            first..last
        }
    }

    private fun gapBelow(lines: List<OcrLine>, i: Int): Int = lines[i + 1].top - (lines[i].top + lines[i].height)
}
