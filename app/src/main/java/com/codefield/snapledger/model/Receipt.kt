package com.codefield.snapledger.model

data class OcrLine(val text: String, val top: Int = 0, val height: Int = 0)

data class ParsedReceipt(
    val amount: Money?,
    val amountCandidates: List<Money>,
    val time: Long?,
    val merchant: String?,
    val category: Category?,
)
