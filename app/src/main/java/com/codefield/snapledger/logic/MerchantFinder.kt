package com.codefield.snapledger.logic

internal object MerchantFinder {
    private val KEYS = listOf(
        "가맹점명", "가맹점", "사용처", "상호명", "상호", "결제처", "이용처",
        "商户全称", "商户名称", "商户", "收款方全称", "收款方", "商品说明", "商品", "欢迎光临",
        "merchant", "store", "welcome to",
    )

    private val STATUS = listOf(
        "결제 완료", "결제완료", "결제 성공", "결제성공", "승인", "취소", "일시불", "할부", "입금", "출금", "송금", "web발신",
        "체크카드", "신용카드", "펌뱅킹", "상세", "내역", "설정",
        "支付成功", "交易成功", "付款成功", "已支付", "支付完成", "退款", "当前状态",
        "使用", "储蓄卡", "儲蓄卡", "信用卡", "借记卡", "详情", "明细", "设置",
        "payment", "paid", "success", "completed", "receipt",
    )
    private val FIELDS = listOf("거래구분", "추가메모", "수수료")
    private val RECIPIENT = Regex("""님(에게|께)$""")
    private val AMOUNT_WITH_MARKER = Regex("""(₩|¥|\$|€)\s*\d|\d\s*(원|元|円)""")
    private const val MIN_SCORE = 2
    private const val LOOK_UP = 3
    private const val JUNK = "|•·©®@<>〈〉《》‹›«»"

    private class Option(val text: String, val score: Int)

    fun find(lines: List<String>, amountLine: Int?, amountRows: Set<Int> = emptySet()): String? {
        fun isName(i: Int): Boolean = i !in amountRows && isNameLike(clean(lines[i]))
        val nearest = amountLine?.let { line -> (line - 1 downTo maxOf(0, line - LOOK_UP)).firstOrNull(::isName) }
        val options = mutableListOf<Option>()
        lines.forEachIndexed { i, line ->
            val trimmed = clean(line)
            val key = KEYS.firstOrNull { trimmed.lowercase().startsWith(it) }
            if (key != null) {
                val value = clean(trimmed.substring(key.length).trimStart(':', ' '))
                val text = value.ifEmpty { clean(lines.getOrNull(i + 1).orEmpty()) }
                if (isNameLike(text)) options += Option(text, score(text, labelled = true, aboveAmount = false))
            } else if (isName(i)) {
                options += Option(trimmed, score(trimmed, labelled = false, aboveAmount = i == nearest))
            }
        }
        return options.filter { it.score >= MIN_SCORE }
            .sortedWith(compareByDescending<Option> { it.score }.thenBy { it.text.length })
            .firstOrNull()?.text
    }

    fun onLine(line: String, amountStart: Int): String? = clean(line.take(amountStart)).takeIf(::isNameLike)

    fun near(lines: List<String>, block: IntRange, amountLine: Int): String? =
        ((amountLine - 1 downTo block.first) + (amountLine + 1..block.last))
            .map { clean(lines[it]) }
            .firstOrNull { isNameLike(it) && '*' !in it }

    private fun score(text: String, labelled: Boolean, aboveAmount: Boolean): Int {
        var score = 0
        if (labelled) score += 3
        if (aboveAmount) score += 3
        if (CategoryGuesser.guess(text) != null) score += 4
        if ('*' in text) score -= 4
        return score
    }

    private fun clean(text: String): String =
        joinSpaced(text.trim { it.isWhitespace() || it in JUNK || it in '①'..'⓿' }.replace(RECIPIENT, ""))

    private fun joinSpaced(text: String): String {
        val parts = text.split(' ').filter { it.isNotEmpty() }
        val single = parts.count { it.length == 1 && it[0] in '가'..'힣' }
        return if (single >= 2 && single >= parts.size - 1) parts.joinToString("") else text
    }

    private fun isNameLike(text: String): Boolean {
        if (text.length !in 2..40 || text.none { it.isLetter() }) return false
        val lower = text.lowercase()
        if (STATUS.any { it in lower } || lower in KEYS || FIELDS.any { lower.startsWith(it) }) return false
        if (AMOUNT_WITH_MARKER.containsMatchIn(text) || DateTimeFinder.spans(text).isNotEmpty()) return false
        return text.count { it.isDigit() } * 2 <= text.length
    }
}
