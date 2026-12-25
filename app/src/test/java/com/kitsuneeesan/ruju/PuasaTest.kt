package com.kitsuneeesan.ruju

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.chrono.HijrahDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PuasaTest {
    private val today = LocalDate.of(2026, 12, 15)  // Rajab 1448; Ramadan 1447 is over, Ramadan 1448 begins on 8 February 2027
    private fun hijri(y: Int, m: Int, d: Int) = LocalDate.from(HijrahDate.of(y, m, d))
    private fun rec(date: Long, year: Int, status: FastStatus = FastStatus.MISSED, qadha: Qadha? = Qadha.YES) =
        DayRec(date, year, 1, status, if (status == FastStatus.MISSED) qadha else null)

    // ---- Balance ----------------------------------------------------------------------------------------------

    @Test fun owedIsTheDaysToMakeUpPlusThoseEnteredLessThoseMadeUp() {
        val days = listOf(rec(1, 1447), rec(2, 1447), rec(3, 1447, qadha = Qadha.NO), rec(4, 1447, qadha = Qadha.UNSURE), rec(5, 1447, FastStatus.FASTING))
        // Only the "yes" day and none of: not-to-make-up, not sure, fasted, not recorded.
        assertEquals(2, Puasa.balance(days, emptyMap(), emptyList<Long>()).total)
        assertEquals(2 + 3, Puasa.balance(days, mapOf(1447 to 3), emptyList<Long>()).total)
        val b = Puasa.balance(days, mapOf(1446 to 4), listOf(10L, 11L, 12L))
        assertEquals(6, b.total); assertEquals(3, b.paid); assertEquals(3, b.remaining); assertEquals(0, b.excess)
    }

    @Test fun madeUpDaysTakeOffTheOldestYearFirstAndAreWorkedOutAgainFromWhatIsThere() {
        val totals = mapOf(1447 to 2, 1446 to 3, 1448 to 1)
        val a = Puasa.allocate(totals, 4)
        assertEquals(listOf(1446, 1447, 1448), a.map { it.year })
        assertEquals(listOf(3, 1, 0), a.map { it.paid })
        assertEquals(listOf(0, 1, 1), a.map { it.remaining })
        // The oldest year's days are gone (records deleted): the same made-up days now fall on the next year.
        val b = Puasa.allocate(mapOf(1447 to 2, 1448 to 1), 4)
        assertEquals(listOf(2, 1), b.map { it.paid })
        assertEquals(0, Puasa.balance(emptyList(), mapOf(1447 to 2, 1448 to 1), List(4) { it }).remaining)
    }

    @Test fun moreMadeUpThanOwedIsInformationNotAnError() {
        val b = Puasa.balance(listOf(rec(1, 1447)), emptyMap(), List(3) { it })
        assertEquals(0, b.remaining); assertEquals(1, b.paid); assertEquals(2, b.excess)
        val none = Puasa.balance(emptyList(), emptyMap(), emptyList<Long>())  // nothing at all: no division, no error
        assertEquals(0, none.total); assertEquals(0, none.remaining); assertTrue(none.years.isEmpty())
    }

    // ---- Periods ----------------------------------------------------------------------------------------------

    @Test fun aKeptPeriodDoesNotFollowTheHijriDayCorrection() {
        val estimate0 = Puasa.estimate(1448, 0)
        assertEquals(LocalDate.of(2027, 2, 8).toEpochDay(), estimate0.start)
        assertEquals(estimate0.start - 1, Puasa.estimate(1448, 1).start)
        val kept = mapOf(1448 to estimate0)
        for (offset in -1..1) assertEquals(estimate0, Puasa.effective(1448, kept, offset))
        assertEquals(Puasa.estimate(1448, 1), Puasa.effective(1448, emptyMap(), 1))  // not kept yet: follows it
    }

    @Test fun aTwentyNineDayPeriodHasNoThirtiethDay() {
        val p = RamadanPeriod(1448, LocalDate.of(2027, 2, 8).toEpochDay(), 29)
        assertEquals(29, (p.start..p.end).count())
        assertTrue(p.contains(p.start + 28)); assertFalse(p.contains(p.start + 29))
        assertEquals(29, p.dayOf(p.start + 28))
    }

    @Test fun theCurrentPeriodAndTheNextOneAreFound() {
        val p = Puasa.estimate(1448, 0)
        assertNull(Puasa.currentPeriod(today, emptyMap(), 0))
        assertEquals(p, Puasa.currentPeriod(LocalDate.ofEpochDay(p.start + 3), emptyMap(), 0))
        assertEquals(55, Puasa.daysUntilRamadan(today, emptyMap(), 0))
        // While it runs the "next" one is next year's (not this one).
        assertEquals(Puasa.estimate(1449, 0).start, Puasa.nextStart(LocalDate.ofEpochDay(p.start + 3), emptyMap(), 0).toEpochDay())
        assertEquals(Puasa.estimate(1449, 0).start, Puasa.nextStart(LocalDate.ofEpochDay(p.start), emptyMap(), 0).toEpochDay())
    }

    @Test fun todayCanBeRecordedFromFajrEarlierDaysAnyTimeLaterOnesNot() {
        val subuh = LocalTime.of(4, 20)
        assertTrue(Puasa.recordable(today.minusDays(5), today, LocalTime.of(1, 0), subuh))
        assertFalse(Puasa.recordable(today, today, LocalTime.of(3, 0), subuh))
        assertTrue(Puasa.recordable(today, today, LocalTime.of(4, 20), subuh))
        assertTrue(Puasa.recordable(today, today, LocalTime.of(3, 0), null))
        assertFalse(Puasa.recordable(today.plusDays(1), today, LocalTime.of(23, 0), subuh))
    }

    @Test fun recordsAcorrectedPeriodLeavesOutsideAreFlaggedUntilKept() {
        val start = LocalDate.of(2026, 2, 18).toEpochDay()
        val day30 = rec(start + 29, 1447)
        val inside = rec(start + 3, 1447)
        val data = listOf(day30, inside)
        assertTrue(Puasa.orphans(data, mapOf(1447 to RamadanPeriod(1447, start, 30))).isEmpty())
        assertEquals(listOf(day30), Puasa.orphans(data, mapOf(1447 to RamadanPeriod(1447, start, 29))))
        assertTrue(Puasa.orphans(listOf(day30.copy(kept = true), inside), mapOf(1447 to RamadanPeriod(1447, start, 29))).isEmpty())
        assertTrue(Puasa.orphans(data, emptyMap()).isEmpty())  // no kept period, nothing to fall outside of
    }

    // ---- Making up a day ---------------------------------------------------------------------------------------

    @Test fun aMadeUpDayCantBeInRamadanOnEidOrTashriqNotYetComeOrTakenAlready() {
        fun check(d: LocalDate, saved: Map<Int, RamadanPeriod> = emptyMap(), offset: Int = 0, done: Set<Long> = emptySet(), editing: Long? = null) =
            Puasa.validQadhaDate(d, today, saved, offset, done, editing)
        assertNull(check(LocalDate.of(2026, 12, 1)))
        // Ramadan 1447 by the calendar: any day of it (18 February to 19 March 2026).
        assertEquals(QadhaError.RAMADAN, check(LocalDate.of(2026, 3, 1)))
        assertEquals(QadhaError.RAMADAN, check(Puasa.estimate(1447, 0).let { LocalDate.ofEpochDay(it.end) }))
        assertEquals(QadhaError.EID, check(hijri(1447, 10, 1)))                  // 1 Shawwal
        assertEquals(QadhaError.EID, check(hijri(1447, 12, 10)))                 // 10 Dhu al-Hijjah
        for (d in 11..13) assertEquals(QadhaError.TASHRIQ, check(hijri(1447, 12, d)))
        assertNull(check(hijri(1447, 12, 14)))
        assertNull(check(hijri(1447, 10, 2)))                                     // the day after Eid
        assertEquals(QadhaError.FUTURE, check(today.plusDays(1)))
        assertNull(check(today))
        val d = LocalDate.of(2026, 12, 3)
        assertEquals(QadhaError.DUPLICATE, check(d, done = setOf(d.toEpochDay())))
        assertNull(check(d, done = setOf(d.toEpochDay()), editing = d.toEpochDay()))  // the record being changed may keep its date
        // Eid by the Hijri date under the offset in use.
        assertEquals(QadhaError.EID, check(hijri(1447, 10, 1).minusDays(1), offset = 1))
        assertEquals(QadhaError.RAMADAN, check(hijri(1447, 10, 1).minusDays(1), offset = 0))  // without it, that day is the last of Ramadan
    }

    @Test fun aKeptPeriodDecidesWhatIsRamadanNotTheCalendar() {
        val est = Puasa.estimate(1447, 0)
        val later = mapOf(1447 to RamadanPeriod(1447, est.start + 1, 29))  // corrected: starts a day later, 29 days
        // The calendar's first day is no longer Ramadan, the corrected period's first and last days are.
        assertNull(Puasa.validQadhaDate(LocalDate.ofEpochDay(est.start), today, later, 0, emptySet()))
        assertEquals(QadhaError.RAMADAN, Puasa.validQadhaDate(LocalDate.ofEpochDay(est.start + 1), today, later, 0, emptySet()))
        assertEquals(QadhaError.RAMADAN, Puasa.validQadhaDate(LocalDate.ofEpochDay(est.start + 29), today, later, 0, emptySet()))
    }

    // ---- Recap and reminders ----------------------------------------------------------------------------------

    @Test fun theRecapCountsEachKindAndWhatWasNeverRecorded() {
        val p = RamadanPeriod(1447, 100, 30)
        val days = listOf(
            rec(100, 1447, FastStatus.FASTING), rec(101, 1447, FastStatus.FASTING), rec(102, 1447, qadha = Qadha.YES), rec(103, 1447, qadha = Qadha.YES),
            rec(104, 1447, qadha = Qadha.NO), rec(105, 1447, qadha = Qadha.UNSURE), rec(500, 1447), rec(101, 1446),
        )
        val r = Puasa.recap(p, days)
        assertEquals(listOf(2, 2, 1, 1, 30 - 6), listOf(r.fasting, r.yes, r.no, r.unsure, r.unrecorded))
    }

    @Test fun theRecapStaysUntilItIsGoneThrough() {
        val saved = mapOf(1446 to RamadanPeriod(1446, 100, 30, reviewed = true), 1447 to RamadanPeriod(1447, 400, 30), 1448 to RamadanPeriod(1448, 800, 30))
        assertNull(Puasa.pendingRecap(LocalDate.ofEpochDay(429), saved))       // 1447's last day: not over yet
        assertEquals(1447, Puasa.pendingRecap(LocalDate.ofEpochDay(430), saved)?.year)
        assertEquals(1448, Puasa.pendingRecap(LocalDate.ofEpochDay(830), saved)?.year)
        assertNull(Puasa.pendingRecap(LocalDate.ofEpochDay(830), saved + (1448 to saved.getValue(1448).copy(reviewed = true)) + (1447 to saved.getValue(1447).copy(reviewed = true))))
    }

    @Test fun theReminderBeforeRamadanIsOnlyForDaysStillOwed() {
        assertTrue(Puasa.beforeCard(30, 3)); assertTrue(Puasa.beforeCard(1, 3))
        assertFalse(Puasa.beforeCard(31, 3)); assertFalse(Puasa.beforeCard(0, 3)); assertFalse(Puasa.beforeCard(30, 0))
        val p = listOf(Puasa.estimate(1448, 0))
        val start = LocalDate.ofEpochDay(p[0].start)
        fun next(now: LocalDateTime, remaining: Int, daily: Boolean = false) =
            Puasa.nextAlarm(now, daily, Puasa.DEFAULT_REMIND_MINUTES, true, p, emptySet(), remaining)
        assertNull(next(today.atStartOfDay(), 0))
        val first = next(today.atStartOfDay(), 3)!!
        assertEquals(PuasaAlarmKind.BEFORE, first.kind); assertEquals(30, first.daysBefore)
        assertEquals(start.minusDays(30).atTime(9, 0), first.at)
        assertEquals(7, next(first.at, 3)!!.daysBefore)
        assertNull(next(start.minusDays(7).atTime(9, 0), 3))
    }

    @Test fun theDailyReminderIsOnlyForRamadanDaysNotRecordedYet() {
        val p = Puasa.estimate(1448, 0)
        val start = LocalDate.ofEpochDay(p.start)
        fun next(now: LocalDateTime, recorded: Set<Long> = emptySet(), daily: Boolean = true) =
            Puasa.nextAlarm(now, daily, 20 * 60, false, listOf(p), recorded, 0)
        assertEquals(start.atTime(20, 0), next(start.minusDays(30).atStartOfDay())!!.at)
        // Day one recorded: day two's evening. After its evening: day three's.
        assertEquals(start.plusDays(1).atTime(20, 0), next(start.atTime(8, 0), setOf(p.start))!!.at)
        assertEquals(start.plusDays(2).atTime(20, 0), next(start.plusDays(1).atTime(20, 0), setOf(p.start))!!.at)
        assertNull(next(LocalDateTime.of(2027, 5, 1, 0, 0)))                      // Ramadan is over
        assertNull(next(start.atStartOfDay(), daily = false))                      // switched off
        assertNull(next(LocalDate.ofEpochDay(p.end).atTime(20, 0)))               // the last evening has passed
    }

    // ---- Stored format ----------------------------------------------------------------------------------------

    @Test fun whatIsKeptComesBackAsItWas() {
        val period = RamadanPeriod(1447, 20500, 29, reviewed = true)
        val missed = DayRec(20510, 1447, 11, FastStatus.MISSED, Qadha.UNSURE, Reason.MENSTRUATION, kept = true)
        val fasted = DayRec(20511, 1447, 12, FastStatus.FASTING)
        val data = Puasa.decode(mapOf(
            "period:1447" to Puasa.encode(period), "day:20510" to Puasa.encode(missed), "day:20511" to Puasa.encode(fasted),
            "owed:1446" to Puasa.encodeOwed(4), "done:20600" to Puasa.encode(DoneKind.OTHER), "done:20601" to Puasa.encode(DoneKind.QADHA),
            "remind_daily" to "true", "day:junk" to "{}", "period:1448" to "not json",
        ))
        assertEquals(mapOf(1447 to period), data.periods)
        assertEquals(mapOf(20510L to missed, 20511L to fasted), data.days)
        assertEquals(mapOf(1446 to 4), data.owed)
        assertEquals(mapOf(20600L to DoneKind.OTHER, 20601L to DoneKind.QADHA), data.done)
        assertEquals(4 + 0, data.balance.total)                                      // an unsure day adds nothing; 4 owed by hand
        assertEquals(2, data.balance.paid); assertEquals(2, data.balance.remaining)
    }

    @Test fun aFastedDayKeepsNoQadhaAndNoReason() {
        val odd = Puasa.encode(DayRec(5, 1447, 1, FastStatus.FASTING, Qadha.YES, Reason.SICK))
        val d = Puasa.decode(mapOf("day:5" to odd)).days.getValue(5L)
        assertNull(d.qadha); assertNull(d.reason)
    }

    @Test fun plannedQadhaSchedulesEveAndDayRemindersAndSkipsCompleted() {
        val target = LocalDate.of(2026, 12, 28)
        val epoch = target.toEpochDay()
        // Valid future date is allowed as a plan, while Ramadan is still rejected.
        assertNull(Puasa.validPlanDate(target, emptyMap(), 0, emptySet()))
        assertEquals(QadhaError.RAMADAN, Puasa.validPlanDate(LocalDate.ofEpochDay(Puasa.estimate(1448, 0).start), emptyMap(), 0, emptySet()))
        assertEquals(QadhaError.DUPLICATE, Puasa.validPlanDate(target, emptyMap(), 0, setOf(epoch)))

        val eve = Puasa.nextAlarm(LocalDateTime.of(2026, 12, 26, 12, 0), false, 20 * 60, false, emptyList(), emptySet(), 0, setOf(epoch), emptySet())!!
        assertEquals(PuasaAlarmKind.PLAN_EVE, eve.kind)
        assertEquals(LocalDateTime.of(2026, 12, 27, 20, 0), eve.at)
        assertEquals(target, eve.date)

        val day = Puasa.nextAlarm(eve.at, false, 20 * 60, false, emptyList(), emptySet(), 0, setOf(epoch), emptySet())!!
        assertEquals(PuasaAlarmKind.PLAN_DAY, day.kind)
        assertEquals(LocalDateTime.of(2026, 12, 28, 19, 30), day.at)

        assertNull(Puasa.nextAlarm(day.at, false, 20 * 60, false, emptyList(), emptySet(), 0, setOf(epoch), emptySet()))
        // Once confirmed as done, the plan fires no more reminders.
        assertNull(Puasa.nextAlarm(LocalDateTime.of(2026, 12, 26, 12, 0), false, 20 * 60, false, emptyList(), emptySet(), 0, setOf(epoch), setOf(epoch)))
    }

    @Test fun plannedDatesDecodeAndDoNotReduceBalance() {
        val data = Puasa.decode(mapOf(
            "owed:1447" to Puasa.encodeOwed(3),
            "plan:20815" to Puasa.encodePlan(PlanKind.QADHA),
            "plan:20818" to Puasa.encodePlan(PlanKind.SUNNAH),
            "plan:20820" to "{\"planned\":true}", // legacy format defaults to QADHA
            "sunnah:20810" to Puasa.encodeSunnahDone(),
        ))
        assertEquals(mapOf(20815L to PlanKind.QADHA, 20818L to PlanKind.SUNNAH, 20820L to PlanKind.QADHA), data.plans)
        assertEquals(setOf(20810L), data.sunnahDone)
        // Neither plans nor completed Sunnah fasts reduce Qadha debt.
        assertEquals(3, data.balance.remaining)
        assertTrue(Puasa.canPlanQadha(3, data.plans, emptySet()))
        assertFalse(Puasa.canPlanQadha(2, data.plans, emptySet()))
    }

    @Test fun sunnahPlanCarriesKindIntoReminders() {
        val target = LocalDate.of(2026, 12, 30)
        val epoch = target.toEpochDay()
        val eve = Puasa.nextAlarm(
            LocalDateTime.of(2026, 12, 28, 12, 0), false, 20 * 60, false, emptyList(), emptySet(), 0,
            mapOf(epoch to PlanKind.SUNNAH), emptySet(), emptySet(),
        )!!
        assertEquals(PuasaAlarmKind.PLAN_EVE, eve.kind)
        assertEquals(PlanKind.SUNNAH, eve.planKind)
        // Once completed as Sunnah, reminders stop.
        assertNull(
            Puasa.nextAlarm(
                LocalDateTime.of(2026, 12, 28, 12, 0), false, 20 * 60, false, emptyList(), emptySet(), 0,
                mapOf(epoch to PlanKind.SUNNAH), emptySet(), setOf(epoch),
            )
        )
    }

    @Test fun simpleDebtStepperAdjustsLatestYearAndNeverGoesNegative() {
        assertEquals(1447 to 1, Puasa.adjustManualOwed(emptyMap(), 1447, 1))
        assertEquals(1447 to 5, Puasa.adjustManualOwed(mapOf(1447 to 4), 1447, 1))
        assertEquals(1447 to 30, Puasa.adjustManualOwed(mapOf(1447 to 30), 1447, 1))
        assertEquals(1447 to 2, Puasa.adjustManualOwed(mapOf(1446 to 4, 1447 to 3), 1447, -1))
        assertEquals(1446 to 3, Puasa.adjustManualOwed(mapOf(1446 to 4), 1447, -1))
        assertNull(Puasa.adjustManualOwed(emptyMap(), 1447, -1))
    }
}
