package com.kitsuneeesan.ruju

import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HafalanTest {
    private fun ayah(s: String) = Ayah(s.split(" "), "", "")
    private val a = listOf("aa bb cc", "dd ee", "ff gg hh ii", "jj kk").map(::ayah)
    private val others = listOf("aa zz", "xx yy ww").map(::ayah)

    @Test fun sambungAnswerIsTheNextVerse() {
        repeat(30) { seed ->
            for (q in Hafalan.sambung(a, others, Random(seed), 3)) {
                val i = a.indexOfFirst { it.text == q.prompt }
                assertEquals(a[i + 1].text, q.answer)
                assertEquals(4, q.options.size)
                assertEquals(4, q.options.distinct().size)
                assertTrue(q.answer in q.options)
            }
        }
    }

    @Test fun lastVerseIsNeverAPrompt() {
        for (q in Hafalan.sambung(a, others, Random(1), 10)) assertTrue(q.prompt != a.last().text)
    }

    @Test fun lengkapiHidesOneWordAndOffersIt() {
        for (q in Hafalan.lengkapi(a, others, Random(2), 4)) {
            assertEquals(1, q.prompt.split(" ").count { it == "…" })
            assertTrue(q.answer in q.options)
            assertTrue(q.answer !in q.prompt.split(" "))
        }
    }

    @Test fun lengkapiHasOneCorrectAnswer() {
        val verses = listOf("aa x", "bb x", "cc dd", "ee ff").map(::ayah)
        val known = verses.map { it.text }.toSet()
        repeat(40) { seed ->
            for (q in Hafalan.lengkapi(verses, emptyList(), Random(seed), 4)) {
                val fits = q.options.filter { q.prompt.replace("…", it) in known }
                assertEquals(listOf(q.answer), fits)
            }
        }
    }

    @Test fun latinChunksLineUpWithChunks() {
        val v = Ayah(listOf("a", "b", "c", "d", "e"), "A B C D E", "")
        assertEquals(Hafalan.chunks(v).size, Hafalan.latinChunks(v).size)
        assertEquals("A B C D E", Hafalan.latinChunks(v).joinToString(" "))
        assertEquals(listOf("", ""), Hafalan.latinChunks(Ayah(listOf("a", "b"), "x", "")))
    }

    @Test fun questionsCarryLatin() {
        val v = listOf(Ayah(listOf("aa", "bb"), "AA BB", ""), Ayah(listOf("cc", "dd"), "CC DD", ""), Ayah(listOf("ee", "ff"), "EE FF", ""))
        for (q in Hafalan.sambung(v, emptyList(), Random(1), 2)) assertTrue(q.latin[q.prompt] != null && q.options.all { q.latin[it] != null })
        for (q in Hafalan.lengkapi(v, emptyList(), Random(1), 2)) assertTrue(q.latin[q.prompt]!!.contains("…"))
    }

    @Test fun partsAreFiveVersesInOrderAndCoverEverything() {
        for (size in 1..60) {
            val p = Hafalan.parts(size)
            assertEquals((0 until size).toList(), p.flatMap { it.toList() })
            assertTrue(p.all { it.count() in 1..7 })
            if (p.size > 1) assertTrue(p.all { it.count() >= 3 })
        }
        assertEquals(1, Hafalan.parts(6).size)
        assertEquals(8, Hafalan.parts(40).size)
        assertEquals(listOf(0..4, 5..9, 10..12), Hafalan.parts(13))
        assertEquals(listOf(0..4, 5..10), Hafalan.parts(11))
    }

    @Test fun laterPartsStartFromThePreviousPartsLastVerse() {
        for (size in 3..46) {
            val parts = Hafalan.parts(size)
            parts.forEachIndexed { p, r ->
                val at = Hafalan.partVerses(size, p)
                // Answers are the part's verses after its first; a later part also asks its first, from the one before.
                assertEquals((if (p == 0) r.first + 1 else r.first)..r.last, at.first() + 1..at.last() + 1)
                assertEquals(at, (at.first()..at.last()).toList())
            }
            // Together the parts ask every verse but the first, each once.
            assertEquals((1 until size).toList(), parts.indices.flatMap { Hafalan.partVerses(size, it) }.map { it + 1 })
        }
    }

    @Test fun recitationPassesWithNothingForgottenAndAFifthUnsure() {
        val f = Rating.FLUENT; val u = Rating.UNSURE; val x = Rating.FORGOT
        assertTrue(Hafalan.recitePassed(listOf(f, f, f, f)))
        assertTrue(Hafalan.recitePassed(listOf(u, f, f, f, f)))      // 1 in 5
        assertTrue(!Hafalan.recitePassed(listOf(u, f, f, f)))        // 1 in 4 is more than a fifth
        assertTrue(!Hafalan.recitePassed(listOf(u, u, f, f, f, f, f, f, f)))  // 2 in 9
        assertTrue(Hafalan.recitePassed(listOf(u, u) + List(8) { f }))       // 2 in 10
        assertTrue(!Hafalan.recitePassed(listOf(x) + List(20) { f }))
        assertTrue(!Hafalan.recitePassed(emptyList()))
    }

    @Test fun reviewsGrowFromOneDayToThirtyAndFallBackOnAMistake() {
        val day = 100L
        var l = Murajaah.schedule(VerseLog(112, 0), day)
        assertEquals(1, l.intervalDays); assertEquals(day + 1, l.nextReview)
        assertEquals(l, Murajaah.schedule(l, day + 5))  // already scheduled: unchanged
        // Fluent each time it is due: 1 → 3 → 7 → 14 → 30 → 30.
        val steps = mutableListOf<Int>()
        repeat(5) { l = Murajaah.rate(l, Rating.FLUENT, l.nextReview); steps += l.intervalDays }
        assertEquals(listOf(3, 7, 14, 30, 30), steps)
        assertEquals(0, l.wrong)
        // Unsure: counted lightly, same interval again.
        val u = Murajaah.rate(l, Rating.UNSURE, 500)
        assertEquals(1, u.wrong); assertEquals(30, u.intervalDays); assertEquals(530, u.nextReview)
        // Forgot: counted heavily, back to tomorrow; then it climbs again from the start.
        val f = Murajaah.rate(u, Rating.FORGOT, 600)
        assertEquals(3, f.wrong); assertEquals(1, f.intervalDays); assertEquals(601, f.nextReview); assertEquals(600, f.lastSeen)
        assertEquals(f, Murajaah.rate(f, Rating.FLUENT, 600))  // asked again the same day: still due tomorrow
        assertEquals(3, Murajaah.rate(f, Rating.FLUENT, 601).intervalDays)
        // A quiz mistake on a scheduled verse also brings it back tomorrow.
        val q = Murajaah.mistake(l, 700)
        assertEquals(1, q.wrong); assertEquals(1, q.intervalDays); assertEquals(701, q.nextReview)
    }

    @Test fun versesOfASurahWithoutItsTickAreCountedButNotScheduled() {
        val l = VerseLog(78, 3)
        assertTrue(!Murajaah.rate(l, Rating.FLUENT, 10).scheduled)
        assertEquals(2, Murajaah.rate(l, Rating.FORGOT, 10).wrong)
        assertTrue(!Murajaah.rate(l, Rating.FORGOT, 10).scheduled)
        assertTrue(!Murajaah.mistake(l, 10).scheduled)
        assertEquals(10, Murajaah.mistake(l, 10).lastSeen)
    }

    @Test fun dueVersesComeSurahBySurahInPackOrder() {
        val logs = listOf(
            VerseLog(114, 2, nextReview = 5, intervalDays = 1), VerseLog(108, 1, nextReview = 3, intervalDays = 3),
            VerseLog(108, 0, nextReview = 5, intervalDays = 1), VerseLog(1, 6, nextReview = 9, intervalDays = 7),
            VerseLog(112, 0, nextReview = 0, intervalDays = 0), VerseLog(1, 0, nextReview = 4, intervalDays = 1),
        )
        // Al-Fatihah (pack 0), then Al-Kawthar and An-Nas in pack 1's order; not yet due and unscheduled ones left out.
        assertEquals(listOf(1 to 0, 108 to 0, 108 to 1, 114 to 2), Murajaah.due(logs, 5).map { it.surah to it.verse })
    }

    @Test fun lengkapiHidesTheRhymeAboutHalfTheTimeWithRhymingOptions() {
        val v = verses("x1 y1 bad", "x2 y2 cad", "x3 y3 dad", "x4 y4 fad", "x5 y5 gaz", "x6 y6 haz")
        var last = 0; var all = 0
        repeat(100) { seed ->
            for (q in Hafalan.lengkapi(v, emptyList(), Random(seed), 6)) {
                all++
                if (!q.prompt.endsWith("…")) continue
                last++
                // Hidden rhyme: the options end in the same letter as the answer (four -d endings; -z has only one other).
                if (q.answer.endsWith("d")) assertTrue(q.options.toString(), q.options.all { it.endsWith("d") })
                else assertTrue(q.options.toString(), q.options.count { it.endsWith("z") } == 2)
            }
        }
        assertTrue("$last of $all", last in all * 4 / 10..all * 6 / 10)
        // Arabic: the last letter is found past the vowel marks.
        assertEquals('د', Hafalan.lastLetter("أَحَدٌۢ"))
        assertEquals('ن', Hafalan.lastLetter("تَعْبُدُونَ"))
    }

    @Test fun versesAreCutIntoAPiecePerThreeWords() {
        fun cut(n: Int) = Hafalan.pieces(Ayah(List(n) { "w$it" }, "", ""))
        assertEquals(listOf(2, 2, 2, 2, 2, 3, 3, 3, 4, 6, 6), listOf(2, 3, 4, 5, 6, 7, 8, 9, 10, 18, 30).map(::cut))
        val v = Ayah(List(10) { "w$it" }, "", "")
        assertEquals(v.text, Hafalan.chunks(v, Hafalan.pieces(v)).joinToString(" "))
    }

    @Test fun guessTheSurahOffersSurahsOfTheSamePackOrOpening() {
        // Every surah opens with its own word, except An-Naba (pack 4), which opens like Al-Ikhlas (pack 1).
        val all = Hafalan.SURAHS.associateWith { s -> verses(if (s == 78 || s == 112) "qul v$s" else "o$s v1", "s$s v2", "s$s v3") }
        val names = Hafalan.SURAHS.associateWith { "S$it" }
        fun pack(s: Int) = Hafalan.PACKS.first { s in it }
        repeat(30) { seed ->
            for (q in Hafalan.tebakSurah(all, names, Random(seed), 10, from = setOf(103, 78))) {
                val wrong = q.options.filter { it != q.answer }.map { it.drop(1).toInt() }
                assertEquals(3, wrong.size)
                assertTrue("${q.surah}: $wrong", wrong.all { it in pack(q.surah) || (q.surah == 78 && it == 112) })
                assertTrue(q.surah in setOf(103, 78))
            }
        }
    }

    @Test fun orderedSambungWalksTheVersesInOrder() {
        val qs = Hafalan.sambung(a, others, Random(1), a.size, ordered = true)
        assertEquals(a.size - 1, qs.size)
        assertEquals(a.dropLast(1).map { it.text }, qs.map { it.prompt })
    }

    @Test fun chunksRejoinToTheVerse() {
        for (v in a + others) assertEquals(v.text, Hafalan.chunks(v).joinToString(" "))
        assertEquals(4, Hafalan.chunks(a[2]).size)
        assertEquals(2, Hafalan.chunks(a[1]).size)
    }

    @Test fun tebakSurahOffersTheRightName() {
        val all = mapOf(1 to a, 2 to others)
        val names = mapOf(1 to "One", 2 to "Two")
        for (q in Hafalan.tebakSurah(all, names, Random(3), 4)) {
            assertTrue(q.answer in q.options)
            val lines = q.prompt.split("\n")
            assertTrue(lines.size in 1..4)
            val s = all.entries.first { e -> e.value.any { it.text == lines[0] } }.key
            val l = all.getValue(s)
            val i = l.indexOfFirst { it.text == lines[0] }
            assertEquals(lines, l.slice(i until i + lines.size).map { it.text })
            assertEquals(s, q.surah)
            assertEquals(i, q.verse)
            assertEquals(names[s], q.answer)
        }
    }

    @Test fun packsHoldAlFatihahAndAllOfJuzAmmaOnce() {
        assertEquals(listOf(1) + (78..114), Hafalan.SURAHS.sorted())
        assertEquals(listOf(1), Hafalan.PACKS.first())
    }

    @Test fun everyBundledSurahHasItsVerseCount() {
        val dir = File("src/main/assets/juzamma")
        for (n in Hafalan.SURAHS) {
            val text = File(dir, "$n.json").readText()
            assertEquals("surah $n", Quran.COUNTS[n - 1], Regex("\\{\"w\":").findAll(text).count())
        }
    }

    /** A bundled surah, read straight from its asset (org.json is only a stub in unit tests). */
    private fun surah(n: Int): List<Ayah> =
        Regex("""\{"w":\[(.*?)\]\]""").findAll(File("src/main/assets/juzamma/$n.json").readText()).map { m ->
            val w = Regex("""\["([^"]*)","([^"]*)"""").findAll(m.groupValues[1]).map { it.groupValues[1] to it.groupValues[2] }.toList()
            Ayah(w.map { it.first }, w.joinToString(" ") { it.second }, "")
        }.toList()

    @Test fun twinVersesLeaveOneRightAnswer() {
        val kafirun = surah(109)
        assertEquals(6, kafirun.size)
        assertEquals(kafirun[2].text, kafirun[4].text)
        // Every surah; the exact twins are Al-Kafirun 3=5, Al-Inshiqaq 2=5, Al-Mutaffifin 9=20 and 23=35. Near twins
        // (At-Takathur 3–4, Al-Inshirah 5–6) differ by a word, so they may be offered against each other.
        val others = surah(112) + surah(114)
        for (n in Hafalan.SURAHS) {
            val a = surah(n)
            repeat(if (n in listOf(109, 84, 83)) 20 else 3) { seed ->
                for (q in Hafalan.sambungAt(a, others, (0 until a.size - 1).toList(), Random(seed))) {
                    val lines = q.prompt.split("\n")
                    // Every place in the surah where the prompt's lines appear in a row; what follows each one is a right answer.
                    val fits = (0..a.size - lines.size - 1).filter { j -> lines.indices.all { a[j + it].text == lines[it] } }.map { a[it + lines.size].text }
                    assertEquals("surah $n verse ${q.verse}: ${q.prompt}", listOf(q.answer), q.options.filter { it in fits })
                }
            }
        }
        // The recurring verse comes with the one before it.
        val q = Hafalan.sambungAt(kafirun, emptyList(), listOf(2, 4)).map { it.prompt }
        assertEquals(listOf(kafirun[1].text + "\n" + kafirun[2].text, kafirun[3].text + "\n" + kafirun[4].text), q)
    }

    private fun verses(vararg t: String) = t.map { Ayah(it.split(" "), it.uppercase(), "") }

    @Test fun examHasNoTransliteration() {
        val all = mapOf(1 to verses("aa bb", "cc dd", "ee ff", "gg hh"), 2 to verses("ii jj", "kk ll", "mm nn"))
        repeat(10) { seed ->
            val qs = Hafalan.exam(1, all, mapOf(1 to "One", 2 to "Two"), setOf(2), Random(seed))
            assertTrue(qs.any { it.surah > 0 })
            for (q in qs) assertTrue(q.latin.isEmpty())
        }
    }

    @Test fun examAsksAThirdOfTheSurahAcrossEveryPart() {
        for (size in 3..46) repeat(5) { seed ->
            val at = Hafalan.examVerses(size, Random(seed))
            assertEquals("size $size", minOf(size - 1, maxOf(3, (size + 2) / 3)), at.size)
            assertEquals(at.size, at.distinct().size)
            assertTrue(at.all { it in 0 until size - 1 })
            val parts = Hafalan.parts(size)
            for (r in parts) assertTrue("size $size: nothing asked in $r", at.any { it + 1 in r })
            for (r in parts.drop(1)) assertTrue("size $size: boundary into $r not asked", r.first - 1 in at)
        }
        assertEquals(16, Hafalan.examVerses(46).size)  // An-Nazi'at
        assertEquals(2, Hafalan.examVerses(3).size)    // Al-Kawthar: only two verses have a next one
    }

    @Test fun examGuessesOnlyAmongDoneSurahs() {
        val all = (1..4).associateWith { s -> verses(*Array(10) { "s$s v$it w$it" }) }
        val names = all.keys.associateWith { "Surah $it" }
        val parts = 4 + 2  // examVerses(10) = 4 to continue, half as many words to complete
        repeat(10) { seed ->
            assertEquals(parts, Hafalan.exam(1, all, names, emptySet(), Random(seed)).size)
            assertEquals(parts, Hafalan.exam(1, all, names, setOf(1), Random(seed)).size)  // only itself done: still no guess
            val qs = Hafalan.exam(1, all, names, setOf(3), Random(seed))
            assertEquals(parts + 1, qs.size)
            assertTrue(qs.single { it.surah > 0 }.surah in setOf(1, 3))
        }
    }

    @Test fun everyBundledVerseHasBothTranslations() {
        val dir = File("src/main/assets/juzamma")
        for (n in Hafalan.SURAHS) {
            val text = File(dir, "$n.json").readText()
            assertEquals("surah $n id", Quran.COUNTS[n - 1], Regex("\"id\":\"[^\"]").findAll(text).count())
            assertEquals("surah $n en", Quran.COUNTS[n - 1], Regex("\"en\":\"[^\"]").findAll(text).count())
        }
        // And every surah name has its meaning in both languages.
        val names = File("src/main/assets/surahs.json").readText()
        assertEquals(114, Regex("\"en\":\"[^\"]").findAll(names).count())
        assertEquals(114, Regex("\"id\":\"[^\"]").findAll(names).count())
    }

    @Test fun quizQuestionsKnowTheirVerse() {
        val a = listOf(
            Ayah(listOf("alif", "ba", "ta"), "a b t", "one"),
            Ayah(listOf("tsa", "jim", "ha"), "t j h", "two"),
            Ayah(listOf("kho", "dal", "dzal"), "k d dz", "three"),
            Ayah(listOf("ra", "zai", "sin"), "r z s", "four"),
        )
        val others = listOf(Ayah(listOf("syin", "shad", "dhad"), "s s d", "five"))
        // Sambung: the question is verse i and its answer is verse i+1, so the listen button should play i+1.
        for (q in Hafalan.sambung(a, others, ordered = true)) assertEquals(a.indexOfFirst { it.text == q.prompt } + 1, q.verse)
        // Lengkapi: the question is the verse itself, with one word hidden.
        for (q in Hafalan.lengkapi(a, others, ordered = true)) assertEquals(a[q.verse].text.split(" ").size, q.prompt.split(" ").size)
    }
}
