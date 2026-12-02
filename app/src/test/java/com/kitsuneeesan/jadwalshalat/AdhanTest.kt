package com.kitsuneeesan.jadwalshalat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class AdhanTest {
    private val date = LocalDate.of(2026, 12, 2)
    private val today = listOf("04:05", "11:45", "15:08", "18:01", "19:15").map(LocalTime::parse)
    private val tomorrow = listOf("04:06", "11:45", "15:08", "18:02", "19:16").map(LocalTime::parse)
    private fun at(t: String) = date.atTime(LocalTime.parse(t))

    @Test fun nextSwitchedOnPrayer() {
        // Only Fajr and Maghrib on.
        val on = setOf(0, 3)
        assertEquals(3 to at("18:01"), Adhan.next(on, date, today, tomorrow, at("12:00")))
        assertEquals(0 to date.plusDays(1).atTime(LocalTime.parse("04:06")), Adhan.next(on, date, today, tomorrow, at("18:01")))
        assertEquals(0 to at("04:05"), Adhan.next(on, date, today, tomorrow, at("00:30")))
        assertEquals(3 to at("18:01"), Adhan.next(setOf(3), date, today, tomorrow, LocalDateTime.of(date, LocalTime.of(18, 0, 59))))
        assertNull(Adhan.next(emptySet(), date, today, tomorrow, at("12:00")))
    }
}
