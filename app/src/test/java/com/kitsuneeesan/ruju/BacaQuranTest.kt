package com.kitsuneeesan.ruju

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class BacaQuranTest {
    private val old = BacaTarget(BacaType.RANGE, 2, 10, 30, startDay = 100, lastDone = 5)

    @Test fun newDaysKeepProgress() = assertEquals(old.copy(days = 60), BacaQuran.target(old, BacaType.RANGE, 2, 10, 60, today = 120))

    /** Al-Ma'un (7 verses) is next. */
    @Test fun readingCounts() {
        val t = BacaTarget(BacaType.RANGE, 107, 108, 7, startDay = 100)
        assertEquals(4, t.read(107, 1, 4).ayah)
        assertEquals("a gap: jumped ahead", t, t.read(107, 5, 7))
        assertEquals("another surah", t, t.read(108, 1, 3))
        val half = t.read(107, 1, 4)
        assertEquals(listOf(null, 107 to 4, 107 to 7), listOf(t, half, half.read(107, 5, 7)).map { it.lastRead })
        assertEquals("scrolled back", half, half.read(107, 1, 3))
        val one = half.read(107, 5, 7)
        assertEquals(107 to 0, one.lastDone to one.ayah)
        assertEquals("7 of 10 verses", .7f, one.progress(), 1e-6f)
        assertEquals(true to 1f, one.read(108, 1, 3).let { it.finished to it.progress() })
    }

    /** Al-Ma'un and Al-Kawthar, 10 verses in 5 days, 2 days in: 4 should be read by now. */
    @Test fun schedule() {
        val t = BacaTarget(BacaType.RANGE, 107, 108, 5, startDay = LocalDate.now().toEpochDay() - 2)
        fun check(t: BacaTarget, done: Int, ahead: Int, perDay: Int) = assertEquals(listOf(done, ahead, perDay), listOf(t.doneVerses, t.versesAhead, t.versesPerDay))
        check(t, 0, -4, 4)
        check(t.read(107, 1, 4), 4, 0, 2)
        check(t.copy(lastDone = 107), 7, 3, 1)
        check(t.copy(lastDone = 108), 10, 6, 0)
        check(t.copy(startDay = t.startDay - 9), 0, -10, 10)  // overdue
    }

    @Test fun otherSurahsStartOver() {
        val t = BacaQuran.target(old, BacaType.RANGE, 3, 10, 30, today = 120)
        assertEquals(120L to 0, t.startDay to t.doneSurahs)
        assertEquals(1, BacaQuran.target(null, BacaType.KHATAM, 1, 114, 30, today = 120).fromSurah)
    }

    /** Against quran.com's list of the surahs in each juz. */
    @Test fun juzSurahs() = assertEquals(
        "1-2 2-2 2-3 3-4 4-4 4-5 5-6 6-7 7-8 8-9 9-11 11-12 12-14 15-16 17-18 " +
            "18-20 21-22 23-25 25-27 27-29 29-33 33-36 36-39 39-41 41-45 46-51 51-57 58-66 67-77 78-114",
        (1..30).joinToString(" ") { BacaQuran.juzRange(it).let { (from, to) -> "$from-$to" } },
    )
}
