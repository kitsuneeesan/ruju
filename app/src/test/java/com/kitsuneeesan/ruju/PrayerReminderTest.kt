package com.kitsuneeesan.ruju

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerReminderTest {
    private val date = LocalDate.of(2026, 12, 14)
    private val times = listOf("04:09", "11:50", "15:16", "18:04", "19:19").map(LocalTime::parse)
    private val sunrise = LocalTime.parse("05:29")
    private fun at(t: String, d: LocalDate = date) = d.atTime(LocalTime.parse(t))

    @Test fun windowsRunUntilTheNextPrayerFajrUntilSunriseIshaUntilMidnight() {
        val w = Reminder.windows(date, times, sunrise)
        assertEquals(at("04:09") to at("05:29"), w[0])
        assertEquals(at("11:50") to at("15:16"), w[1])
        assertEquals(at("18:04") to at("19:19"), w[3])
        assertEquals(at("19:19") to date.plusDays(1).atStartOfDay(), w[4])
    }

    @Test fun slotsStartAtTheTimeAndEndHalfAnHourBeforeItIsUp() {
        assertEquals(listOf(at("11:50"), at("13:18"), at("14:46")), Reminder.slots(at("11:50"), at("15:16"), 3))
        assertEquals(listOf(at("11:50"), at("14:46")), Reminder.slots(at("11:50"), at("15:16"), 2))
        assertEquals(listOf(at("11:50")), Reminder.slots(at("11:50"), at("15:16"), 1))
        // Fajr until sunrise: 80 minutes, so 0, 25 and 50 minutes in.
        assertEquals(listOf(at("04:09"), at("04:34"), at("04:59")), Reminder.slots(at("04:09"), at("05:29"), 3))
        // Isha until midnight: the last at 23:30.
        assertEquals(at("23:30"), Reminder.slots(at("19:19"), date.plusDays(1).atStartOfDay(), 3).last())
        // Shorter than half an hour: just the one at the start.
        assertEquals(listOf(at("12:00")), Reminder.slots(at("12:00"), at("12:20"), 3))
        for (n in 1..3) {
            val s = Reminder.slots(at("18:04"), at("19:19"), n)
            assertTrue(s.zipWithNext().all { (a, b) -> b.isAfter(a) })
            assertTrue(s.size <= n)
        }
    }

    private val days = listOf(Reminder.Day(date, times, sunrise), Reminder.Day(date.plusDays(1), times, sunrise))

    @Test fun nextSkipsWhatIsTickedAndTheAdhansOwnMoment() {
        val none = { _: LocalDate -> 0 }
        val notSkipped = { _: Long -> false }
        // Mid-afternoon: Asr's first reminder, at its time.
        val s = Reminder.next(days, 3, emptySet(), none, notSkipped, at("15:00"))!!
        assertEquals(2, s.prayer); assertEquals(0, s.index); assertEquals(3, s.of); assertEquals(at("15:16"), s.at)
        // At 14:00 Dhuhr's last reminder (14:46) still comes first.
        assertEquals(at("14:46"), Reminder.next(days, 3, setOf(2), none, notSkipped, at("14:00"))!!.at)
        assertEquals(1, Reminder.next(days, 3, setOf(2), none, notSkipped, at("14:00"))!!.prayer)
        // With Dhuhr ticked, it is Asr; and with Asr's adhan on, the second reminder of Asr.
        val dhuhrTicked = { d: LocalDate -> if (d == date) 1 shl 1 else 0 }
        val asr = Reminder.next(days, 3, setOf(2), dhuhrTicked, notSkipped, at("14:00"))!!
        assertEquals(2, asr.prayer); assertEquals(1, asr.index)
        // Everything today ticked: tomorrow's Fajr.
        val allToday = { d: LocalDate -> if (d == date) PrayerLog.ALL else 0 }
        val fajr = Reminder.next(days, 3, emptySet(), allToday, notSkipped, at("12:00"))!!
        assertEquals(0, fajr.prayer); assertEquals(date.plusDays(1), fajr.date)
        // After Isha's last (23:30) and nothing for tomorrow known: none.
        assertNull(Reminder.next(days.take(1), 3, emptySet(), none, notSkipped, at("23:31")))
        // Day is skipped: nothing today, jumps to tomorrow.
        val todayEpoch = date.toEpochDay()
        val skippedToday = { d: Long -> d == todayEpoch }
        val tomorrow = Reminder.next(days, 3, emptySet(), none, skippedToday, at("06:00"))!!
        assertEquals(date.plusDays(1), tomorrow.date)
    }
}
