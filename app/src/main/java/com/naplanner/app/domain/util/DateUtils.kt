package com.naplanner.app.domain.util

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

object DateUtils {

    fun todayEpochDay(): Long = LocalDate.now().toEpochDay()

    fun nowMinutes(): Int = LocalTime.now().let { it.hour * 60 + it.minute }

    fun localDate(epochDay: Long): LocalDate = LocalDate.ofEpochDay(epochDay)

    fun weekStartDow(weekStartKey: String): DayOfWeek = when (weekStartKey) {
        "sat" -> DayOfWeek.SATURDAY
        "sun" -> DayOfWeek.SUNDAY
        else -> DayOfWeek.MONDAY
    }

    fun weekRange(anchor: LocalDate, weekStartKey: String): Pair<LocalDate, LocalDate> {
        val ws = weekStartDow(weekStartKey)
        var d = anchor
        while (d.dayOfWeek != ws) d = d.minusDays(1)
        return d to d.plusDays(6)
    }

    fun monthRange(anchor: LocalDate): Pair<LocalDate, LocalDate> =
        anchor.withDayOfMonth(1) to anchor.withDayOfMonth(anchor.lengthOfMonth())

    fun yearRange(anchor: LocalDate): Pair<LocalDate, LocalDate> =
        LocalDate.of(anchor.year, 1, 1) to LocalDate.of(anchor.year, 12, 31)

    fun formatFullDate(epochDay: Long, locale: Locale): String =
        localDate(epochDay).format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", locale))

    fun formatMediumDate(epochDay: Long, locale: Locale): String =
        localDate(epochDay).format(DateTimeFormatter.ofPattern("EEEE, d MMM", locale))

    fun formatShortDate(epochDay: Long, locale: Locale): String =
        localDate(epochDay).format(DateTimeFormatter.ofPattern("d MMM", locale))

    fun formatMonthYear(year: Int, month: Int, locale: Locale): String =
        Month.of(month).getDisplayName(TextStyle.FULL, locale) + " " + year

    fun dayNames(weekStartKey: String, locale: Locale): List<String> {
        val ws = weekStartDow(weekStartKey)
        return (0 until 7).map { i -> ws.plus(i.toLong()).getDisplayName(TextStyle.SHORT, locale) }
    }

    fun monthNames(locale: Locale): List<String> =
        (1..12).map { Month.of(it).getDisplayName(TextStyle.SHORT, locale) }

    fun formatTime(minutes: Int): String =
        String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)
}
