package com.kitsuneeesan.ruju

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingTrackerTest {
    /** Verses of 10 words: 3 seconds each. */
    private fun clock(at: Int? = 0) = ReadingClock(at) { 10 }

    /** Ticks of 3 s on [pages], the target following along; how far it is after each. */
    private fun ReadingClock.read(vararg pages: IntRange, from: Int = 0): List<Int> {
        var at = from
        return pages.map { p -> tick(at, p, 3f)!!.also { at = it } }
    }

    @Test fun aGlanceIsNotAPage() = assertEquals(listOf(1, 2, 3, 4, 4, 4), clock().read(*Array(6) { 1..4 }))

    /** Scrolling on early is made up for on the next page; the time left over on a page isn't saved up. */
    @Test fun timeRunsOn() {
        assertEquals(listOf(1, 2, 3, 4), clock().read(1..3, 2..5, 4..6, 4..6))
        assertEquals(listOf(1, 1, 1, 1, 3, 4), clock().read(1..1, 1..1, 1..1, 1..1, 2..5, 2..5))
    }

    @Test fun jumpingAheadDoesNotCount() = assertEquals(listOf(1, 1, 1, 2), clock().read(1..3, 20..23, 20..23, 1..3))

    /** A verse longer than the screen: its end comes into view after a while. */
    @Test fun longVerse() {
        val c = ReadingClock(0) { 40 }  // 12 s
        assertEquals(listOf(0, 0, 0, 1), c.read(1..0, 1..0, 1..0, 1..1))
    }

    /** Marking a verse by hand holds until the page moves on. */
    @Test fun markedByHand() {
        val c = clock()
        c.read(1..4, 1..4, 1..4)
        assertEquals("marked back to 1", listOf(1, 1), c.read(1..4, 1..4, from = 1))
        assertEquals("scrolled", listOf(2, 3), c.read(2..5, 2..5, from = 1))
        assertEquals("another surah's turn", null, c.tick(null, 2..5, 3f))
    }

    @Test fun recitedAloud() {
        val r = RecitedVerses()
        fun at(ayah: Int, word: Int) = r.at(ayah, word, words = 4)
        assertEquals(null, at(3, 1))
        assertEquals(3..3, at(3, 4))
        assertEquals(3..4, at(5, 1))
        assertEquals("said again", 3..3, at(4, 2))
        assertEquals("skipped ahead", null, at(9, 1))
        assertEquals(9..9, at(10, 2))
    }

    @Test fun upTo() {
        val t = BacaTarget(BacaType.RANGE, 107, 110, 7, startDay = 100, lastDone = 108, ayah = 2)
        fun pos(t: BacaTarget) = t.lastDone to t.ayah
        assertEquals(listOf(106 to 3, 107 to 0, 109 to 1, 110 to 0, 108 to 2), listOf(107 to 3, 107 to 7, 110 to 1, 110 to 3, 111 to 1).map { (s, a) -> pos(t.upTo(s, a)) })
        assertEquals(listOf(2, null), listOf(109, 110).map(t::at))
    }
}
