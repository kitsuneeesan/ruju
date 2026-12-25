package com.kitsuneeesan.ruju

import java.io.File
import java.security.MessageDigest
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class IqroQuizTest {
    /** The bundled clips, found as [IqroAudio] does. */
    private val clips = File("src/main/assets/iqro_audio").list().orEmpty().toSet()
    private fun has(ar: String, read: String) = MessageDigest.getInstance("SHA-256").digest("$ar|$read".toByteArray())
        .take(6).joinToString("") { "%02x".format(it) } + ".mp3" in clips
    private val hasClip = { i: Item -> has(i.ar, i.read) || ' ' in i.ar && i.ar.split(' ').let { a ->
        val r = i.read.split(' '); a.size == r.size && a.zip(r).all { (x, y) -> has(x, y) } } }

    /** The syllables of the hijaiyah chart. */
    private val chart = Hijaiyah.LETTERS.flatMap { l ->
        (if (l.c.isEmpty() || l.ar == "ء") listOf(Mark.A) else listOf(Mark.A, Mark.I, Mark.U)).map { Hijaiyah.of(listOf(l to it), group = l.group) }
    }

    private fun eachQuiz(hasClip: (Item) -> Boolean, check: (String, Int, Lesson, List<Question>) -> Unit) {
        for ((b, book) in Iqro.BOOKS.withIndex()) for ((k, lesson) in book.lessons.withIndex()) for (seed in 0 until 20) {
            val pool = book.lessons.take(k + 1).flatMap { it.items }
            check("Iqro ${b + 1} lesson ${k + 1} seed $seed", b + 1, lesson, IqroQuiz.questions(listOf(lesson), IqroQuiz.kinds(b + 1), Random(seed), pool, hasClip))
        }
    }

    @Test fun everyQuestionHasItsAnswerOnceAmongTellableOptions() {
        for (clip in listOf(hasClip, { _: Item -> true })) eachQuiz(clip) { where, _, lesson, quiz ->
            assertEquals(where, minOf(Hijaiyah.QUIZ, lesson.items.distinctBy { it.ar }.size), quiz.size)
            assertEquals(where, quiz.size, quiz.map { it.prompt }.toSet().size)
            for (q in quiz) {
                val at = "$where ${q.ask} ${q.prompt}: ${q.options}"
                assertEquals(at, 1, q.options.count { it == q.answer })
                assertEquals(at, q.options.size, q.options.toSet().size)
                assertTrue(at, q.options.size in 2..4)
                // Nothing with a sound is asked by its reading in Latin letters.
                if (q.ask == Ask.READ) { assertTrue(at, lesson.rules.isNotEmpty() && q.answer == q.item!!.note || !clip(q.item!!)); continue }
                assertTrue(at, clip(q.item!!))
                when (q.ask) {
                    // Nothing that sounds like the answer, or like another option.
                    Ask.LISTEN, Ask.LENGTH, Ask.PICK -> assertEquals(at, q.options.size, q.options.map { q.latin.getValue(it).replace("ʾ", "") }.toSet().size)
                    Ask.TRAP -> assertEquals(at, 1, q.options.map(IqroQuiz::skeleton).map { it.filter { c -> c !in "اوي" } }.toSet().size)
                    else -> assertEquals(at, q.item!!.note, q.answer)
                }
                if (q.ask == Ask.PICK) assertTrue(at, q.options.size == 3 && q.options.all { clip(q.clips.getValue(it)) })
            }
        }
    }

    @Test fun eachBookAsksItsKindsWithTheBundledClips() {
        val seen = HashMap<Int, MutableSet<Ask>>()
        eachQuiz(hasClip) { _, book, _, quiz -> seen.getOrPut(book) { mutableSetOf() } += quiz.map { it.ask } }
        for (b in 1..6) assertEquals("Iqro $b", IqroQuiz.kinds(b).toSet() + Ask.LISTEN, seen.getValue(b) + Ask.LISTEN)
        // Without clips everything is read.
        eachQuiz({ false }) { where, _, _, quiz -> assertTrue(where, quiz.all { it.ask == Ask.READ }) }
    }

    @Test fun alifAndHamzahSoundTheSame() {
        val (alif, hamzah) = listOf("ا", "ء").map { g -> chart.first { it.ar.startsWith(g) } }
        assertFalse(IqroQuiz.differs(alif, hamzah))
        assertTrue(IqroQuiz.differs(alif, chart.first { it.read == "ba" }))
    }

    @Test fun trapsChangeOnlySignsThatAreHeard() {
        val words = Iqro.BOOKS[4].lessons.flatMap { it.items }
        fun traps(ar: String) = IqroQuiz.traps(words.first { it.ar == ar }).map { it.ar }
        assertTrue("قَدَمَ" in traps("قَدَّمَ"))
        for (w in words) for (t in IqroQuiz.traps(w)) {
            assertNotEquals(w.ar, t.ar)
            assertEquals(IqroQuiz.skeleton(w.ar), IqroQuiz.skeleton(t.ar))
            // Read at a stop: the end is written the same.
            if (w.read.last() !in "aiu") assertEquals("${w.ar} ${t.ar}", w.ar.last(), t.ar.last())
        }
        assertTrue(traps("اللّٰهُ").isEmpty())
        // Never a spelling that can't be: kasrah or dhammah before ta marbuthah, dhammah before a silent ya, kasrah before a silent wau.
        val all = (words + Iqro.BOOKS[3].lessons.flatMap { it.items }).flatMap(IqroQuiz::traps).map { it.ar }
        for (t in all) assertFalse(t, Regex("[ُِ]ّ?ة|ُيْ|ِوْ").containsMatchIn(t))
    }

    @Test fun wrongWordsAreTheNearestSounding() {
        val words = Iqro.BOOKS[4].lessons.flatMap { it.items }
        assertEquals("yurattilu", IqroQuiz.others(words.first { it.read == "rattala" }, words.filter { it.read in setOf("yurattilu", "ad-diinu", "innallaaha", "rattala") }, Random(1), 1).single().read)
    }

    @Test fun lengthWaitsForLongVowels() {
        val book = Iqro.BOOKS[1].lessons
        assertTrue(book.take(10).all { l -> l.items.all { IqroQuiz.lengths(it, book.take(10).flatMap { x -> x.items }).isEmpty() } })
        val long = book[10].items
        assertTrue(long.all { i -> IqroQuiz.lengths(i, long).map { it.read } == listOf(i.read.dropLast(1)) })
    }

    @Test fun arrangingHasEveryPieceInTheBank() {
        for ((b, book) in Iqro.BOOKS.withIndex()) for ((k, lesson) in book.lessons.withIndex()) for (seed in 0 until 10) {
            val where = "Iqro ${b + 1} lesson ${k + 1}"
            val all = IqroQuiz.arrange(b + 1, lesson, Random(seed)) { true }
            if (b == 0 || b == 2) assertTrue(where, all.isEmpty())
            if (b == 3) assertEquals(where, 2, all.size)
            for (a in all) {
                assertTrue(where, a.answer.size >= 2)
                val rest = a.bank.toMutableList()
                assertTrue(where, a.answer.all { rest.remove(it) })
                assertTrue(where, (a.shown == null) != a.clips.isEmpty())
                a.shown?.let { assertEquals(where, it.ar, a.answer.joinToString("")) }
            }
        }
    }

    @Test fun levelCheckReachesEveryBookInThreeRounds() {
        val levels = mutableSetOf<Int>()
        for (level in 1..6) {
            var range = LevelCheck.ALL; var rounds = 0
            while (range.first < range.last) { range = LevelCheck.next(range, LevelCheck.book(range) < level); rounds++ }
            assertEquals(level, range.first); assertTrue(rounds <= 3); levels += range.first
        }
        assertEquals((1..6).toSet(), levels)
        assertEquals(listOf(null, true, null, false), listOf(3 to 1, 4 to 1, 0 to 1, 3 to 2).map { (r, w) -> LevelCheck.outcome(r, w) })
    }

    @Test fun levelCheckNeverAsksForARule() {
        val rules = Iqro.BOOKS.flatMap { it.lessons }.flatMap { it.rules }.toSet()
        for (b in 1..5) for (seed in 0 until 50) {
            val quiz = LevelCheck.questions(b, Random(seed), hasClip)
            assertEquals("Iqro $b", Hijaiyah.QUIZ, quiz.size)
            assertTrue("Iqro $b", quiz.none { it.ask == Ask.READ } && quiz.count { it.ask == Ask.PICK } == 2)
            assertTrue(quiz.all { q -> q.answer in q.options && q.options.size == q.options.distinct().size && q.options.size >= 2 && q.options.none { it in rules } })
        }
    }

    @Test fun learningGoesOnFromTheCheckedLevel() {
        assertEquals(1, Hijaiyah.current(0) { false }); assertEquals(4, Hijaiyah.current(4) { false })
        assertEquals(5, Hijaiyah.current(4) { it == 4 }); assertEquals(1, Hijaiyah.current(4) { it >= 4 }); assertEquals(6, Hijaiyah.current(4) { true })
    }

    @Test fun chartHasClips() {
        val with = chart.count(hasClip)
        assertEquals(chart.size, with)
    }

    @Test fun quizGoesBackToEarlierLessonsOnce() {
        for (b in 1..6) for (n in Iqro.BOOKS[b - 1].lessons.indices) for (seed in 0 until 20) {
            val lessons = Iqro.BOOKS[b - 1].lessons
            val quiz = IqroQuiz.quiz(b, lessons[n], lessons.take(n), Random(seed), lessons.take(n + 1).flatMap { it.items }, hasClip)
            val where = "Iqro $b lesson ${n + 1} seed $seed"
            assertEquals(where, Hijaiyah.QUIZ, quiz.size)
            assertEquals(where, Hijaiyah.QUIZ, quiz.map { it.item!!.ar }.distinct().size)
            val own = lessons[n].items.map { it.ar }
            val back = quiz.count { it.item!!.ar !in own }
            assertTrue(where, if (b < 4 || n == 0) back == 0 else back <= 1)
        }
    }
}
