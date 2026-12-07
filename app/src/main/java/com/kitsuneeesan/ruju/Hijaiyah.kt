package com.kitsuneeesan.ruju

import android.content.Context
import kotlin.random.Random

/**
 * A hijaiyah letter: [ar] glyph, [name] as taught in Iqro, [c] its consonant in readings ("ba" = "b" + "a"; alif has none),
 * [joins] whether it connects to the letter after it, and [group] of look-alikes (-1 = none) used for distractors.
 */
class Letter(val ar: String, val name: String, val c: String, val joins: Boolean, val group: Int = -1) {
    /** Roughly where the letter is pronounced (basic makhraj). */
    val makhraj get() = when (ar) {
        in "اهعحغخ" -> "Throat"
        in "بمفو" -> "Lips"
        else -> "Tongue"
    }
}

/** Something to read: [ar] Arabic, [read] how it sounds, [note] the letter name or tajwid rule, [group] look-alike group. */
class Item(val ar: String, val read: String, val note: String = "", val group: Int = -1)

/** A lesson's [items]; when [rules] isn't empty every item's note is one of them and the lesson also asks for the rule. */
class Lesson(val items: List<Item>, val rules: List<String> = emptyList())

/** One Iqro book: its [lessons]. */
class Book(val lessons: List<Lesson>)

/** One multiple-choice quiz question; [answer] is one of [options]. */
class Question(val prompt: String, val options: List<String>, val answer: String)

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
        Letter("ي", "Ya", "y", true),
    )

    private val DIGRAPHS = setOf("ts", "dz", "sy", "sh", "dh", "th", "zh", "gh", "kh")

    /** Arabic and reading of letters with marks: word(ba to A, ta to A) = "بَتَ" / "bata". */
    fun word(vararg parts: Pair<Letter, Mark>) =
        Item(parts.joinToString("") { (l, m) -> l.ar + m.sign }, parts.joinToString("") { (l, m) -> l.c + m.vowel })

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

    /** Up to [n] quiz questions over [lesson]: read the Arabic, or name its rule in lessons that teach rules. Same [rnd] seed, same quiz. */
    fun questions(lesson: Lesson, rnd: Random = Random.Default, n: Int = QUIZ): List<Question> =
        lesson.items.shuffled(rnd).take(n).map { item ->
            val (answer, others) = if (lesson.rules.isNotEmpty() && rnd.nextBoolean()) {
                item.note to lesson.rules.shuffled(rnd)
            } else {
                // Look-alikes first, then the rest of the lesson.
                val near = lesson.items.filter { item.group >= 0 && it.group == item.group }.shuffled(rnd)
                item.read to (near + lesson.items.shuffled(rnd)).map { it.read }
            }
            Question(item.ar, (others.distinct().filter { it != answer }.take(3) + answer).shuffled(rnd), answer)
        }

    private fun prefs(c: Context) = c.getSharedPreferences("learn", Context.MODE_PRIVATE)

    fun lessonDone(c: Context, book: Int, lesson: Int) = prefs(c).getBoolean("iqro${book}_lesson$lesson", false)

    fun lessonFinish(c: Context, book: Int, lesson: Int) = prefs(c).edit().putBoolean("iqro${book}_lesson$lesson", true).apply()

    /** Lessons open one after another. */
    fun lessonOpen(c: Context, book: Int, lesson: Int) = lesson == 1 || lessonDone(c, book, lesson - 1)

    /** A book opens when every lesson of the previous book is done. */
    fun bookOpen(c: Context, book: Int) = book == 1 || Iqro.BOOKS[book - 2].lessons.indices.all { lessonDone(c, book - 1, it + 1) }
}
