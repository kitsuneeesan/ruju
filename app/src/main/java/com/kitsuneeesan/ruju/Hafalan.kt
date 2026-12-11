package com.kitsuneeesan.ruju

import android.content.Context
import org.json.JSONObject
import kotlin.math.abs
import kotlin.random.Random

/** One verse: its Arabic words, the transliteration and the Indonesian translation. */
class Ayah(val words: List<String>, val latin: String, val meaning: String) {
    val text = words.joinToString(" ")
}

/** How much transliteration the memorisation quizzes show: always, only once a question is answered, or none. */
enum class Latin { ALWAYS, AFTER, NEVER }

/** How a verse recited from memory went, by the reciter's own account. */
enum class Rating { FLUENT, UNSURE, FORGOT }

/** Memorising Juz Amma (surahs 78–114): quiz builders over bundled verses, and per-surah progress. */
object Hafalan {
    /**
     * Memorisation packs in the suggested order: Al-Fatihah first (it is recited in every rak'ah), then Juz Amma from the
     * shortest surahs to the longest. Al-Ikhlas, Al-Falaq and An-Nas sit early because they are also read in the morning
     * and evening dzikir and before sleep. All packs are open; the order is a suggestion.
     */
    val PACKS: List<List<Int>> = listOf(
        listOf(1),
        listOf(108, 103, 112, 114, 113, 110, 106, 105, 111, 109),
        listOf(107, 97, 102, 94, 104, 95, 99, 101, 100, 93),
        listOf(91, 86, 92, 87, 96, 82, 90, 98, 85),
        listOf(88, 84, 81, 89, 80, 83, 78, 79),
    )
    val SURAHS = PACKS.flatten()

    fun parse(j: JSONObject): List<Ayah> {
        val a = j.getJSONArray("ayat")
        return List(a.length()) { i ->
            val v = a.getJSONObject(i)
            val w = v.getJSONArray("w")
            Ayah(List(w.length()) { w.getJSONArray(it).getString(0) }, List(w.length()) { w.getJSONArray(it).getString(1) }.joinToString(" "), v.getString("id"))
        }
    }

    private var cache: Map<Int, List<Ayah>>? = null

    /** Every Juz Amma surah, loaded once (about 200 KB of assets). */
    fun all(c: Context): Map<Int, List<Ayah>> = cache ?: synchronized(this) {
        cache ?: SURAHS.associateWith { parse(Quran.surah(c, it)) }.also { cache = it }
    }

    /** Verse index ranges practised one at a time: groups of [per] verses in order; a tail of fewer than 3 joins the group before it. */
    fun parts(size: Int, per: Int = 5): List<IntRange> {
        val out = (0 until size step per).map { it until minOf(it + per, size) }.toMutableList()
        if (out.size > 1 && out.last().count() < 3) { val tail = out.removeAt(out.lastIndex); out[out.lastIndex] = out.last().first..tail.last }
        return out
    }

    /** Verse indices asked in part [part]'s continue-the-verse: from the previous part's last verse (the way in) to its own second-last. */
    fun partVerses(size: Int, part: Int): List<Int> = parts(size)[part].let { (maxOf(0, it.first - 1) until it.last).toList() }

    private fun latinOf(v: List<Ayah>) = v.associate { it.text to it.latin }

    /** Arabic word to its transliteration, from verses whose word and transliteration counts line up. */
    private fun wordLatin(v: List<Ayah>): Map<String, String> {
        val m = HashMap<String, String>()
        for (a in v) { val t = a.latin.split(" "); if (t.size == a.words.size) a.words.forEachIndexed { i, w -> m.putIfAbsent(w, t[i]) } }
        return m
    }

    private fun options(answer: String, pool: List<String>, rnd: Random) =
        (pool.filter { it != answer }.distinct().shuffled(rnd).take(3) + answer).shuffled(rnd)

    /** Show a verse, pick the one that follows: [n] of them, at random or in order. See [sambungAt]. */
    fun sambung(a: List<Ayah>, others: List<Ayah>, rnd: Random = Random.Default, n: Int = 5, ordered: Boolean = false): List<Question> =
        sambungAt(a, others, (0 until a.size - 1).toList().let { if (ordered) it else it.shuffled(rnd) }.take(n), rnd)

    /**
     * One question per verse index in [at]: show verse i, pick verse i+1 (its index is the question's verse). Wrong options
     * come from the same surah and [others], closest in length first. A verse whose text recurs in the surah (Al-Kafirun 3
     * and 5) is shown with the verse before it, and whatever follows it anywhere in the surah is never a wrong option.
     */
    fun sambungAt(a: List<Ayah>, others: List<Ayah>, at: List<Int>, rnd: Random = Random.Default): List<Question> = at.map { i ->
        val answer = a[i + 1].text
        val twins = a.indices.filter { a[it].text == a[i].text }
        val shown = if (twins.size > 1 && i > 0) a.subList(i - 1, i + 1) else listOf(a[i])
        val followers = twins.mapNotNull { a.getOrNull(it + 1)?.text }.toSet()
        val pool = (a.filterIndexed { j, _ -> j != i && j != i + 1 } + others).map { it.text }.filter { it !in followers && it != a[i].text }
        // Similar length first, so a long verse can't be ruled out at a glance; those starting like the answer beat all.
        val byLength = pool.shuffled(rnd).sortedBy { abs(it.length - answer.length) }
        val near = byLength.filter { it.startsWith(a[i + 1].words.first()) }
        val prompt = shown.joinToString("\n") { it.text }
        Question(prompt, ((near + byLength).distinct().take(3) + answer).shuffled(rnd), answer,
            latinOf(a + others) + (prompt to shown.joinToString("\n") { it.latin }), verse = i + 1)
    }

    /** One word of a verse is hidden ("…"); pick it from words of the surah (and [others]). A wrong word never completes the verse into another real verse. */
    fun lengkapi(a: List<Ayah>, others: List<Ayah>, rnd: Random = Random.Default, n: Int = 5, ordered: Boolean = false): List<Question> {
        val words = (a + others).flatMap { it.words }
        val known = (a + others).map { it.text }.toSet()
        return a.indices.filter { a[it].words.size >= 2 }.let { if (ordered) it else it.shuffled(rnd) }.take(n).map { i ->
            val v = a[i]
            val k = rnd.nextInt(v.words.size)
            val answer = v.words[k]
            fun with(w: String) = v.words.mapIndexed { j, x -> if (j == k) w else x }.joinToString(" ")
            val tokens = v.latin.split(" ")
            val blank = if (tokens.size == v.words.size) tokens.mapIndexed { j, x -> if (j == k) "…" else x }.joinToString(" ") else ""
            Question(with("…"), options(answer, words.filter { with(it) !in known }, rnd), answer, wordLatin(a + others) + (with("…") to blank), verse = i)
        }
    }

    /** A verse from some surah, followed by the next ones while the run is still short (up to 4 verses); name the surah. One verse per line. */
    fun tebakSurah(all: Map<Int, List<Ayah>>, names: Map<Int, String>, rnd: Random = Random.Default, n: Int = 5): List<Question> {
        val starts = all.flatMap { (s, l) -> l.indices.map { s to it } }
        return starts.shuffled(rnd).take(n).map { (s, i) ->
            val l = all.getValue(s)
            var end = i + 1
            var words = l[i].words.size
            while (end < l.size && end - i < 4 && words < 8) words += l[end++].words.size
            val run = l.subList(i, end)
            val prompt = run.joinToString("\n") { it.text }
            Question(prompt, options(names.getValue(s), names.values.toList(), rnd), names.getValue(s), mapOf(prompt to run.joinToString("\n") { it.latin }), verse = i, surah = s)
        }
    }

    /**
     * Verse indices for the final quiz's continue-the-verse questions: about a third of the surah (at least 3, at most every
     * verse but the last). First every boundary between [parts] (a part's last verse, answered by the next part's first), then
     * one inside each part in turn, so every part is asked.
     */
    fun examVerses(size: Int, rnd: Random = Random.Default): List<Int> {
        val p = parts(size)
        val n = minOf(size - 1, maxOf(3, (size + 2) / 3))
        val out = p.drop(1).map { it.first - 1 }.toMutableList()
        val inside = p.map { r -> (r.first until r.last).shuffled(rnd).toMutableList() }
        while (out.size < n && inside.any { it.isNotEmpty() }) for (l in inside) if (l.isNotEmpty() && out.size < n) out += l.removeAt(0)
        return out
    }

    /**
     * The final quiz of surah [n], always without transliteration (the Arabic has to be read): [examVerses] to continue,
     * about half as many words to complete, and one guess the surah over this surah and those already [done] (none if no
     * other surah is done yet).
     */
    fun exam(n: Int, all: Map<Int, List<Ayah>>, names: Map<Int, String>, done: Set<Int> = emptySet(), rnd: Random = Random.Default): List<Question> {
        val a = all.getValue(n)
        val others = all.filterKeys { it != n }.values.flatten()
        val at = examVerses(a.size, rnd)
        val guess = if ((done - n).isEmpty()) emptyList() else tebakSurah(all.filterKeys { it == n || it in done }, names, rnd, 1)
        return (sambungAt(a, others, at, rnd) + lengkapi(a, others, rnd, (at.size + 1) / 2) + guess).shuffled(rnd)
            .map { Question(it.prompt, it.options, it.answer, verse = it.verse, surah = it.surah) }
    }

    /** [v]'s words in order, grouped into at most [k] consecutive pieces. */
    fun chunks(v: Ayah, k: Int = 4): List<String> {
        val n = minOf(k, v.words.size)
        return List(n) { i -> v.words.subList(i * v.words.size / n, (i + 1) * v.words.size / n).joinToString(" ") }
    }

    /** Transliteration for each of [chunks]'s pieces, or blanks if the verse's words and transliteration don't line up. */
    fun latinChunks(v: Ayah, k: Int = 4): List<String> {
        val t = v.latin.split(" ")
        val pieces = chunks(v, k)
        if (t.size != v.words.size) return pieces.map { "" }
        val n = pieces.size
        return List(n) { i -> t.subList(i * t.size / n, (i + 1) * t.size / n).joinToString(" ") }
    }

    private fun prefs(c: Context) = c.getSharedPreferences("learn", Context.MODE_PRIVATE)

    fun latin(c: Context) = Latin.entries.firstOrNull { it.name == prefs(c).getString("hafalan_latin", null) } ?: Latin.ALWAYS

    fun setLatin(c: Context, l: Latin) = prefs(c).edit().putString("hafalan_latin", l.name).apply()

    fun done(c: Context, surah: Int) = prefs(c).getBoolean("hafalan$surah", false)

    /** Whether part [part] of [surah] has been through continue-the-verse at least once (opens the whole-surah round). */
    fun partDone(c: Context, surah: Int, part: Int) = prefs(c).getBoolean("hafalan${surah}_part$part", false)

    fun finishPart(c: Context, surah: Int, part: Int) = prefs(c).edit().putBoolean("hafalan${surah}_part$part", true).apply()

    /** A recitation from memory passes with nothing forgotten and at most a fifth unsure (first tries; repeats don't count). */
    fun recitePassed(first: List<Rating>) = first.isNotEmpty() && Rating.FORGOT !in first && first.count { it == Rating.UNSURE } * 5 <= first.size

    fun examPassed(c: Context, surah: Int) = prefs(c).getBoolean("hafalan${surah}_exam", false)

    fun recited(c: Context, surah: Int) = prefs(c).getBoolean("hafalan${surah}_recited", false)

    /**
     * Records a passed final quiz ([exam]) or a passing recitation; once both are in, the surah gets its ✓ ([done]). A ✓
     * earned before recitation was asked for is kept as it is.
     */
    fun pass(c: Context, surah: Int, exam: Boolean) {
        prefs(c).edit().putBoolean(if (exam) "hafalan${surah}_exam" else "hafalan${surah}_recited", true).apply()
        if (examPassed(c, surah) && recited(c, surah)) finish(c, surah) else Streak.record(c)
    }

    fun finish(c: Context, surah: Int) {
        prefs(c).edit().putBoolean("hafalan$surah", true).apply()
        Streak.record(c)
    }
}
