package com.codefield.snapledger.logic

import com.codefield.snapledger.model.OcrBox
import com.codefield.snapledger.model.OcrLine

object OcrLayout {
    fun lines(boxes: List<OcrBox>): List<OcrLine> {
        val rows = mutableListOf<MutableList<OcrBox>>()
        for (box in boxes.filter { it.text.isNotBlank() }.sortedBy { it.top }) {
            val row = rows.lastOrNull { row -> row.any { sameRow(it, box) } && row.none { sideBySideOverlap(it, box) } }
            if (row != null) row += box else rows += mutableListOf(box)
        }
        return rows.map { row ->
            OcrLine(
                text = row.sortedBy { it.left }.joinToString(" ") { it.text.trim() },
                top = row.minOf { it.top },
                height = row.maxOf { it.height },
            )
        }
    }

    private fun sameRow(a: OcrBox, b: OcrBox): Boolean {
        val overlap = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
        return overlap * 2 >= minOf(a.height, b.height)
    }

    private fun sideBySideOverlap(a: OcrBox, b: OcrBox): Boolean = a.left < b.right && b.left < a.right
}
