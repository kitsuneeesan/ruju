package com.kitsuneeesan.ruju

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class HijaiyahTest {
    private fun l(g: String) = Hijaiyah.LETTERS.first { it.ar == g }
    private val harakat = Regex("[\\sً-ٰٟۖ-ۭ]")

    @Test fun lettersHaveUniqueNamesGlyphsAndSounds() {
        val letters = Hijaiyah.LETTERS
        assertEquals(letters.size, letters.map { it.name }.toSet().size)
        assertEquals(letters.size, letters.map { it.ar }.toSet().size)
        assertEquals(letters.size, letters.map { it.c }.toSet().size)
    }

    @Test fun wordsReadAsWritten() {
        fun w(vararg p: Pair<Letter, Mark>) = Hijaiyah.word(*p).let { it.ar to it.read }
        assertEquals("بَتَ" to "bata", w(l("ب") to Mark.A, l("ت") to Mark.A))
        assertEquals("بَا" to "baa", w(l("ب") to Mark.AA))
        assertEquals("بِيْ" to "bii", w(l("ب") to Mark.II))
        assertEquals("بُوْ" to "buu", w(l("ب") to Mark.UU))
        assertEquals("بًا" to "ban", w(l("ب") to Mark.AN))
        assertEquals("اَبْ" to "ab", w(l("ا") to Mark.A, l("ب") to Mark.SUKUN))
    }

    @Test fun sukunThatReadsLikeAnotherLetterIsRejected() {
        assertFalse(Hijaiyah.clear(listOf(l("ا") to Mark.A, l("ك") to Mark.SUKUN, l("ه") to Mark.A)))  // "akha" ≠ خ
        assertFalse(Hijaiyah.clear(listOf(l("غ") to Mark.A, l("د") to Mark.SUKUN, l("د") to Mark.U)))  // needs tasydid
        assertFalse(Hijaiyah.clear(listOf(l("ا") to Mark.A, l("ن") to Mark.SUKUN, l("ت") to Mark.A)))  // ikhfa, Iqro 6
        assertTrue(Hijaiyah.clear(listOf(l("ا") to Mark.A, l("ب") to Mark.SUKUN, l("ه") to Mark.A)))
        assertTrue(Hijaiyah.clear(listOf(l("م") to Mark.I, l("ن") to Mark.SUKUN)))  // at the end it's plain "min"
    }

    @Test fun sixBooksOfReadableLessons() {
        assertEquals(6, Iqro.BOOKS.size)
        for ((b, book) in Iqro.BOOKS.withIndex()) for ((k, lesson) in book.lessons.withIndex()) {
            val where = "Iqro ${b + 1} lesson ${k + 1}"
            assertTrue(where, lesson.items.size >= 4)
            assertEquals(where, lesson.items.size, lesson.items.map { it.ar }.toSet().size)
            assertEquals(where, lesson.items.size, lesson.items.map { it.read }.toSet().size)
            if (lesson.rules.isNotEmpty()) {
                assertTrue(where, lesson.rules.size >= 2)
                assertTrue(where, lesson.items.all { it.note in lesson.rules })
            }
        }
    }

    @Test fun booksOnlyUseWhatTheyTeach() {
        fun signs(book: Int) = Iqro.BOOKS[book - 1].lessons.flatMap { it.items }.joinToString("") { it.ar }
        // Iqro 1–2: fathah only; Iqro 3: no tanwin yet.
        for (book in 1..2) assertTrue(signs(book).none { it in "ًٌٍِْ" + "ُ" })
        assertTrue(signs(3).none { it in "ًٌٍ" })
        assertTrue(Iqro.BOOKS[0].lessons.flatMap { it.items }.all { it.read.split(" ").all { s -> s.endsWith("a") } })
    }

    @Test fun alifLamRuleFollowsTheLetterAfterLam() {
        val sun = "تثدذرزسشصضطظلن"
        val items = Iqro.BOOKS[4].lessons.flatMap { it.items }.filter { it.note == Iqro.QAMARIYAH || it.note == Iqro.SYAMSIYAH }
        assertTrue(items.size >= 12)
        for (i in items) {
            val bare = i.ar.replace(harakat, "")
            assertTrue(i.ar, bare.startsWith("ال"))
            assertEquals(i.ar, if (bare[2] in sun) Iqro.SYAMSIYAH else Iqro.QAMARIYAH, i.note)
            assertEquals(i.ar, i.note == Iqro.QAMARIYAH, i.read.startsWith("al-"))
        }
    }

    @Test fun nunRuleFollowsTheLetterAfterNunSukunOrTanwin() {
        val letters = mapOf(
            Iqro.IZHAR to "ءاهعحغخ", Iqro.IDGHAM_GHUNNAH to "ينمو", Iqro.IDGHAM to "لر", Iqro.IQLAB to "ب",
            Iqro.IKHFA to "تثجدذزسشصضطظفقك",
        )
        val items = Iqro.BOOKS[5].lessons.flatMap { it.items }.filter { it.note in letters }
        assertTrue(items.size >= 25)
        for (i in items) {
            val at = Regex("نْ|[ًٌٍ]").find(i.ar)!!
            var rest = i.ar.substring(at.range.last + 1)
            if (at.value == "ً") rest = rest.trimStart('ا', 'ى')
            val next = rest.replace(harakat, "").first()
            assertTrue("${i.ar}: $next", next in letters.getValue(i.note))
        }
    }

    private val lessons = Iqro.BOOKS.flatMapIndexed { b, book -> book.lessons.mapIndexed { k, l -> "Iqro ${b + 1} lesson ${k + 1}" to l } }

    @Test fun quizzesHaveUpToFiveQuestionsWithDistinctOptionsIncludingTheAnswer() {
        for ((where, lesson) in lessons) for (seed in 0 until 30) {
            val quiz = Hijaiyah.questions(lesson, Random(seed))
            assertEquals(where, minOf(Hijaiyah.QUIZ, lesson.items.size), quiz.size)
            for (q in quiz) {
                assertEquals("$where: ${q.prompt}", q.options.size, q.options.toSet().size)
                assertTrue("$where: ${q.prompt}", q.options.size in 2..4)
                assertTrue(q.answer in q.options)
                // A lesson with at least four items always offers four readings.
                if (q.answer in lesson.items.map { it.read }) assertEquals(4, q.options.size)
            }
        }
    }

    @Test fun sameSeedSameQuiz() {
        for ((_, lesson) in lessons) {
            val a = Hijaiyah.questions(lesson, Random(7)).map { it.prompt to it.options }
            assertEquals(a, Hijaiyah.questions(lesson, Random(7)).map { it.prompt to it.options })
        }
    }

    @Test fun quizOffersLookAlikesWhenTheLessonHasThem() {
        for (lesson in Iqro.BOOKS[0].lessons) {
            val singles = lesson.items.filter { it.group >= 0 }.associateBy { it.read }
            for (seed in 0 until 30) for (q in Hijaiyah.questions(lesson, Random(seed))) {
                val answer = singles[q.answer] ?: continue
                if (singles.values.any { it !== answer && it.group == answer.group })
                    assertTrue(q.prompt, q.options.any { it != q.answer && singles[it]?.group == answer.group })
            }
        }
    }

    @Test fun passingNeedsEightyPercent() {
        assertEquals(4, Hijaiyah.needed(5))
        assertEquals(4, Hijaiyah.needed(4))
        assertEquals(1, Hijaiyah.needed(1))
    }

    @Test fun alikeSymmetricAndWithinTheLetters() {
        for (l in Hijaiyah.LETTERS) for (o in Hijaiyah.alikeLetters(l)) {
            assertTrue("${l.ar} ${o.ar}", l in Hijaiyah.alikeLetters(o))
            assertTrue(Hijaiyah.LETTERS.contains(o))
        }
    }

    @Test fun wrongAnswersKeepTheLetterCountInGeneratedWords() {
        for (b in 0..3) Iqro.BOOKS[b].lessons.forEachIndexed { k, lesson ->
            val pool = Iqro.BOOKS[b].lessons.take(k + 1).flatMap { it.items }
            // Hand-written words (no letter structure, e.g. the alif-madd words) fall back to the nearest length instead.
            for (item in lesson.items.filter { it.parts != null }) for (seed in 0 until 20) {
                val alike = Hijaiyah.alike(item, pool, Random(seed), 3)
                val where = "Iqro ${b + 1} lesson ${k + 1}: ${item.ar}"
                assertEquals(where, 3, alike.size)
                assertEquals(where, 3, alike.map { it.read }.distinct().size)
                // Same length whenever what has been taught so far has three words of that length; early lessons may not.
                val sameLength = pool.filter { Hijaiyah.letterCount(it) == Hijaiyah.letterCount(item) && it.read != item.read }.map { it.read }.distinct().size
                if (sameLength >= 3) for (o in alike) assertEquals("$where vs ${o.ar}", Hijaiyah.letterCount(item), Hijaiyah.letterCount(o))
            }
        }
    }
}
