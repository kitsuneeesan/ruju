package com.kitsuneeesan.ruju

import org.junit.Assert.assertEquals
import org.junit.Test

class QuranTest {
    @Test fun walksTheWholeQuran() {
        assertEquals(114, Quran.COUNTS.size)
        assertEquals(6236, Quran.TOTAL)
        assertEquals(1 to 2, Quran.step(1, 1, 1))
        assertEquals(2 to 1, Quran.step(1, 7, 1))          // into the next surah
        assertEquals(1 to 7, Quran.step(2, 1, -1))         // back into the previous one
        assertEquals(1 to 1, Quran.step(114, 6, 1))        // wraps to the start
        assertEquals(114 to 6, Quran.step(1, 1, -1))       // and to the end
        assertEquals(3 to 1, Quran.step(2, 280, 7))        // several days at once
        assertEquals(1 to 1, Quran.step(1, 1, Quran.TOTAL))
    }

    @Test fun linesFillUpToTheWidth() {
        val words = List(12) { "w$it" to "l$it" }
        val fits = { line: List<Pair<String, String>> -> line.size <= 5 }   // pretend five words fill a line
        val lines = Quran.lines(words, fits)
        assertEquals(listOf(5, 5, 2), lines.map { it.size })                 // every line as full as it can be
        assertEquals(words, lines.flatten())                                 // every word, in order
        assertEquals(listOf(listOf(words[0]), listOf(words[1])), Quran.lines(words.take(2)) { it.size <= 0 })
    }

    @Test fun paginatesShortAndLongVerses() {
        val single = Quran.paginateVerse(
            arabicWords = listOf("قُلْ", "هُوَ", "ٱللَّهُ", "أَحَدٌ"),
            metaPrefix = "Ayat 1",
            translation = "Katakanlah Dia Allah Yang Maha Esa",
            fitsArabic = { it.length <= 20 },
            fitsTranslation = { it.length <= 50 },
            fitsCombined = { ar, tr -> ar.length <= 30 && tr.length <= 50 },
        )
        assertEquals(1, single.size)
        assertEquals("قُلْ هُوَ ٱللَّهُ أَحَدٌ", single[0].arabic)
        assertEquals("Ayat 1 · Katakanlah Dia Allah Yang Maha Esa", single[0].bottom)

        val split = Quran.paginateVerse(
            arabicWords = listOf("w1", "w2", "w3", "w4", "w5"),
            metaPrefix = "Ayat 255",
            translation = "satu dua tiga empat lima enam tujuh delapan",
            fitsArabic = { it.split(' ').size <= 2 },
            fitsTranslation = { it.length <= 24 },
            fitsCombined = { ar, tr -> ar.length <= 5 && tr.length <= 24 },
        )
        assertEquals(
            listOf(
                Quran.VersePage("w1 w2", "Ayat 255"),
                Quran.VersePage("w3 w4", "Ayat 255"),
                Quran.VersePage("w5", "Ayat 255"),
                Quran.VersePage(null, "Ayat 255 · satu dua tiga"),
                Quran.VersePage(null, "empat lima enam tujuh"),
                Quran.VersePage(null, "delapan"),
            ),
            split,
        )

        val sharedLast = Quran.paginateVerse(
            arabicWords = listOf("w1", "w2", "w3"),
            metaPrefix = "Ayat 10",
            translation = "arti singkat",
            fitsArabic = { it.split(' ').size <= 2 },
            fitsTranslation = { it.length <= 40 },
            fitsCombined = { ar, tr -> ar.split(' ').size <= 1 && tr.length <= 40 },
        )
        assertEquals(
            listOf(
                Quran.VersePage("w1 w2", "Ayat 10"),
                Quran.VersePage("w3", "Ayat 10 · arti singkat"),
            ),
            sharedLast,
        )

        assertEquals("", Quran.dots(0, 1))
        assertEquals("● ○ ○", Quran.dots(0, 3))
        assertEquals("Ayat 255   ○ ● ○", Quran.dots(1, 3, "Ayat 255"))
        assertEquals("2 / 13", Quran.dots(1, 13))
    }
}
