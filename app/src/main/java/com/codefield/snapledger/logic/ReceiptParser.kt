package com.codefield.snapledger.logic

import com.codefield.snapledger.model.Currency
import com.codefield.snapledger.model.OcrLine
import com.codefield.snapledger.model.ParsedReceipt
import java.time.ZoneId

object ReceiptParser {
    private const val MAX_CANDIDATES = 5

    fun parse(lines: List<OcrLine>, now: Long, zone: ZoneId, fallbackCurrency: Currency): ParsedReceipt {
        val texts = lines.map { TextNormalizer.normalize(it.text).trim(' ', '|') }
        val all = texts.joinToString("\n")
        val hasKana = all.any { it in '぀'..'ヿ' }
        val candidates = AmountFinder.find(texts, lines.map { it.height }, documentCurrency(all, hasKana, fallbackCurrency), hasKana)
        val best = candidates.firstOrNull()
        val merchant = MerchantFinder.find(texts, best?.lineIndex)
        return ParsedReceipt(
            amount = best?.money,
            amountCandidates = candidates.filter { it === best || it.score >= 0 }.map { it.money }.distinct().take(MAX_CANDIDATES),
            time = DateTimeFinder.find(texts, now, zone),
            merchant = merchant,
            category = merchant?.let(CategoryGuesser::guess) ?: CategoryGuesser.guess(all),
        )
    }

    private fun documentCurrency(text: String, hasKana: Boolean, fallback: Currency): Currency = when {
        text.any { it in '가'..'힣' } -> Currency.KRW
        hasKana -> Currency.JPY
        text.any { it in '一'..'鿿' } -> Currency.CNY
        else -> fallback
    }
}
