package dev.sushnt.splurge.ui

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Date labels in the style used on the designs. */
object Dates {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    private val month = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

    fun date(ts: Long): LocalDate = Instant.ofEpochMilli(ts).atZone(zone).toLocalDate()

    /** "Today", "Yesterday" or "3 Dec". */
    fun day(ts: Long): String {
        val d = date(ts)
        val today = LocalDate.now(zone)
        return when (d) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> d.format(dayMonth)
        }
    }

    fun time(ts: Long): String = Instant.ofEpochMilli(ts).atZone(zone).format(timeFmt).lowercase(Locale.ENGLISH)

    /** "Today · 8:42 pm" or "3 Dec · 8:42 pm". */
    fun dayTime(ts: Long) = "${day(ts)} · ${time(ts)}"

    /** "3 Dec 2026 · 8:14 pm" */
    fun full(ts: Long): String = "${Instant.ofEpochMilli(ts).atZone(zone).format(dayMonthYear)} · ${time(ts)}"

    fun shortDay(ts: Long): String = date(ts).format(dayMonth)

    fun monthLabel(ts: Long = System.currentTimeMillis()): String = Instant.ofEpochMilli(ts).atZone(zone).format(month)

    /** The Material date picker works in UTC midnights. */
    fun toPicker(ts: Long): Long = date(ts).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    /** Takes the picked day and keeps the original time of day. */
    fun fromPicker(picked: Long, keepTimeOf: Long): Long {
        val day = Instant.ofEpochMilli(picked).atZone(ZoneOffset.UTC).toLocalDate()
        val time = Instant.ofEpochMilli(keepTimeOf).atZone(zone).toLocalTime()
        return day.atTime(time).atZone(zone).toInstant().toEpochMilli()
    }
}
