package com.codefield.snapledger.logic

import java.time.LocalDateTime
import java.time.ZoneId

object FileNameTime {
    private val PATTERN = Regex("""(?<!\d)(20\d{2})[-_.]?(\d{2})[-_.]?(\d{2})[-_. ]?(\d{2})[-_.]?(\d{2})[-_.]?(\d{2})""")

    fun parse(name: String, zone: ZoneId): Long? {
        for (m in PATTERN.findAll(name)) {
            val (year, month, day, hour, minute, second) = m.destructured
            val time = runCatching {
                LocalDateTime.of(year.toInt(), month.toInt(), day.toInt(), hour.toInt(), minute.toInt(), second.toInt())
            }.getOrNull() ?: continue
            return time.atZone(zone).toInstant().toEpochMilli()
        }
        return null
    }
}
