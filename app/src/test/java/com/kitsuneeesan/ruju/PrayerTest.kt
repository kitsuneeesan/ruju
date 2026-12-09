package com.kitsuneeesan.ruju

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerTest {
    private fun steps(p: Int) = Prayer.salat(p).sections.flatMap { it.steps }

    @Test fun rakahSectionsMatchCount() {
        for (p in 0..4) assertEquals(Prayer.RAKAHS[p], Prayer.salat(p).sections.count { it.title.en.startsWith("Rak'ah") })
    }

    @Test fun qunutOnlyInFajr() {
        for (p in 0..4) assertEquals(if (p == 0) 1 else 0, steps(p).count { it.title.en.startsWith("Qunut") })
    }

    @Test fun tashahhudAwalOnlyWhenMoreThanTwoRakahs() {
        for (p in 0..4) {
            assertEquals(if (Prayer.RAKAHS[p] > 2) 1 else 0, steps(p).count { it.title.en == "First tashahhud" })
            assertEquals(1, steps(p).count { it.title.en == "Final tashahhud" })
        }
    }

    @Test fun everyReadStepHasArabicAndEveryGuideHasBothLanguages() {
        for (g in listOf(Prayer.WUDHU) + (0..4).map { Prayer.salat(it) }) for (s in g.sections.flatMap { it.steps }) {
            if (s.read.isNotEmpty()) assertTrue(s.title.en, s.arabic.isNotEmpty())
            assertTrue(s.title.en.isNotBlank() && s.title.id.isNotBlank())
        }
    }

    @Test fun fatihahIsSevenVerses() {
        val f = steps(0).first { it.title.en == "Al-Fatihah" }
        assertEquals(7, f.arabic.lines().size)
        assertEquals(7, f.read.lines().size)
    }

    @Test fun niatNamesTheRakahCount() {
        val counts = listOf("رَكْعَتَيْنِ", "أَرْبَعَ", "أَرْبَعَ", "ثَلَاثَ", "أَرْبَعَ")
        for (p in 0..4) assertTrue(steps(p).first { it.title.en.startsWith("Intention") }.arabic.contains(counts[p]))
    }
}
