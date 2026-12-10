package com.kitsuneeesan.ruju

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerLogTest {
    @Test fun toggleTicksAndUnticks() {
        val m = PrayerLog.toggle(0, 2)
        assertTrue(PrayerLog.has(m, 2)); assertFalse(PrayerLog.has(m, 1))
        assertEquals(0, PrayerLog.toggle(m, 2))
        assertEquals(5, PrayerLog.count((0..4).fold(0) { a, i -> PrayerLog.toggle(a, i) }))
    }

    private fun log(vararg full: Long, partial: Map<Long, Int> = emptyMap()): (Long) -> Int = { d -> if (d in full) PrayerLog.ALL else partial[d] ?: 0 }

    @Test fun streakCountsFullDaysEndingToday() = assertEquals(3, PrayerLog.streak(100, log(98, 99, 100)))
    @Test fun unfinishedTodayKeepsYesterdaysStreak() = assertEquals(2, PrayerLog.streak(100, log(98, 99, partial = mapOf(100L to 0b00111))))
    @Test fun aGapBreaksIt() = assertEquals(1, PrayerLog.streak(100, log(97, 98, 100)))
    @Test fun missingYesterdayAndTodayIsZero() = assertEquals(0, PrayerLog.streak(100, log(97, 98)))
    @Test fun fourOfFiveIsNotAFullDay() = assertEquals(0, PrayerLog.streak(100, log(partial = mapOf(100L to 0b01111, 99L to 0b11110))))
}
