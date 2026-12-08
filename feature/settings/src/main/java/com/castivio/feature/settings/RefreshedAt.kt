package com.castivio.feature.settings

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * When the lists last arrived, as the Library row says it: today's time alone, or another day's date and time. Western
 * digits in every language, as the boards' clock has them.
 */
data class RefreshedAt(val today: Boolean, val time: String, val date: String)

/**
 * [atMs] as the row says it, seen from [nowMs] in [zone]. Pure, so it is formatted in the holder and tested without a
 * device. Not `java.time`: this module compiles to minSdk 23 without desugaring.
 */
internal fun refreshedAt(atMs: Long, nowMs: Long, zone: TimeZone): RefreshedAt {
    fun day(ms: Long): Triple<Int, Int, Int> = Calendar.getInstance(zone).apply { timeInMillis = ms }
        .let { Triple(it.get(Calendar.YEAR), it.get(Calendar.MONTH), it.get(Calendar.DAY_OF_MONTH)) }
    fun format(pattern: String) = SimpleDateFormat(pattern, Locale.ROOT).apply { timeZone = zone }.format(Date(atMs))
    return RefreshedAt(today = day(atMs) == day(nowMs), time = format("HH:mm"), date = format("d-M-yyyy"))
}
