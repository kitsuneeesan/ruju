package com.kitsuneeesan.ruju

import android.content.Context
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/** Hijri date (Umm al-Qura) with the user's -1/0/+1 day correction, since Indonesia often starts a month a day apart. */
object Hijri {
    fun offset(c: Context) = Shalat.prefs(c).getInt("hijri_offset", 0).coerceIn(-1, 1)

    fun setOffset(c: Context, days: Int) = Shalat.prefs(c).edit().putInt("hijri_offset", days.coerceIn(-1, 1)).apply()

    /** Effective Gregorian date for the Hijri calendar: advances to the next day once [maghrib] begins. */
    fun effectiveDate(now: LocalDateTime, maghrib: LocalTime): LocalDate =
        if (now.toLocalTime() >= maghrib) now.toLocalDate().plusDays(1) else now.toLocalDate()

    fun date(d: LocalDate, offset: Int): HijrahDate = HijrahDate.from(d.plusDays(offset.toLong()))

    fun isRamadan(d: LocalDate, offset: Int) = date(d, offset).get(ChronoField.MONTH_OF_YEAR) == 9

    /** The days of Ramadan of Hijri [year], under the user's day [offset], first to last (29 or 30). */
    fun ramadanDays(year: Int, offset: Int): List<LocalDate> {
        val first = HijrahDate.of(year, 9, 1)
        val start = LocalDate.from(first).minusDays(offset.toLong())
        return List(first.lengthOfMonth()) { start.plusDays(it.toLong()) }
    }

    /** The latest Ramadan begun by [today] (this one while it runs): its Hijri year and days. */
    fun lastRamadan(today: LocalDate, offset: Int): Pair<Int, List<LocalDate>> {
        val year = date(today, offset).get(ChronoField.YEAR)
        val days = ramadanDays(year, offset)
        return if (today < days.first()) (year - 1) to ramadanDays(year - 1, offset) else year to days
    }

    /** "8 Ramadan 1448", month names from R.array.hijri_months. */
    fun format(c: Context, d: LocalDate): String {
        val h = date(d, offset(c))
        return "${h.get(ChronoField.DAY_OF_MONTH)} ${c.resources.getStringArray(R.array.hijri_months)[h.get(ChronoField.MONTH_OF_YEAR) - 1]} ${h.get(ChronoField.YEAR)}"
    }

    /**
     * What to count down to while fasting: (true, imsak) or (false, iftar/maghrib); null outside Ramadan.
     * From Maghrib on, it looks at tomorrow: the evening before the 1st shows the first sahur, and after the last
     * day's Maghrib (Eid eve) there is nothing.
     */
    fun fasting(
        now: LocalDateTime, imsak: LocalTime, maghrib: LocalTime, tomorrowImsak: LocalTime,
        ramadanToday: Boolean, ramadanTomorrow: Boolean,
    ): Pair<Boolean, LocalDateTime>? {
        val date = now.toLocalDate()
        val t = now.toLocalTime()
        return when {
            t >= maghrib -> if (ramadanTomorrow) true to date.plusDays(1).atTime(tomorrowImsak) else null
            !ramadanToday -> null
            t < imsak -> true to date.atTime(imsak)
            else -> false to date.atTime(maghrib)
        }
    }
}
