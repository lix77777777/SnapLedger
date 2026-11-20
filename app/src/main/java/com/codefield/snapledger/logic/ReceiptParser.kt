package com.codefield.snapledger.logic

import com.codefield.snapledger.model.Currency
import com.codefield.snapledger.model.OcrLine
import com.codefield.snapledger.model.ParsedItem
import com.codefield.snapledger.model.ParsedReceipt
import java.time.ZoneId

object ReceiptParser {
    private const val MAX_CANDIDATES = 5

    fun parse(lines: List<OcrLine>, now: Long, zone: ZoneId, fallbackCurrency: Currency): ParsedReceipt {
        val texts = lines.map { TextNormalizer.normalize(it.text).trim(' ', '|') }
        val all = texts.joinToString("\n")
        val japanese = isJapanese(all)
        val candidates = AmountFinder.find(texts, lines.map { it.height }, documentCurrency(all, japanese, fallbackCurrency), japanese)

        val items = ListFinder.find(texts, lines, candidates, now, zone)
            .filterNot { it.income }
            .map { ParsedItem(it.amount, it.time, it.merchant, it.merchant?.let(CategoryGuesser::guess)) }
        if (items.isNotEmpty()) {
            val first = items.first()
            return ParsedReceipt(
                amount = first.amount,
                amountCandidates = items.map { it.amount }.distinct().take(MAX_CANDIDATES),
                time = first.time,
                merchant = first.merchant,
                category = first.category,
                items = if (items.size >= 2) items else emptyList(),
            )
        }

        val best = candidates.firstOrNull()
        val amountRows = candidates.filter { ListFinder.isAmountRow(texts[it.lineIndex], it) }.map { it.lineIndex }.toSet()
        val merchant = MerchantFinder.find(texts, best?.lineIndex, amountRows)
        return ParsedReceipt(
            amount = best?.money,
            amountCandidates = candidates.filter { it === best || it.score >= 0 && it.moneyLike }
                .map { it.money }.distinct().take(MAX_CANDIDATES),
            time = DateTimeFinder.find(texts, now, zone),
            merchant = merchant,
            category = merchant?.let(CategoryGuesser::guess) ?: CategoryGuesser.guess(all),
        )
    }

    private fun documentCurrency(text: String, japanese: Boolean, fallback: Currency): Currency = when {
        text.any { it in '가'..'힣' } -> Currency.KRW
        japanese -> Currency.JPY
        text.any { it in '一'..'鿿' } -> Currency.CNY
        else -> fallback
    }

    private fun isJapanese(text: String): Boolean {
        val kana = text.count { it in '぀'..'ヿ' && it != '・' }
        val han = text.count { it in '一'..'鿿' }
        return kana >= 2 && kana * 4 >= han
    }
}
