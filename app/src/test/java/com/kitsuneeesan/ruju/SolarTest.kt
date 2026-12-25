package com.kitsuneeesan.ruju

import org.junit.Assert.assertEquals
import org.junit.Test

class SolarTest {
    @Test fun `the last two planets hold all of Juz Amma once`() {
        assertEquals((78..114).toList(), Stages.SURAHS.flatten().sorted())
        assertEquals(Solar.COUNT, Solar.MOONS.size)
    }

    @Test fun `the plain page is for phones that can't manage the planets, or by choice`() {
        val big = 7_600_000_000L; val small = 2_800_000_000L
        fun simple(v: IqroView, es3: Boolean = true, low: Boolean = false, ram: Long = big) = IqroView.simple(v, es3, low, ram)
        assertEquals(listOf(false, false, true), IqroView.entries.map { simple(it) })
        assertEquals(listOf(true, false, true), IqroView.entries.map { simple(it, ram = small) })
        assertEquals(listOf(true, false, true), IqroView.entries.map { simple(it, low = true) })
        assertEquals(listOf(true, true, true), IqroView.entries.map { simple(it, es3 = false) })
    }

    @Test fun `only planets that stay slow while moving stutter`() {
        fun run(ms: Int, frames: Int, pauseEvery: Int = 0): Boolean {
            val p = Pace(); var t = 1L
            return (1..frames).any { i -> t += ms * 1_000_000L; if (pauseEvery > 0 && i % pauseEvery == 0) { p.pause(); t += 5_000_000_000 }; p.stutters(t) }
        }
        assertEquals(false, run(8, 500)); assertEquals(false, run(33, 500))
        assertEquals(true, run(50, 61)); assertEquals(false, run(50, 60))
        assertEquals(false, run(16, 500, pauseEvery = 3))  // the time at rest doesn't count
    }

    @Test fun `carries on with the first lesson left`() {
        val none = List(3) { false }; val all = List(3) { true }; val some = listOf(true, false, true)
        assertEquals(0 to 0, nextLesson(listOf(none, none), -1))
        assertEquals(1 to 1, nextLesson(listOf(none, some), 1))
        assertEquals(1 to 0, nextLesson(listOf(all, none), 0))
        assertEquals(null, nextLesson(listOf(all, all), 0))
    }

    @Test fun `from afar the planets are in their real order of size`() {
        val km = listOf(2440, 6052, 6371, 3390, 69911, 58232, 25362, 24622)
        assertEquals(km.indices.sortedBy { km[it] }, Solar.FAR.indices.sortedBy { Solar.FAR[it] })
        assertEquals(true, Solar.SUN > Solar.FAR.max())
    }

    @Test fun `the quote follows the progress`() {
        fun quote(done: Int, k: Int, open: Boolean = true, planetOpen: Boolean = true) = Stages.quote(List(14) { it < done }, k, open, planetOpen)
        assertEquals(0, quote(0, 0))
        assertEquals(6, quote(1, 1)); assertEquals(12, quote(7, 7)); assertEquals(6, quote(8, 8))
        assertEquals(1, quote(12, 12)); assertEquals(1, quote(13, 13))
        assertEquals(2, quote(14, 13)); assertEquals(3, quote(5, 2)); assertEquals(4, quote(5, 9, open = false))
        assertEquals(5, quote(0, 0, open = false, planetOpen = false))
    }
}
