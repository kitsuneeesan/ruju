package com.kitsuneeesan.ruju

import android.content.Context
import java.time.LocalDate

/**
 * Which of the five prayers the user ticked, per day: a bitmask (bit i = prayer i, Fajr … Isha) under "d<epochDay>".
 * The prayer streak is read from this log rather than counted up, so un-ticking a prayer undoes it.
 */
object PrayerLog {
    const val ALL = 0b11111
    private const val KEEP_DAYS = 400

    fun toggle(mask: Int, prayer: Int) = mask xor (1 shl prayer)
    fun has(mask: Int, prayer: Int) = mask and (1 shl prayer) != 0
    fun count(mask: Int) = Integer.bitCount(mask and ALL)

    /** Days in a row with all five ticked, ending today, or yesterday while today is still in progress. */
    fun streak(today: Long, mask: (Long) -> Int): Int {
        var day = if (mask(today) == ALL) today else today - 1
        var n = 0
        while (n < KEEP_DAYS && mask(day) == ALL) { n++; day-- }
        return n
    }

    private fun prefs(c: Context) = c.getSharedPreferences("prayer_log", Context.MODE_PRIVATE)
    private fun today() = LocalDate.now().toEpochDay()

    fun mask(c: Context, day: Long = today()) = prefs(c).getInt("d$day", 0)

    /** Tick or un-tick [prayer] on [day]; returns the new mask. */
    @Synchronized
    fun toggle(c: Context, prayer: Int, day: Long = today()): Int {
        val p = prefs(c)
        val m = toggle(p.getInt("d$day", 0), prayer)
        val edit = p.edit().putInt("d$day", m)
        p.all.keys.filter { it.startsWith("d") && (it.drop(1).toLongOrNull() ?: day) < day - KEEP_DAYS }.forEach(edit::remove)
        edit.apply()
        val s = streak(c)
        if (s > p.getInt("best", 0)) p.edit().putInt("best", s).apply()
        return m
    }

    /** Tick [prayer] on [day] if it isn't yet (never un-ticks: for the notification's "Prayed" button); returns the mask. */
    @Synchronized
    fun mark(c: Context, prayer: Int, day: Long = today()): Int = mask(c, day).let { if (has(it, prayer)) it else toggle(c, prayer, day) }

    fun streak(c: Context): Int { val p = prefs(c); return streak(today()) { p.getInt("d$it", 0) } }
    fun best(c: Context) = prefs(c).getInt("best", 0)
}
