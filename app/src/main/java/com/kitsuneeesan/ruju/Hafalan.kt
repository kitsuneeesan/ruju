package com.kitsuneeesan.ruju

import android.content.Context
import org.json.JSONObject
import kotlin.math.abs
import kotlin.random.Random

/** One verse: its Arabic words, the transliteration and the Indonesian translation. */
class Ayah(val words: List<String>, val latin: String, val meaning: String) {
    val text = words.joinToString(" ")
}

/** Memorising Juz Amma (surahs 78–114): quiz builders over bundled verses, and per-surah progress. */
object Hafalan {
    val SURAHS = 78..114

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

    private fun latinOf(v: List<Ayah>) = v.associate { it.text to it.latin }

    /** Arabic word to its transliteration, from verses whose word and transliteration counts line up. */
    private fun wordLatin(v: List<Ayah>): Map<String, String> {
        val m = HashMap<String, String>()
        for (a in v) { val t = a.latin.split(" "); if (t.size == a.words.size) a.words.forEachIndexed { i, w -> m.putIfAbsent(w, t[i]) } }
        return m
    }

    private fun options(answer: String, pool: List<String>, rnd: Random) =
        (pool.filter { it != answer }.distinct().shuffled(rnd).take(3) + answer).shuffled(rnd)

    /** Show a verse, pick the one that follows. Wrong options come from the same surah and [others], closest in length first. */
    fun sambung(a: List<Ayah>, others: List<Ayah>, rnd: Random = Random.Default, n: Int = 5, ordered: Boolean = false): List<Question> =
        (0 until a.size - 1).toList().let { if (ordered) it else it.shuffled(rnd) }.take(n).map { i ->
            val answer = a[i + 1].text
            val pool = (a.filterIndexed { j, _ -> j != i && j != i + 1 } + others).map { it.text }.filter { it != answer && it != a[i].text }
            // Similar length first, so a long verse can't be ruled out at a glance; those starting like the answer beat all.
            val byLength = pool.shuffled(rnd).sortedBy { abs(it.length - answer.length) }
            val near = byLength.filter { it.startsWith(a[i + 1].words.first()) }
            Question(a[i].text, ((near + byLength).distinct().take(3) + answer).shuffled(rnd), answer, latinOf(a + others))
        }

    /** One word of a verse is hidden ("…"); pick it from words of the surah (and [others]). A wrong word never completes the verse into another real verse. */
    fun lengkapi(a: List<Ayah>, others: List<Ayah>, rnd: Random = Random.Default, n: Int = 5, ordered: Boolean = false): List<Question> {
        val words = (a + others).flatMap { it.words }
        val known = (a + others).map { it.text }.toSet()
        return a.filter { it.words.size >= 2 }.let { if (ordered) it else it.shuffled(rnd) }.take(n).map { v ->
            val k = rnd.nextInt(v.words.size)
            val answer = v.words[k]
            fun with(w: String) = v.words.mapIndexed { j, x -> if (j == k) w else x }.joinToString(" ")
            val tokens = v.latin.split(" ")
            val blank = if (tokens.size == v.words.size) tokens.mapIndexed { j, x -> if (j == k) "…" else x }.joinToString(" ") else ""
            Question(with("…"), options(answer, words.filter { with(it) !in known }, rnd), answer, wordLatin(a + others) + (with("…") to blank))
        }
    }

    /** A short verse from some surah; name the surah. */
    fun tebakSurah(all: Map<Int, List<Ayah>>, names: Map<Int, String>, rnd: Random = Random.Default, n: Int = 5): List<Question> {
        val verses = all.flatMap { (s, l) -> l.map { s to it } }
        val short = verses.filter { it.second.words.size in 3..8 }.ifEmpty { verses }
        return short.shuffled(rnd).take(n).map { (s, v) -> Question(v.text, options(names.getValue(s), names.values.toList(), rnd), names.getValue(s), mapOf(v.text to v.latin)) }
    }

    /** The final quiz of surah [n]: a mix of the other forms. */
    fun exam(n: Int, all: Map<Int, List<Ayah>>, names: Map<Int, String>, rnd: Random = Random.Default): List<Question> {
        val a = all.getValue(n)
        val others = all.filterKeys { it != n }.values.flatten()
        return (sambung(a, others, rnd, 2) + lengkapi(a, others, rnd, 2) + tebakSurah(all, names, rnd, 1)).shuffled(rnd)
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

    fun done(c: Context, surah: Int) = prefs(c).getBoolean("hafalan$surah", false)

    fun finish(c: Context, surah: Int) {
        prefs(c).edit().putBoolean("hafalan$surah", true).apply()
        Streak.record(c)
    }
}
