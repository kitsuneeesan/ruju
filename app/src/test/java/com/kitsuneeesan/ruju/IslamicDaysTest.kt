package com.kitsuneeesan.ruju

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

class IslamicDaysTest {
    private fun hijri(d: LocalDate, offset: Int = 0) = Hijri.date(d, offset).let { it.get(ChronoField.MONTH_OF_YEAR) to it.get(ChronoField.DAY_OF_MONTH) }

    @Test fun everyAnnualDayComesUpWithinAYear() {
        val ids = IslamicDays.upcoming(LocalDate.of(2026, 12, 10), 0).map { it.day.id }.toSet()
        assertEquals(IslamicDays.ANNUAL.map { it.id }.toSet(), ids)
        assertEquals(IslamicDays.ANNUAL.size, IslamicDays.upcoming(LocalDate.of(2026, 12, 10), 0, 400).size)  // each day once, even past a full year
    }

    @Test fun sortedAndEachStartsOnItsHijriDate() {
        val list = IslamicDays.upcoming(LocalDate.of(2026, 12, 10), 0)
        assertEquals(list.sortedBy { it.start }.map { it.day.id }, list.map { it.day.id })
        for (o in list.filter { it.start.isAfter(LocalDate.of(2026, 12, 10)) }) assertEquals(o.day.id, o.day.month to o.day.from, hijri(o.start))
    }

    @Test fun nextBigDayFromEarlyRajabIsIsra() {
        val first = IslamicDays.upcoming(LocalDate.of(2026, 12, 10), 0).first()
        assertEquals("isra", first.day.id)
        assertTrue(IslamicDays.daysUntil(LocalDate.of(2026, 12, 10), first) in 24..28)
    }

    @Test fun dayOffsetMovesAnEventByOneDay() {
        val d = LocalDate.of(2026, 12, 10)
        val a = IslamicDays.upcoming(d, 0).first { it.day.id == "ramadan" }.start
        val b = IslamicDays.upcoming(d, 1).first { it.day.id == "ramadan" }.start
        assertEquals(a.minusDays(1), b)
    }

    @Test fun aRunningDayIsStillListedAndCountsAsToday() {
        val night23 = LocalDate.from(HijrahDate.of(1448, 9, 23))
        val o = IslamicDays.upcoming(night23, 0).first()
        assertEquals("qadr", o.day.id)
        assertTrue(o.start.isBefore(night23) && !o.end.isBefore(night23))
        assertEquals(0, IslamicDays.daysUntil(night23, o))
    }
}
