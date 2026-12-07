package com.kitsuneeesan.ruju

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoField

class HijriTest {
    private val imsak = LocalTime.of(4, 29)
    private val maghrib = LocalTime.of(18, 20)
    private val tomorrowImsak = LocalTime.of(4, 29)
    private fun at(h: Int, m: Int = 0) = LocalDateTime.of(2027, 2, 8, h, m)
    private fun fasting(now: LocalDateTime, today: Boolean = true, tomorrow: Boolean = true) =
        Hijri.fasting(now, imsak, maghrib, tomorrowImsak, today, tomorrow)

    @Test fun ramadan1448StartsOnFeb8() {
        assertFalse(Hijri.isRamadan(LocalDate.of(2027, 2, 7), 0))
        assertTrue(Hijri.isRamadan(LocalDate.of(2027, 2, 8), 0))
        assertTrue(Hijri.isRamadan(LocalDate.of(2027, 2, 7), 1)) // "+1": the Hijri date runs a day ahead, so the 7th is already the 1st
        assertFalse(Hijri.isRamadan(LocalDate.of(2027, 2, 8), -1))
    }

    @Test fun offsetShiftsTheDate() {
        val d = LocalDate.of(2027, 3, 1)
        assertEquals(Hijri.date(d.plusDays(1), 0), Hijri.date(d, 1))
        assertEquals(Hijri.date(d.minusDays(1), 0), Hijri.date(d, -1))
    }

    @Test fun beforeImsakCountsDownToImsak() =
        assertEquals(true to at(4, 29), fasting(at(2)))

    @Test fun daytimeCountsDownToIftar() =
        assertEquals(false to at(18, 20), fasting(at(12)))

    @Test fun afterMaghribShowsTomorrowsSahur() =
        assertEquals(true to at(4, 29).plusDays(1), fasting(at(19)))

    @Test fun firstSahurTheEveningBefore() =
        assertEquals(true to at(4, 29).plusDays(1), fasting(at(19), today = false, tomorrow = true))

    @Test fun nothingOnEidEveOrOutsideRamadan() {
        assertNull(fasting(at(19), today = true, tomorrow = false))
        assertNull(fasting(at(12), today = false, tomorrow = false))
        assertNull(fasting(at(12), today = false, tomorrow = true)) // the day before: only from Maghrib
    }
}
