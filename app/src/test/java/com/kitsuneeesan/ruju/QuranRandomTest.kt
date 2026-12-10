package com.kitsuneeesan.ruju

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QuranRandomTest {
    private fun valid(p: Pair<Int, Int>) = p.first in 1..114 && p.second in 1..Quran.COUNTS[p.first - 1]

    @Test fun anyVerseWhenEverythingIsAvailable() {
        val r = Random(1)
        repeat(2000) { assertTrue(valid(Quran.randomVerse(r) { true })) }
    }

    @Test fun onlyAvailableSurahsWhenOffline() {
        val have = setOf(1, 36, 78, 112, 114)
        val r = Random(2)
        val seen = mutableSetOf<Int>()
        repeat(2000) { val p = Quran.randomVerse(r) { it in have }; assertTrue(valid(p)); assertTrue(p.first in have); seen += p.first }
        assertEquals(have, seen)  // every available surah can come up
    }

    @Test fun fallsBackToTheBundledJuzAmmaWhenNothingIsSaved() {
        val r = Random(3)
        repeat(500) { val p = Quran.randomVerse(r) { false }; assertTrue(valid(p)); assertTrue(p.first >= 78) }
    }
}
