package com.kitsuneeesan.ruju

import android.content.Context
import java.time.LocalDate

/** What the user wants to accomplish: finish the whole Quran, a custom range of surahs, or one specific juz. */
enum class BacaType { KHATAM, RANGE, JUZ }

/**
 * A reading target: read from surah [fromSurah] to [toSurah] (inclusive, 1-indexed) in [days] days, starting on
 * [startDay] (epoch day). For KHATAM the range covers the entire Quran; for JUZ it covers one juz.
 *
 * Progress is tracked by recording the last surah the user marked as done: when [lastDone] == [toSurah] the target
 * is complete.
 */
data class BacaTarget(
    val type: BacaType,
    val fromSurah: Int,
    val toSurah: Int,
    val days: Int,
    val startDay: Long,
    val lastDone: Int = fromSurah - 1,   // last surah completed (fromSurah-1 means none yet)
) {
    val totalSurahs get() = toSurah - fromSurah + 1
    val doneSurahs get() = (lastDone - fromSurah + 1).coerceAtLeast(0)
    val finished get() = lastDone >= toSurah
    val deadlineDay get() = startDay + days
    val daysLeft get() = (deadlineDay - LocalDate.now().toEpochDay()).toInt().coerceAtLeast(0)
    val daysGone get() = (LocalDate.now().toEpochDay() - startDay).toInt().coerceAtLeast(0)

    /** Surahs still to read per day on the current pace to finish by the deadline. */
    fun surahsPerDay(): Float {
        val left = toSurah - lastDone
        val dLeft = daysLeft.coerceAtLeast(1)
        return left.toFloat() / dLeft
    }

    /** 0..1 progress by surahs done. */
    fun progress() = if (totalSurahs == 0) 1f else doneSurahs.toFloat() / totalSurahs

    /** 0..1 time elapsed. */
    fun timeProgress() = if (days == 0) 1f else (daysGone.toFloat() / days).coerceIn(0f, 1f)
}

object BacaQuran {
    private fun prefs(c: Context) = c.getSharedPreferences("baca_quran", Context.MODE_PRIVATE)

    fun load(c: Context): BacaTarget? {
        val p = prefs(c)
        if (!p.contains("from")) return null
        val type = BacaType.entries.firstOrNull { it.name == p.getString("type", null) } ?: BacaType.RANGE
        return BacaTarget(
            type = type,
            fromSurah = p.getInt("from", 1),
            toSurah = p.getInt("to", 114),
            days = p.getInt("days", 30),
            startDay = p.getLong("start", LocalDate.now().toEpochDay()),
            lastDone = p.getInt("last_done", p.getInt("from", 1) - 1),
        )
    }

    fun save(c: Context, t: BacaTarget) {
        prefs(c).edit()
            .putString("type", t.type.name)
            .putInt("from", t.fromSurah)
            .putInt("to", t.toSurah)
            .putInt("days", t.days)
            .putLong("start", t.startDay)
            .putInt("last_done", t.lastDone)
            .apply()
        BacaWidget.refreshAsync(c)
    }

    fun markDone(c: Context, surah: Int) {
        val t = load(c) ?: return
        if (surah in t.fromSurah..t.toSurah && surah > t.lastDone) {
            save(c, t.copy(lastDone = surah))
        }
    }

    fun clear(c: Context) {
        prefs(c).edit().clear().apply()
        BacaWidget.refreshAsync(c)
    }

    // --- Juz boundaries (surah numbers that begin each juz, 1-indexed, length 30) ---
    // Each entry is the first surah of that juz.
    val JUZ_START = intArrayOf(
        1, 2, 2, 3, 4, 4, 5, 6, 7, 8, 9, 10, 11, 12, 15, 17, 18, 19, 20, 21,
        22, 23, 25, 26, 27, 27, 28, 29, 30, 30
    )
    val JUZ_END = intArrayOf(
        2, 2, 3, 4, 4, 5, 7, 8, 9, 10, 11, 12, 14, 15, 16, 18, 19, 20, 21, 22,
        23, 24, 25, 27, 27, 28, 29, 29, 30, 114
    )

    /** Surah range (from, to) for the given 1-indexed juz number (1..30). */
    fun juzRange(juz: Int): Pair<Int, Int> {
        val i = (juz - 1).coerceIn(0, 29)
        return JUZ_START[i] to JUZ_END[i]
    }

    /** Total surahs for all 114 (a KHATAM target). */
    val KHATAM_RANGE = 1 to 114
}
