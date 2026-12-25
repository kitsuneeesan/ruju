package com.kitsuneeesan.ruju

import android.content.Context
import java.time.LocalDate

/** What the user wants to accomplish: finish the whole Quran, a custom range of surahs, or one specific juz. */
enum class BacaType { KHATAM, RANGE, JUZ }

/**
 * A reading target: read from surah [fromSurah] to [toSurah] (inclusive, 1-indexed) in [days] days, starting on
 * [startDay] (epoch day). For KHATAM the range covers the entire Quran; for JUZ it covers one juz.
 *
 * Progress runs in order: every surah through [lastDone] is read, and of the one after it the first [ayah] verses. The
 * reader moves it on by itself ([read]). At [toSurah] the target is complete.
 */
data class BacaTarget(
    val type: BacaType,
    val fromSurah: Int,
    val toSurah: Int,
    val days: Int,
    val startDay: Long,
    val lastDone: Int = fromSurah - 1,   // last surah completed (fromSurah-1 means none yet)
    val ayah: Int = 0,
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

    /** The last verse read, as (surah, ayah); null before the first. */
    val lastRead get() = if (ayah > 0) lastDone + 1 to ayah else if (doneSurahs > 0) lastDone to Quran.COUNTS[lastDone - 1] else null

    val totalVerses get() = (fromSurah..toSurah).sumOf { Quran.COUNTS[it - 1] }
    val doneVerses get() = (fromSurah..lastDone.coerceAtMost(toSurah)).sumOf { Quran.COUNTS[it - 1] } + if (finished) 0 else ayah

    /** 0..1 progress by verses: surahs differ too much in length to count alike. */
    fun progress() = doneVerses.toFloat() / totalVerses

    /** Verses to read each day from now to finish by the deadline. */
    val versesPerDay get() = daysLeft.coerceAtLeast(1).let { (totalVerses - doneVerses + it - 1) / it }

    /** Verses read beyond (or, negative, short of) an even pace through yesterday; today's are still to come. */
    val versesAhead get() = doneVerses - (totalVerses * timeProgress()).toInt()

    /**
     * After verses [first]..[last] of [surah] were read. Counts only what carries on from the verses already read, so
     * jumping or flinging ahead doesn't; the last verse completes the surah.
     */
    fun read(surah: Int, first: Int, last: Int): BacaTarget = when {
        finished || surah != lastDone + 1 || first > ayah + 1 || last <= ayah -> this
        last >= Quran.COUNTS[surah - 1] -> copy(lastDone = surah, ayah = 0)
        else -> copy(ayah = last)
    }

    /** How many verses of [surah] are read, if it is the one to read next. */
    fun at(surah: Int) = ayah.takeIf { !finished && surah == lastDone + 1 }

    /** The user says they have read up to [verse] of [surah], further on or back; surahs outside the target don't count. */
    fun upTo(surah: Int, verse: Int): BacaTarget = when {
        surah !in fromSurah..toSurah -> this
        verse >= Quran.COUNTS[surah - 1] -> copy(lastDone = surah, ayah = 0)
        else -> copy(lastDone = surah - 1, ayah = verse)
    }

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
            ayah = p.getInt("ayah", 0),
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
            .putInt("ayah", t.ayah)
            .apply { if (!t.finished) remove("celebrated") }
            .apply()
        BacaWidget.refreshAsync(c)
    }

    /** Whether to celebrate now: true only the first time after the target is finished. */
    fun celebrate(c: Context): Boolean {
        if (load(c)?.finished != true || prefs(c).getBoolean("celebrated", false)) return false
        prefs(c).edit().putBoolean("celebrated", true).apply()
        return true
    }

    /** Calls [onChange] whenever the target changes, until the returned function is called. */
    fun watch(c: Context, onChange: () -> Unit): () -> Unit {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> onChange() }
        prefs(c).registerOnSharedPreferenceChangeListener(listener)
        return { prefs(c).unregisterOnSharedPreferenceChangeListener(listener) }
    }

    /** Verses [first]..[last] of [surah] were read, or recited aloud. */
    fun seen(c: Context, surah: Int, first: Int, last: Int) {
        val t = load(c) ?: return
        val now = t.read(surah, first, last)
        if (now != t) save(c, now)
    }

    /** The target to save: changing only the days keeps the start and the surahs read; reading something else starts over [today]. */
    fun target(current: BacaTarget?, type: BacaType, from: Int, to: Int, days: Int, today: Long): BacaTarget =
        if (current != null && current.type == type && current.fromSurah == from && current.toSurah == to) current.copy(days = days)
        else BacaTarget(type, from, to, days, today)

    fun clear(c: Context) {
        prefs(c).edit().clear().apply()
        BacaWidget.refreshAsync(c)
    }

    /** Where each of the 30 juz begins, as surah to verse (the same in quran.com's and alquran.cloud's data). */
    private val JUZ = listOf(
        1 to 1, 2 to 142, 2 to 253, 3 to 93, 4 to 24, 4 to 148, 5 to 82, 6 to 111, 7 to 88, 8 to 41,
        9 to 93, 11 to 6, 12 to 53, 15 to 1, 17 to 1, 18 to 75, 21 to 1, 23 to 1, 25 to 21, 27 to 56,
        29 to 46, 33 to 31, 36 to 28, 39 to 32, 41 to 47, 46 to 1, 51 to 31, 58 to 1, 67 to 1, 78 to 1,
    )

    /** The surahs (from, to) that juz [juz] (1..30) touches, whole: a juz can begin or end partway through a surah. */
    fun juzRange(juz: Int): Pair<Int, Int> {
        val (nextSurah, nextVerse) = JUZ.getOrNull(juz) ?: (115 to 1)
        return JUZ[juz - 1].first to if (nextVerse == 1) nextSurah - 1 else nextSurah
    }

    /** Total surahs for all 114 (a KHATAM target). */
    val KHATAM_RANGE = 1 to 114
}
