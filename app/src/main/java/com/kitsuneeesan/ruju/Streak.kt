package com.kitsuneeesan.ruju

import android.content.Context
import java.time.LocalDate

/**
 * Days in a row on which the user read the Quran or learned something. [record] is called from those places; a day
 * counts once. The streak is alive through the end of the day after the last one, so it only breaks on a missed day.
 */
object Streak {
    /** The streak after activity on [today], given the last active day ([last], epoch day) and the streak then. */
    fun next(last: Long, count: Int, today: Long) = when {
        last == today -> count.coerceAtLeast(1)
        last == today - 1 -> count + 1
        else -> 1
    }

    /** The streak still standing on [today] (0 when yesterday was missed). */
    fun standing(last: Long, count: Int, today: Long) = if (last == today || last == today - 1) count else 0

    private fun prefs(c: Context) = c.getSharedPreferences("streak", Context.MODE_PRIVATE)
    private fun today() = LocalDate.now().toEpochDay()

    fun record(c: Context) {
        val p = prefs(c)
        val last = p.getLong("day", -1)
        if (last == today()) return
        val count = next(last, p.getInt("count", 0), today())
        p.edit().putLong("day", today()).putInt("count", count).putInt("best", maxOf(count, p.getInt("best", 0))).apply()
    }

    fun current(c: Context) = prefs(c).let { standing(it.getLong("day", -1), it.getInt("count", 0), today()) }
    fun doneToday(c: Context) = prefs(c).getLong("day", -1) == today()
    fun best(c: Context) = prefs(c).getInt("best", 0)
}
