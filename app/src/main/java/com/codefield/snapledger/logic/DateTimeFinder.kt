package com.codefield.snapledger.logic

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

internal object DateTimeFinder {
    private val FULL_DATE = Regex("""(20\d{2})\s*[.\-/년年]\s*(\d{1,2})\s*[.,\-/월月],?\s*(\d{1,2})\s*[일日号]?""")
    private val COMPACT_DATE = Regex("""(?<!\d)(20\d{2})(0[1-9]|1[0-2])(0[1-9]|[12]\d|3[01])(?!\d)""")
    private val SHORT_DATE = Regex("""(?<![\d.])(\d{1,2})\s*(?:[월月]\s*(\d{1,2})\s*[일日号]?|/(\d{1,2}))(?![\d/])""")
    private val TIME = Regex("""(오전|오후|上午|下午|AM|PM|am|pm)?\s*(\d{1,2}):(\d{2})(?::(\d{2}))?(?:\s*(AM|PM|am|pm))?""")
    private val PHONE = Regex("""\d{2,4}-\d{3,4}-\d{4}""")
    private val STATUS_BAR = Regex("""^\d{1,2}:\d{2}(?![:\d])""")

    private val DATE_KEYS = listOf("일시", "거래일", "결제일", "승인일", "이용일", "时间", "日期", "date", "time")
    private val AFTERNOON = setOf("오후", "下午", "pm")
    private val MORNING = setOf("오전", "上午", "am")

    fun isStatusBar(line: String, index: Int): Boolean = index == 0 && STATUS_BAR.containsMatchIn(line.trimStart())

    fun spans(line: String): List<IntRange> =
        listOf(FULL_DATE, SHORT_DATE, TIME, PHONE).flatMap { regex -> regex.findAll(line).map { it.range } }

    fun find(lines: List<String>, now: Long, zone: ZoneId): Long? {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val order = lines.indices.sortedBy { i -> if (DATE_KEYS.any { lines[i].contains(it, ignoreCase = true) }) 0 else 1 }
        for (i in order) {
            val line = lines[i]
            val (date, end) = fullDate(line) ?: shortDate(line, today) ?: continue
            val time = timeIn(line.substring(end)) ?: lines.getOrNull(i + 1)?.let(::timeIn) ?: LocalTime.NOON
            return LocalDateTime.of(date, time).atZone(zone).toInstant().toEpochMilli()
        }
        for (line in lines) {
            val m = COMPACT_DATE.find(line) ?: continue
            val (year, month, day) = m.destructured
            val date = dateOrNull(year.toInt(), month.toInt(), day.toInt())?.takeUnless { it.isAfter(today.plusDays(1)) } ?: continue
            val time = timeIn(line.substring(m.range.last + 1)) ?: LocalTime.NOON
            return LocalDateTime.of(date, time).atZone(zone).toInstant().toEpochMilli()
        }
        return null
    }

    fun findInBlock(lines: List<String>, block: IntRange, now: Long, zone: ZoneId): Long? {
        val reference = Instant.ofEpochMilli(now).atZone(zone).toLocalDateTime()
        val today = reference.toLocalDate()
        fun dateIn(i: Int) = if (isStatusBar(lines[i], i)) null else fullDate(lines[i]) ?: shortDate(lines[i], today)
        var date: LocalDate? = null
        var time: LocalTime? = null
        for (i in block) {
            if (isStatusBar(lines[i], i)) continue
            val found = dateIn(i)
            if (date == null) date = found?.first
            if (time == null) time = timeIn(found?.let { lines[i].substring(it.second) } ?: lines[i])
        }
        if (date == null) date = (block.first - 1 downTo 0).firstNotNullOfOrNull { dateIn(it)?.first }
        val result = when {
            date != null -> LocalDateTime.of(date, time ?: LocalTime.NOON)
            time != null -> LocalDateTime.of(today, time).let { if (it.isAfter(reference)) it.minusDays(1) else it }
            else -> return null
        }
        return result.atZone(zone).toInstant().toEpochMilli()
    }

    private fun fullDate(line: String): Pair<LocalDate, Int>? {
        for (m in FULL_DATE.findAll(line)) {
            val (year, month, day) = m.destructured
            val date = dateOrNull(year.toInt(), month.toInt(), day.toInt()) ?: continue
            return date to m.range.last + 1
        }
        return null
    }

    private fun shortDate(line: String, today: LocalDate): Pair<LocalDate, Int>? {
        for (m in SHORT_DATE.findAll(line)) {
            val month = m.groupValues[1].toInt()
            val day = m.groupValues[2].ifEmpty { m.groupValues[3] }.toIntOrNull() ?: continue
            var date = dateOrNull(today.year, month, day) ?: continue
            if (date.isAfter(today.plusDays(1))) date = dateOrNull(today.year - 1, month, day) ?: continue
            return date to m.range.last + 1
        }
        return null
    }

    private fun dateOrNull(year: Int, month: Int, day: Int): LocalDate? =
        runCatching { LocalDate.of(year, month, day) }.getOrNull()

    private fun timeIn(text: String): LocalTime? {
        val m = TIME.find(text) ?: return null
        var hour = m.groupValues[2].toInt()
        val minute = m.groupValues[3].toInt()
        val second = m.groupValues[4].toIntOrNull() ?: 0
        val marker = m.groupValues[1].ifEmpty { m.groupValues[5] }.lowercase()
        if (marker in AFTERNOON && hour < 12) hour += 12
        if (marker in MORNING && hour == 12) hour = 0
        return runCatching { LocalTime.of(hour, minute, second) }.getOrNull()
    }
}
