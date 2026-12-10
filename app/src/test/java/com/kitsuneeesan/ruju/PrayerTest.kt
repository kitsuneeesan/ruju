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
        for (g in (0..6).map { Prayer.guide(it) }) for (s in g.sections.flatMap { it.steps }) {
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

    private val dzikir get() = Prayer.DZIKIR.sections.flatMap { it.steps }

    @Test fun everyDzikirStepHasArabicReadingAndBothMeanings() {
        for (s in dzikir) {
            assertTrue(s.title.en, s.arabic.isNotBlank() && s.read.isNotBlank())
            assertTrue(s.title.en, !s.meaning!!.en.isNullOrBlank() && s.meaning.id.isNotBlank())
        }
    }

    @Test fun dzikirListsAreAsLongAsTheirTranslations() {
        // Al-Ikhlas, Al-Falaq, An-Nas: one line per verse in the Arabic, the reading and both translations.
        for ((title, verses) in listOf("Al-Ikhlas" to 4, "Al-Falaq" to 5, "An-Nas" to 6)) {
            val s = dzikir.first { it.title.en == title }
            for (t in listOf(s.arabic, s.read, s.meaning!!.en, s.meaning.id)) assertEquals("$title: $t", verses, t.lines().size)
        }
    }

    @Test fun suraTextsMatchTheBundledQuran() {
        // An-Nas and Al-Ikhlas are bundled for Juz Amma; the dzikir copy must be the same text word for word.
        fun bundled(n: Int) = Regex("\"w\":\\[(.*?)\\],\"id\"").findAll(java.io.File("src/main/assets/juzamma/$n.json").readText()).map { v ->
            Regex("\\[\"([^\"]*)\",\"[^\"]*\"\\]").findAll(v.groupValues[1]).joinToString(" ") { it.groupValues[1] }
        }.toList()
        for ((title, n) in listOf("Al-Falaq" to 113, "An-Nas" to 114)) assertEquals(title, bundled(n), dzikir.first { it.title.en == title }.arabic.lines())
    }

    @Test fun dzikirSequenceComesInThePracticedOrder() {
        val order = dzikir.map { it.title.en }
        assertTrue(order.indexOf("Allaahumma antas salaam") < order.indexOf("Tahlil"))
        assertTrue(order.indexOf("Tahlil") < order.indexOf("Ayat Kursi (Al-Baqarah 255)"))
        assertTrue(order.indexOf("Ayat Kursi (Al-Baqarah 255)") < order.indexOf("33 times each"))
        assertTrue(order.indexOf("33 times each") < order.indexOf("Al-Ikhlas"))
    }
}
