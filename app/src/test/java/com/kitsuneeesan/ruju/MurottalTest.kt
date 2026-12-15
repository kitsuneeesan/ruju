package com.kitsuneeesan.ruju

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MurottalTest {
    private val count = { s: Int -> Quran.COUNTS[s - 1] }
    private fun next(q: List<Int>, p: Pos, repeat: Repeat = Repeat.OFF, basmala: Boolean = true, playable: (Int) -> Boolean = { true }) =
        MurottalQueue.next(q, p, repeat, basmala, count, playable)

    @Test fun versesGoOnThenTheNextSurahAndStopAtTheEnd() {
        val q = listOf(112, 113)  // Al-Ikhlas (4 verses), Al-Falaq (5)
        assertEquals(Pos(0, 1), next(q, Pos(0, 0)))   // basmala, then verse 1
        assertEquals(Pos(0, 4), next(q, Pos(0, 3)))
        assertEquals(Pos(1, 0), next(q, Pos(0, 4)))   // Al-Falaq's basmala
        assertNull(next(q, Pos(1, 5)))                // the end, repeat off
        assertEquals(Pos(0, 0), next(q, Pos(1, 5), Repeat.QUEUE))
        assertEquals(Pos(1, 0), next(q, Pos(1, 5), Repeat.SURAH))
        assertEquals(Pos(0, 0), next(listOf(112), Pos(0, 4), Repeat.QUEUE))  // a queue of one, repeated
    }

    @Test fun basmalaBeforeEverySurahButAlFatihahAndAtTawbah() {
        for (s in 1..114) assertEquals("surah $s", if (s == 1 || s == 9) 1 else 0, MurottalQueue.first(s, true))
        assertEquals(1, MurottalQueue.first(112, false))  // switched off
        assertEquals(Pos(1, 0), next(listOf(1, 2), Pos(0, 7)))   // after Al-Fatihah, Al-Baqarah's basmala
        assertEquals(Pos(1, 1), next(listOf(8, 9), Pos(0, 75)))  // At-Tawbah starts at its first verse
        assertEquals(Pos(1, 1), next(listOf(112, 113), Pos(0, 4), basmala = false))
    }

    @Test fun previousInTheFirstThreeSecondsGoesBackElseStartsTheVerseAgain() {
        val q = listOf(112, 113)
        fun back(p: Pos, ms: Long) = MurottalQueue.back(q, p, ms, true, count)
        assertEquals(Pos(0, 2), back(Pos(0, 3), 1000))
        assertEquals(Pos(0, 3), back(Pos(0, 3), 5000))
        assertEquals(Pos(0, 4), back(Pos(1, 0), 0))   // from Al-Falaq's basmala to Al-Ikhlas' last verse
        assertEquals(Pos(0, 0), back(Pos(0, 0), 0))   // the very start stays
        // Holding: by surah.
        assertEquals(Pos(1, 0), MurottalQueue.nextSurah(q, 0, false, true))
        assertNull(MurottalQueue.nextSurah(q, 1, false, true))
        assertEquals(Pos(0, 0), MurottalQueue.prevSurah(q, 1, true))
    }

    @Test fun shuffleMixesSurahsAndKeepsThePlayingOneInPlace() {
        val q = (78..114).toList()
        repeat(20) { seed ->
            for (i in listOf(0, 5, q.lastIndex)) {
                val s = MurottalQueue.shuffle(q, i, Random(seed))
                assertEquals(q[i], s[i])
                assertEquals(q, s.sorted())
            }
        }
    }

    @Test fun surahsNotOnThePhoneAreSkippedWhenAsked() {
        val q = listOf(112, 113, 114)
        val onPhone = { s: Int -> s != 113 }
        assertEquals(Pos(2, 0), next(q, Pos(0, 4), playable = onPhone))
        assertEquals(Pos(0, 4), MurottalQueue.prev(q, Pos(2, 0), true, count, onPhone))
        assertEquals(Pos(2, 0), MurottalQueue.nextSurah(q, 0, false, true, onPhone))
        assertNull(next(listOf(112, 113), Pos(0, 4), playable = onPhone))
    }

    @Test fun upcomingIsTheRestOfTheSurahThenTheNextFew() {
        assertEquals(listOf(Pos(0, 2), Pos(0, 3), Pos(0, 4), Pos(1, 0), Pos(1, 1), Pos(1, 2)),
            MurottalQueue.upcoming(listOf(112, 113), Pos(0, 2), Repeat.OFF, true, count))
        // Repeating one surah: just that surah once, not forever.
        assertEquals(5, MurottalQueue.upcoming(listOf(112), Pos(0, 0), Repeat.SURAH, true, count).size)
    }

    @Test fun theQueueAndPlaceAreSavedAndRestored() {
        val s = MurottalQueue.Saved(listOf(79, 78), listOf(78, 79), "Juz Amma", Pos(1, 12), Repeat.SURAH, true)
        assertEquals(s, MurottalQueue.fromPrefs(MurottalQueue.toPrefs(s)))
        assertNull(MurottalQueue.fromPrefs(emptyMap()))
        // Out of range on the way back in: held to the queue and the surah.
        val odd = MurottalQueue.fromPrefs(mapOf("queue" to "112", "index" to "5", "ayah" to "40"))!!
        assertEquals(Pos(0, 4), odd.pos)
        assertEquals(Repeat.OFF, odd.repeat)
    }
}
