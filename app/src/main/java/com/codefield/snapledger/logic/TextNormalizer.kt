package com.codefield.snapledger.logic

internal object TextNormalizer {
    fun normalize(text: String): String = buildString(text.length) {
        for (c in text) {
            append(
                when (c) {
                    in '０'..'９' -> '0' + (c - '０')
                    '，' -> ','
                    '．' -> '.'
                    '：' -> ':'
                    '－', '−', '–', '—' -> '-'
                    '＋' -> '+'
                    '￥' -> '¥'
                    '＄' -> '$'
                    '￦' -> '₩'
                    ' ' -> ' '
                    else -> c
                }
            )
        }
    }
}
