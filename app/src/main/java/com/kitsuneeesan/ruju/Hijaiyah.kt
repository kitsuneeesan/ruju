package com.kitsuneeesan.ruju

import android.content.Context
import android.content.pm.ApplicationInfo
import kotlin.math.abs
import kotlin.random.Random

/**
 * A hijaiyah letter: [ar] glyph, [name] as taught in Iqro, [c] its consonant in readings ("ba" = "b" + "a"; alif has none),
 * [joins] whether it connects to the letter after it, and [group] of look-alikes (-1 = none) used for distractors.
 */
class Letter(val ar: String, val name: String, val c: String, val joins: Boolean, val group: Int = -1) {
    /** Roughly where the letter is pronounced (basic makhraj). */
    val makhraj get() = when (ar) {
        in "اءهعحغخ" -> "Throat"
        in "بمفو" -> "Lips"
        else -> "Tongue"
    }
}

/** Something to read: [ar] Arabic, [read] how it sounds, [note] the letter name or tajwid rule, [group] look-alike group. */
/** [parts] and [sep] are kept for generated words, so a wrong answer can be made by swapping one letter. */
class Item(val ar: String, val read: String, val note: String = "", val group: Int = -1, val parts: List<Pair<Letter, Mark>>? = null, val sep: String = "")

/** A lesson's [items]; when [rules] isn't empty every item's note is one of them and the lesson also asks for the rule. */
class Lesson(val items: List<Item>, val rules: List<String> = emptyList())

/** One Iqro book: its [lessons]. */
class Book(val lessons: List<Lesson>)

/** One multiple-choice quiz question; [answer] is one of [options]. */
/**
 * [latin] maps a prompt or option text to its transliteration, where there is one to show. Iqro questions have their
 * [item], and by ear (see [Ask]) the [clips] of their options.
 */
class Question(val prompt: String, val options: List<String>, val answer: String, val latin: Map<String, String> = emptyMap(), val verse: Int = -1, val surah: Int = 0,
               val ask: Ask = Ask.READ, val item: Item? = null, val clips: Map<String, Item> = emptyMap())

/** A harakat: the [sign] written after the letter and the [vowel] it adds to the reading. Long vowels and fathatain carry their letter. */
enum class Mark(val sign: String, val vowel: String) {
    A("َ", "a"), I("ِ", "i"), U("ُ", "u"),
    AN("ًا", "an"), IN("ٍ", "in"), UN("ٌ", "un"),
    SUKUN("ْ", ""),
    AA("َا", "aa"), II("ِيْ", "ii"), UU("ُوْ", "uu"),
}

/**
 * Learn to read the Quran with the Iqro method: six books ([Iqro.BOOKS]) of lessons. Each lesson ends with a quiz of
 * [QUIZ] questions that has to be passed ([needed]); finishing every lesson of a book opens the next book.
 */
object Hijaiyah {
    const val QUIZ = 5

    /** Right answers needed to pass a quiz of [n] questions (80%). */
    fun needed(n: Int) = (n * 4 + 4) / 5

    val LETTERS = listOf(
        Letter("ا", "Alif", "", false), Letter("ب", "Ba", "b", true, 0), Letter("ت", "Ta", "t", true, 0),
        Letter("ث", "Tsa", "ts", true, 0), Letter("ج", "Jim", "j", true, 1), Letter("ح", "Ḥa", "ḥ", true, 1),
        Letter("خ", "Kha", "kh", true, 1), Letter("د", "Dal", "d", false, 2), Letter("ذ", "Dzal", "dz", false, 2),
        Letter("ر", "Ra", "r", false, 3), Letter("ز", "Zai", "z", false, 3), Letter("س", "Sin", "s", true, 4),
        Letter("ش", "Syin", "sy", true, 4), Letter("ص", "Shad", "sh", true, 5), Letter("ض", "Dhad", "dh", true, 5),
        Letter("ط", "Tha", "th", true, 6), Letter("ظ", "Zha", "zh", true, 6), Letter("ع", "'Ain", "'", true, 7),
        Letter("غ", "Ghain", "gh", true, 7), Letter("ف", "Fa", "f", true, 8), Letter("ق", "Qaf", "q", true, 8),
        Letter("ك", "Kaf", "k", true), Letter("ل", "Lam", "l", true), Letter("م", "Mim", "m", true),
        Letter("ن", "Nun", "n", true), Letter("و", "Wau", "w", false), Letter("ه", "Ha", "h", true),
        Letter("ي", "Ya", "y", true), Letter("ء", "Hamzah", "ʾ", false),
    )

    private val DIGRAPHS = setOf("ts", "dz", "sy", "sh", "dh", "th", "zh", "gh", "kh")

    /** Arabic and reading of letters with marks: word(ba to A, ta to A) = "بَتَ" / "bata". */
    fun of(parts: List<Pair<Letter, Mark>>, sep: String = "", note: String = "", group: Int = -1) = Item(
        parts.joinToString(sep) { (l, m) -> l.ar + m.sign }, parts.joinToString(sep) { (l, m) -> l.c + m.vowel }, note, group, parts, sep)

    fun word(vararg parts: Pair<Letter, Mark>) = of(parts.toList())

    /**
     * False when a sukun inside the word wouldn't read as plain consonant: it runs into the next letter so the reading
     * looks like another letter ("k" + "ha" reads as "kha"), it sits before the same letter (that's written with tasydid),
     * or it's a nun or mim sukun, whose rules (ikhfa, idgham, …) only come in Iqro 6.
     */
    fun clear(parts: List<Pair<Letter, Mark>>) = parts.zipWithNext().none { (a, b) ->
        a.second == Mark.SUKUN && (
            a.first.c.length == 1 && (a.first.c + b.first.c).take(2) in DIGRAPHS || a.first == b.first || a.first.ar in "نم"
        )
    }

    /** Letters in a word: from its structure for generated words, otherwise counted in the Arabic. */
    fun letterCount(i: Item) = i.parts?.size ?: i.ar.count { it.isLetter() }

    /** Sound pairs beyond the look-alike groups in [LETTERS]. */
    private val SOUND_PAIRS = listOf("ق" to "ك", "ه" to "ح", "ء" to "ع")

    /** Letters that look or sound alike to [l]: the same look-alike group, or a sound pair. */
    fun alikeLetters(l: Letter): List<Letter> = LETTERS.filter { o ->
        o !== l && ((l.group >= 0 && o.group == l.group) || SOUND_PAIRS.any { (x, y) -> (l.ar == x && o.ar == y) || (l.ar == y && o.ar == x) })
    }

    /** The word with one letter swapped for an alike one; ya and waw don't take sukun or long vowels here, as in [Iqro]. */
    private fun swaps(parts: List<Pair<Letter, Mark>>): List<List<Pair<Letter, Mark>>> = parts.indices.flatMap { k ->
        val (l, m) = parts[k]
        alikeLetters(l)
            .filter { a -> !(a.ar == "ي" && (m == Mark.II || m == Mark.SUKUN)) && !(a.ar == "و" && (m == Mark.UU || m == Mark.SUKUN)) }
            .map { a -> parts.toMutableList().also { it[k] = a to m } }
    }

    /**
     * [n] wrong answers for [item], most alike first: its letters with one swapped for a look-alike (the same letter count),
     * then words of the same letter count from [pool] (what has been taught so far), then the nearest lengths.
     */
    fun alike(item: Item, pool: List<Item>, rnd: Random, n: Int): List<Item> {
        val size = letterCount(item)
        val swapped = item.parts?.let { p -> swaps(p).shuffled(rnd).filter { clear(it) }.map { of(it, item.sep) } } ?: emptyList()
        val candidates = swapped + pool.shuffled(rnd).filter { letterCount(it) == size } + pool.shuffled(rnd).sortedBy { abs(letterCount(it) - size) }
        val out = mutableListOf<Item>()
        for (c in candidates) {
            if (out.size == n) break
            if (c.ar != item.ar && c.read != item.read && out.none { it.ar == c.ar || it.read == c.read }) out += c
        }
        return out
    }

    /** Up to [n] quiz questions over [lesson]: read the Arabic, or name its rule in lessons that teach rules. Same [rnd] seed, same quiz.
     * Wrong readings come from [alike] over [pool] (what has been taught so far): same letter count, look-alike letters first. */
    fun questions(lesson: Lesson, rnd: Random = Random.Default, n: Int = QUIZ, pool: List<Item> = lesson.items): List<Question> =
        lesson.items.shuffled(rnd).take(n).map { read(it, lesson, rnd, pool) }

    /** The question over [item] in [questions]. */
    fun read(item: Item, lesson: Lesson, rnd: Random, pool: List<Item>): Question {
        val (answer, others) = if (lesson.rules.isNotEmpty()) {
            item.note to lesson.rules.shuffled(rnd)
        } else {
            item.read to alike(item, pool, rnd, 3).map { it.read }
        }
        return Question(item.ar, (others.distinct().filter { it != answer }.take(3) + answer).shuffled(rnd), answer, item = item)
    }

    private fun prefs(c: Context) = c.getSharedPreferences("learn", Context.MODE_PRIVATE)

    fun lessonDone(c: Context, book: Int, lesson: Int) = prefs(c).getBoolean("iqro${book}_lesson$lesson", false)

    fun lessonFinish(c: Context, book: Int, lesson: Int) {
        prefs(c).edit().putBoolean("iqro${book}_lesson$lesson", true).apply()
        Streak.record(c)
    }

    private fun isDebug(c: Context) = (c.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    /** The book the level check said to start from, 0 before one: it and every book before it are open. Never goes down, so checking again locks nothing. */
    fun start(c: Context) = prefs(c).getInt("iqro_start", 0)
    fun startFrom(c: Context, book: Int) = prefs(c).edit().putInt("iqro_start", maxOf(book, start(c))).apply()

    /** The book being learnt: the first unfinished one from [start] on, else the first one skipped, else the last. */
    fun current(c: Context): Int = current(start(c)) { b -> Iqro.BOOKS[b - 1].lessons.indices.all { lessonDone(c, b, it + 1) } }
    fun current(start: Int, finished: (Int) -> Boolean): Int = Iqro.BOOKS.indices.map { it + 1 }.filterNot(finished).let { left -> left.firstOrNull { it >= start } ?: left.firstOrNull() ?: Iqro.BOOKS.size }

    /** Lessons open one after another, all at once in books the level check skipped; in debug builds all lessons stay open for testing. */
    fun lessonOpen(c: Context, book: Int, lesson: Int) = isDebug(c) || book < start(c) || lesson == 1 || lessonDone(c, book, lesson - 1)

    /** A book opens when every lesson of the previous book is done, or by the level check; in debug builds all books stay open for testing. */
    fun bookOpen(c: Context, book: Int) = isDebug(c) || book == 1 || book <= start(c) || Iqro.BOOKS[book - 2].lessons.indices.all { lessonDone(c, book - 1, it + 1) }
}
