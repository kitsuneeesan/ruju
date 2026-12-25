package com.kitsuneeesan.ruju

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit

/** What was confirmed about a day of Ramadan. A day with no record is "not recorded" and counts for nothing. */
enum class FastStatus(val code: String) { FASTING("fasting"), MISSED("missed") }

/** For a day not fasted: does it need to be made up (qadha)? Only YES adds to what is owed. */
enum class Qadha(val code: String) { YES("yes"), NO("no"), UNSURE("unsure") }

/** Why a day was not fasted; optional, and never used to decide anything. */
enum class Reason(val code: String) { SICK("sick"), MENSTRUATION("menstruation"), TRAVEL("travel"), OTHER("other"), NONE("none") }

/** A made-up day: a fast (QADHA) or settled another way (OTHER, e.g. fidyah, without Ruju judging which). */
enum class DoneKind(val code: String) { QADHA("qadha"), OTHER("other") }

/** Kind of scheduled fasting plan: making up owed Ramadan days (capped to remaining debt) or voluntary Sunnah. */
enum class PlanKind(val code: String) { QADHA("qadha"), SUNNAH("sunnah") }

/**
 * A Ramadan as kept for the user: its Hijri [year], first day [start] (epoch day) and [length] (29 or 30). Saved the
 * first time something is recorded in it, so changing the Hijri day correction later doesn't move it; the user can
 * correct it for that Ramadan alone. [reviewed]: the recap after it has been gone through.
 */
data class RamadanPeriod(val year: Int, val start: Long, val length: Int, val reviewed: Boolean = false) {
    val end get() = start + length - 1
    fun contains(day: Long) = day in start..end
    fun dayOf(day: Long) = (day - start + 1).toInt()
}

/** A day of Ramadan on [date] (epoch day) of Hijri [year]. [kept]: it fell outside a corrected period and the user chose to keep it. */
data class DayRec(
    val date: Long, val year: Int, val ramadanDay: Int, val status: FastStatus,
    val qadha: Qadha? = null, val reason: Reason? = null, val kept: Boolean = false,
)

/** Why a date can't be a made-up fast. */
enum class QadhaError { RAMADAN, EID, TASHRIQ, FUTURE, DUPLICATE }

/**
 * Kinds of fasting reminders:
 * - [DAILY]: each evening of Ramadan not yet recorded
 * - [BEFORE]: 30 and 7 days before the next Ramadan while days are owed
 * - [PLAN_EVE]: evening before a planned qadha date (niyyah & sahur prep)
 * - [PLAN_DAY]: evening of a planned qadha date (quick confirmation)
 */
enum class PuasaAlarmKind { DAILY, BEFORE, PLAN_EVE, PLAN_DAY }

/** A reminder due [at]: for Ramadan [date] (DAILY), before Ramadan (BEFORE), or a planned fast (PLAN_EVE/PLAN_DAY). */
data class PuasaAlarm(
    val kind: PuasaAlarmKind,
    val at: LocalDateTime,
    val date: LocalDate,
    val daysBefore: Int = 0,
    val planKind: PlanKind? = null,
)

/**
 * Keeping track of Ramadan fasts and making them up, without judging: only what the user confirms counts. What is owed
 * per Hijri year is the days confirmed as "to make up" plus any entered by hand (earlier Ramadans); each made-up day
 * takes off the oldest year first. Nothing is stored that can be worked out, so any correction stays consistent.
 * Everything is on the phone, in prefs "puasa" (it follows the app's Auto Backup).
 */
object Puasa {
    // ---- What is owed -------------------------------------------------------------------------------------------

    /** Days owed per Hijri year, oldest first: those confirmed "to make up" plus those entered by hand. */
    fun totals(days: Collection<DayRec>, owed: Map<Int, Int>): Map<Int, Int> {
        val m = java.util.TreeMap<Int, Int>()
        days.filter { it.qadha == Qadha.YES }.forEach { m.merge(it.year, 1, Int::plus) }
        owed.forEach { (y, n) -> if (n > 0) m.merge(y, n, Int::plus) }
        return m
    }

    /** Computes the `(year, newDays)` update for a simple +/- stepper over manual [owed] entries. */
    fun adjustManualOwed(owed: Map<Int, Int>, defaultYear: Int, delta: Int): Pair<Int, Int>? {
        if (delta == 0) return null
        if (delta > 0) {
            val next = ((owed[defaultYear] ?: 0) + delta).coerceAtMost(30)
            return defaultYear to next
        }
        val latest = owed.entries.filter { it.value > 0 }.maxByOrNull { it.key } ?: return null
        return latest.key to (latest.value + delta).coerceAtLeast(0)
    }

    class YearBalance(val year: Int, val owed: Int, val paid: Int) { val remaining get() = owed - paid }

    /** [settled] made-up days spread over the years, the oldest year with days left first. */
    fun allocate(totals: Map<Int, Int>, settled: Int): List<YearBalance> {
        var left = settled
        return totals.toSortedMap().map { (y, t) -> val p = minOf(t, left); left -= p; YearBalance(y, t, p) }
    }

    class Balance(val years: List<YearBalance>, val total: Int, val settled: Int) {
        val paid get() = minOf(total, settled)
        val remaining get() = total - paid
        /** Days made up beyond what is recorded as owed: shown as information, never an error. */
        val excess get() = maxOf(0, settled - total)
    }

    fun balance(days: Collection<DayRec>, owed: Map<Int, Int>, done: Collection<*>): Balance {
        val t = totals(days, owed)
        return Balance(allocate(t, done.size), t.values.sum(), done.size)
    }

    // ---- Periods ------------------------------------------------------------------------------------------------

    fun hijriYear(d: LocalDate, offset: Int) = Hijri.date(d, offset).get(ChronoField.YEAR)

    /** Ramadan of Hijri [year] as the calendar puts it, under the Hijri day [offset]. */
    fun estimate(year: Int, offset: Int): RamadanPeriod =
        Hijri.ramadanDays(year, offset).let { RamadanPeriod(year, it.first().toEpochDay(), it.size) }

    /** The period kept for [year], else the calendar's estimate. */
    fun effective(year: Int, saved: Map<Int, RamadanPeriod>, offset: Int) = saved[year] ?: estimate(year, offset)

    /** The Ramadan [today] falls in, or null. */
    fun currentPeriod(today: LocalDate, saved: Map<Int, RamadanPeriod>, offset: Int): RamadanPeriod? =
        hijriYear(today, offset).let { y -> (y - 1..y + 1).map { effective(it, saved, offset) }.firstOrNull { it.contains(today.toEpochDay()) } }

    /** The first day of the next Ramadan after [today] (the one running doesn't count). */
    fun nextStart(today: LocalDate, saved: Map<Int, RamadanPeriod>, offset: Int): LocalDate =
        hijriYear(today, offset).let { y ->
            (y..y + 2).map { LocalDate.ofEpochDay(effective(it, saved, offset).start) }.first { it.isAfter(today) }
        }

    fun daysUntilRamadan(today: LocalDate, saved: Map<Int, RamadanPeriod>, offset: Int) =
        ChronoUnit.DAYS.between(today, nextStart(today, saved, offset)).toInt()

    /** Today can be recorded from Fajr on ([subuh] null when unknown); earlier days any time, later ones not yet. */
    fun recordable(date: LocalDate, today: LocalDate, now: LocalTime, subuh: LocalTime?) =
        date.isBefore(today) || (date == today && (subuh == null || !now.isBefore(subuh)))

    /** Records that a corrected period left outside it and the user hasn't decided about. */
    fun orphans(days: Collection<DayRec>, saved: Map<Int, RamadanPeriod>): List<DayRec> =
        days.filter { !it.kept && saved[it.year]?.contains(it.date) == false }.sortedBy { it.date }

    // ---- Making up days ----------------------------------------------------------------------------------------

    /** Shared check for days when qadha fasting is forbidden or already completed on [date]. */
    private fun forbiddenOrDuplicate(date: LocalDate, saved: Map<Int, RamadanPeriod>, offset: Int, done: Set<Long>, editing: Long? = null): QadhaError? {
        val e = date.toEpochDay()
        val h = Hijri.date(date, offset)
        val month = h.get(ChronoField.MONTH_OF_YEAR)
        val day = h.get(ChronoField.DAY_OF_MONTH)
        if (saved.values.any { it.contains(e) } || (saved[h.get(ChronoField.YEAR)] == null && month == 9)) return QadhaError.RAMADAN
        fun on(id: String) = IslamicDays.ANNUAL.first { it.id == id }.let { month == it.month && day in it.from..it.to }
        if (on("eidfitr") || on("eidadha")) return QadhaError.EID
        if (on("tashriq")) return QadhaError.TASHRIQ
        if (e in done && e != editing) return QadhaError.DUPLICATE
        return null
    }

    /**
     * Why [date] can't be a made-up fast, or null. Not in Ramadan (the kept period, else the calendar's), on neither
     * Eid nor the days of Tashriq (by the Hijri date under [offset]), not yet to come, and not a date that already has
     * one ([editing]: the date of the record being changed).
     */
    fun validQadhaDate(date: LocalDate, today: LocalDate, saved: Map<Int, RamadanPeriod>, offset: Int, done: Set<Long>, editing: Long? = null): QadhaError? {
        forbiddenOrDuplicate(date, saved, offset, done, editing)?.let { return it }
        if (date.isAfter(today)) return QadhaError.FUTURE
        return null
    }

    /** Why [date] can't be planned as an upcoming/current fast, or null. Allows today and future valid days. */
    fun validPlanDate(
        date: LocalDate,
        saved: Map<Int, RamadanPeriod>,
        offset: Int,
        done: Set<Long>,
        sunnahDone: Set<Long> = emptySet(),
    ): QadhaError? {
        forbiddenOrDuplicate(date, saved, offset, done)?.let { return it }
        if (date.toEpochDay() in sunnahDone) return QadhaError.DUPLICATE
        return null
    }

    /** Whether another Qadha target date can be added without exceeding [balanceRemaining]. */
    fun canPlanQadha(balanceRemaining: Int, plans: Map<Long, PlanKind>, done: Set<Long>): Boolean {
        val activeQadha = plans.count { (e, k) -> k == PlanKind.QADHA && e !in done }
        return activeQadha < balanceRemaining
    }

    // ---- Recap --------------------------------------------------------------------------------------------------

    class Recap(val fasting: Int, val yes: Int, val no: Int, val unsure: Int, val unrecorded: Int)

    /** What was recorded in [p]: days fasted, to make up, not to make up, not sure, and not recorded at all. */
    fun recap(p: RamadanPeriod, days: Collection<DayRec>): Recap {
        val inside = days.filter { it.year == p.year && p.contains(it.date) }
        return Recap(
            inside.count { it.status == FastStatus.FASTING },
            inside.count { it.status == FastStatus.MISSED && it.qadha == Qadha.YES },
            inside.count { it.status == FastStatus.MISSED && it.qadha == Qadha.NO },
            inside.count { it.status == FastStatus.MISSED && it.qadha == Qadha.UNSURE },
            p.length - inside.size,
        )
    }

    /** The latest Ramadan that is over and whose recap hasn't been gone through, or null. */
    fun pendingRecap(today: LocalDate, saved: Map<Int, RamadanPeriod>): RamadanPeriod? =
        saved.values.filter { !it.reviewed && today.toEpochDay() > it.end }.maxByOrNull { it.year }

    // ---- Reminders ----------------------------------------------------------------------------------------------

    const val DEFAULT_REMIND_MINUTES = 20 * 60
    private val BEFORE_TIME = LocalTime.of(9, 0)
    private val PLAN_EVE_TIME = LocalTime.of(20, 0)
    private val PLAN_DAY_TIME = LocalTime.of(19, 30)
    val BEFORE_DAYS = listOf(30, 7)

    /** The card and the notifications ahead of Ramadan: only while days are still owed. */
    fun beforeCard(daysUntil: Int, remaining: Int) = remaining > 0 && daysUntil in 1..BEFORE_DAYS.first()

    /**
     * The next reminder after [now]: each Ramadan day's evening not yet [recorded] (when [daily]), 30 and 7 days
     * before each Ramadan in [periods] (when [before] and something is [remaining]), plus H-1 evening and day-of
     * evening reminders for every planned fast in [plans] not yet completed in [done] or [sunnahDone].
     */
    fun nextAlarm(
        now: LocalDateTime, daily: Boolean, dailyMinutes: Int, before: Boolean,
        periods: Collection<RamadanPeriod>, recorded: Set<Long>, remaining: Int,
        plans: Map<Long, PlanKind>, done: Set<Long> = emptySet(), sunnahDone: Set<Long> = emptySet(),
    ): PuasaAlarm? {
        val found = mutableListOf<PuasaAlarm>()
        val time = LocalTime.of(dailyMinutes / 60, dailyMinutes % 60)
        for (p in periods) {
            if (daily) for (e in p.start..p.end) {
                val d = LocalDate.ofEpochDay(e)
                val at = d.atTime(time)
                if (at.isAfter(now) && e !in recorded) { found += PuasaAlarm(PuasaAlarmKind.DAILY, at, d); break }
            }
            if (before && remaining > 0) for (n in BEFORE_DAYS) {
                val first = LocalDate.ofEpochDay(p.start)
                val at = first.minusDays(n.toLong()).atTime(BEFORE_TIME)
                if (at.isAfter(now)) found += PuasaAlarm(PuasaAlarmKind.BEFORE, at, first, n)
            }
        }
        for ((e, pKind) in plans) {
            if (e in done || e in sunnahDone) continue
            val target = LocalDate.ofEpochDay(e)
            val eveAt = target.minusDays(1).atTime(PLAN_EVE_TIME)
            if (eveAt.isAfter(now)) found += PuasaAlarm(PuasaAlarmKind.PLAN_EVE, eveAt, target, planKind = pKind)
            val dayAt = target.atTime(PLAN_DAY_TIME)
            if (dayAt.isAfter(now)) found += PuasaAlarm(PuasaAlarmKind.PLAN_DAY, dayAt, target, planKind = pKind)
        }
        return found.minByOrNull { it.at }
    }

    /** Convenience overload treating a bare date set as Qadha plans. */
    fun nextAlarm(
        now: LocalDateTime, daily: Boolean, dailyMinutes: Int, before: Boolean,
        periods: Collection<RamadanPeriod>, recorded: Set<Long>, remaining: Int,
        plans: Set<Long> = emptySet(), done: Set<Long> = emptySet(),
    ): PuasaAlarm? = nextAlarm(
        now, daily, dailyMinutes, before, periods, recorded, remaining,
        plans.associateWith { PlanKind.QADHA }, done,
    )

    // ---- Storage format: key -> JSON ----------------------------------------------------------------------------

    class Data(
        val periods: Map<Int, RamadanPeriod>,
        val days: Map<Long, DayRec>,
        val owed: Map<Int, Int>,
        val done: Map<Long, DoneKind>,
        val plans: Map<Long, PlanKind> = emptyMap(),
        val sunnahDone: Set<Long> = emptySet(),
    ) {
        val balance get() = balance(days.values, owed, done.keys)
    }

    fun encode(p: RamadanPeriod) = JSONObject().put("start", p.start).put("length", p.length).put("reviewed", p.reviewed).toString()
    fun encode(d: DayRec) = JSONObject().put("year", d.year).put("ramadanDay", d.ramadanDay).put("status", d.status.code)
        .put("qadha", d.qadha?.code).put("reason", d.reason?.code).put("kept", d.kept).toString()
    fun encodeOwed(days: Int) = JSONObject().put("days", days).toString()
    fun encode(k: DoneKind) = JSONObject().put("kind", k.code).toString()
    fun encodePlan(kind: PlanKind = PlanKind.QADHA) = JSONObject().put("kind", kind.code).toString()
    fun encodeSunnahDone() = JSONObject().put("done", true).toString()

    /** Reads every "period:", "day:", "owed:", "done:", "plan:" and "sunnah:" entry; invalid ones are skipped. */
    fun decode(all: Map<String, String?>): Data {
        val periods = HashMap<Int, RamadanPeriod>(); val days = HashMap<Long, DayRec>()
        val owed = HashMap<Int, Int>(); val done = HashMap<Long, DoneKind>()
        val plans = HashMap<Long, PlanKind>(); val sunnahDone = HashSet<Long>()
        for ((key, json) in all) {
            val (kind, id) = key.split(":", limit = 2).takeIf { it.size == 2 } ?: continue
            val n = id.toLongOrNull() ?: continue
            val j = runCatching { JSONObject(json ?: return@runCatching null) }.getOrNull() ?: continue
            when (kind) {
                "period" -> periods[n.toInt()] = RamadanPeriod(n.toInt(), j.optLong("start"), j.optInt("length", 30).coerceIn(29, 30), j.optBoolean("reviewed"))
                "day" -> {
                    val status = FastStatus.entries.firstOrNull { it.code == j.optString("status") } ?: continue
                    days[n] = DayRec(
                        n, j.optInt("year"), j.optInt("ramadanDay"), status,
                        Qadha.entries.firstOrNull { it.code == j.optString("qadha") }.takeIf { status == FastStatus.MISSED },
                        Reason.entries.firstOrNull { it.code == j.optString("reason") }.takeIf { status == FastStatus.MISSED }, j.optBoolean("kept"),
                    )
                }
                "owed" -> owed[n.toInt()] = j.optInt("days").coerceAtLeast(0)
                "done" -> done[n] = DoneKind.entries.firstOrNull { it.code == j.optString("kind") } ?: DoneKind.QADHA
                "plan" -> plans[n] = PlanKind.entries.firstOrNull { it.code == j.optString("kind") } ?: PlanKind.QADHA
                "sunnah" -> sunnahDone += n
            }
        }
        return Data(periods, days, owed, done, plans, sunnahDone)
    }

    // ---- On the phone -------------------------------------------------------------------------------------------

    private fun prefs(c: Context) = c.getSharedPreferences("puasa", Context.MODE_PRIVATE)

    fun load(c: Context): Data = decode(prefs(c).all.mapValues { it.value?.toString() })

    /** What changed: set the reminders again (they depend on what is recorded and owed). */
    private fun changed(c: Context) = PuasaReminder.rescheduleAsync(c)

    private fun edit(c: Context, block: android.content.SharedPreferences.Editor.() -> Unit) { prefs(c).edit().apply(block).apply(); changed(c) }

    /** Records [date] of [period] as [status]; the period is kept the first time (so it no longer follows the Hijri day correction). */
    fun record(c: Context, period: RamadanPeriod, date: Long, status: FastStatus, qadha: Qadha?, reason: Reason?) = edit(c) {
        if (!prefs(c).contains("period:${period.year}")) putString("period:${period.year}", encode(period))
        putString("day:$date", encode(DayRec(date, period.year, period.dayOf(date), status, qadha.takeIf { status == FastStatus.MISSED }, reason.takeIf { status == FastStatus.MISSED })))
    }

    fun clearDay(c: Context, date: Long) = edit(c) { remove("day:$date") }

    /** Keeps a record that a corrected period left outside it. */
    fun keepDay(c: Context, d: DayRec) = edit(c) { putString("day:${d.date}", encode(d.copy(kept = true))) }

    /** Days owed by hand for Hijri [year]; 0 removes it. */
    fun setOwed(c: Context, year: Int, days: Int) = edit(c) { if (days > 0) putString("owed:$year", encodeOwed(days)) else remove("owed:$year") }

    fun adjustOwed(c: Context, defaultYear: Int, delta: Int) {
        val (year, next) = adjustManualOwed(load(c).owed, defaultYear, delta) ?: return
        setOwed(c, year, next)
    }

    fun setDone(c: Context, date: Long, kind: DoneKind) = edit(c) {
        putString("done:$date", encode(kind))
        remove("plan:$date")
        remove("sunnah:$date")
    }

    fun removeDone(c: Context, date: Long) = edit(c) { remove("done:$date") }

    fun setSunnahDone(c: Context, date: Long) = edit(c) {
        putString("sunnah:$date", encodeSunnahDone())
        remove("plan:$date")
    }

    fun removeSunnahDone(c: Context, date: Long) = edit(c) { remove("sunnah:$date") }

    fun addPlan(c: Context, date: Long, kind: PlanKind = PlanKind.QADHA) = edit(c) { putString("plan:$date", encodePlan(kind)) }

    fun removePlan(c: Context, date: Long) = edit(c) { remove("plan:$date") }

    fun movePlan(c: Context, from: Long, to: Long, kind: PlanKind = PlanKind.QADHA) = edit(c) {
        remove("plan:$from")
        putString("plan:$to", encodePlan(kind))
    }

    fun setPeriod(c: Context, p: RamadanPeriod) = edit(c) { putString("period:${p.year}", encode(p)) }

    fun markReviewed(c: Context, p: RamadanPeriod) = setPeriod(c, p.copy(reviewed = true))

    fun remindDaily(c: Context) = prefs(c).getBoolean("remind_daily", false)
    fun remindMinutes(c: Context) = prefs(c).getInt("remind_daily_time", DEFAULT_REMIND_MINUTES)
    fun remindBefore(c: Context) = prefs(c).getBoolean("remind_before", false)
    /** The daily reminder was offered once, when Ramadan began. */
    fun offered(c: Context) = prefs(c).getBoolean("offered", false)

    fun setRemindDaily(c: Context, on: Boolean) = edit(c) { putBoolean("remind_daily", on) }
    fun setRemindMinutes(c: Context, minutes: Int) = edit(c) { putInt("remind_daily_time", minutes) }
    fun setRemindBefore(c: Context, on: Boolean) = edit(c) { putBoolean("remind_before", on) }
    fun setOffered(c: Context) = prefs(c).edit().putBoolean("offered", true).apply()
}
