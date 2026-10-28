package com.codefield.snapledger.model

data class OcrLine(val text: String, val top: Int = 0, val height: Int = 0)

data class OcrBox(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height: Int get() = bottom - top
}

data class ParsedReceipt(
    val amount: Money?,
    val amountCandidates: List<Money>,
    val time: Long?,
    val merchant: String?,
    val category: Category?,
    val items: List<ParsedItem> = emptyList(),
)

data class ParsedItem(val amount: Money, val time: Long?, val merchant: String?, val category: Category?)
