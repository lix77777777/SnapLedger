package com.codefield.snapledger.system

import android.util.Log
import com.codefield.snapledger.logic.OcrLayout
import com.codefield.snapledger.logic.ReadingChooser
import com.codefield.snapledger.logic.ReceiptParser
import com.codefield.snapledger.model.Currency
import com.codefield.snapledger.model.ParsedReceipt
import java.time.ZoneId
import kotlin.coroutines.cancellation.CancellationException

class ScreenshotReader(
    private val store: ScreenshotStore,
    private val scanner: TextScanner,
    private val debug: Boolean,
) {
    suspend fun read(name: String, fallbackCurrency: Currency, now: Long, zone: ZoneId): ParsedReceipt {
        val lines = try {
            val bitmap = store.load(name)
            if (bitmap == null) {
                emptyList()
            } else {
                val readings = try { scanner.read(bitmap) } finally { bitmap.recycle() }
                ReadingChooser.choose(readings.map(OcrLayout::lines))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "text recognition failed", e)
            emptyList()
        }
        if (debug) lines.forEach { Log.d(TAG, "top=${it.top} h=${it.height} | ${it.text}") }
        return ReceiptParser.parse(lines, now, zone, fallbackCurrency)
    }

    private companion object {
        const val TAG = "ScreenshotReader"
    }
}
