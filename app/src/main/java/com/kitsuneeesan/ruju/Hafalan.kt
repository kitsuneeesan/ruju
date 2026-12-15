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

    fun parse(j: JSONObject, lang: Quran.Lang = Quran.Lang.ID): List<Ayah> {
        val a = j.getJSONArray("ayat")
        return List(a.length()) { i ->
            val v = a.getJSONObject(i)
            val w = v.getJSONArray("w")
            Ayah(List(w.length()) { w.getJSONArray(it).getString(0) }, List(w.length()) { w.getJSONArray(it).getString(1) }.joinToString(" "), Quran.translation(v, lang))
        }
    }

    @Volatile private var cache: Pair<Quran.Lang, Map<Int, List<Ayah>>>? = null

    /** Every Juz Amma surah with the translation in use, loaded once per translation (about 300 KB of assets). */
    fun all(c: Context): Map<Int, List<Ayah>> {
        val lang = Quran.lang(c)
        return cache?.takeIf { it.first == lang }?.second ?: synchronized(this) {
            cache?.takeIf { it.first == lang }?.second ?: SURAHS.associateWith { parse(Quran.surah(c, it, lang), lang) }.also { cache = lang to it }
        }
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

    /** A word's last letter, past its vowel marks (so words ending in the same rhyme letter can be told). */
    fun lastLetter(w: String) = w.lastOrNull { Character.isLetter(it) && Character.getType(it) != Character.MODIFIER_LETTER.toInt() }

    /**
     * One word of a verse is hidden ("…"); pick it from words of the surah (and [others]). About half the time it is the
     * last word, the rhyme; then the wrong options are other verses' last words ending in the same letter, as far as there
     * are any. A wrong word never completes the verse into another real verse.
     */
    fun lengkapi(a: List<Ayah>, others: List<Ayah>, rnd: Random = Random.Default, n: Int = 5, ordered: Boolean = false): List<Question> {
        val words = (a + others).flatMap { it.words }
        val known = (a + others).map { it.text }.toSet()
        return a.indices.filter { a[it].words.size >= 2 }.let { if (ordered) it else it.shuffled(rnd) }.take(n).map { i ->
            val v = a[i]
            val rhyme = rnd.nextBoolean()
            val k = if (rhyme) v.words.lastIndex else rnd.nextInt(v.words.size - 1)
            val answer = v.words[k]
            fun with(w: String) = v.words.mapIndexed { j, x -> if (j == k) w else x }.joinToString(" ")
            val tokens = v.latin.split(" ")
            val blank = if (tokens.size == v.words.size) tokens.mapIndexed { j, x -> if (j == k) "…" else x }.joinToString(" ") else ""
            val fits = words.filter { with(it) !in known }
            val rhymes = if (rhyme) (a + others).map { it.words.last() }.filter { it != answer && lastLetter(it) == lastLetter(answer) && with(it) !in known }.distinct() else emptyList()
            val wrong = rhymes.shuffled(rnd).take(3).let { it + fits.filter { w -> w != answer && w !in it }.distinct().shuffled(rnd).take(3 - it.size) }
            Question(with("…"), (wrong + answer).shuffled(rnd), answer, wordLatin(a + others) + (with("…") to blank), verse = i)
        }
    }

    /**
     * A verse from one of the surahs [from], followed by the next ones while the run is still short (up to 4 verses); name the
     * surah. One verse per line. The wrong names are surahs of the same pack or opening with the same word, then any.
     */
    fun tebakSurah(all: Map<Int, List<Ayah>>, names: Map<Int, String>, rnd: Random = Random.Default, n: Int = 5, from: Set<Int> = all.keys): List<Question> {
        val starts = all.filterKeys { it in from }.flatMap { (s, l) -> l.indices.map { s to it } }
        return starts.shuffled(rnd).take(n).map { (s, i) ->
            val l = all.getValue(s)
            var end = i + 1
            var words = l[i].words.size
            while (end < l.size && end - i < 4 && words < 8) words += l[end++].words.size
            val run = l.subList(i, end)
            val prompt = run.joinToString("\n") { it.text }
            Question(prompt, guessOptions(s, all, names, rnd), names.getValue(s), mapOf(prompt to run.joinToString("\n") { it.latin }), verse = i, surah = s)
        }
    }

    private fun guessOptions(s: Int, all: Map<Int, List<Ayah>>, names: Map<Int, String>, rnd: Random): List<String> {
        fun opening(n: Int) = all[n]?.firstOrNull()?.words?.firstOrNull()
        val pack = PACKS.firstOrNull { s in it }.orEmpty()
        val (near, far) = (names.keys - s).shuffled(rnd).partition { it in pack || opening(it) == opening(s) }
        return ((near + far).take(3).map { names.getValue(it) } + names.getValue(s)).shuffled(rnd)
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
        val guess = if ((done - n).isEmpty()) emptyList() else tebakSurah(all, names, rnd, 1, from = done + n)
        return (sambungAt(a, others, at, rnd) + lengkapi(a, others, rnd, (at.size + 1) / 2) + guess).shuffled(rnd)
            .map { Question(it.prompt, it.options, it.answer, verse = it.verse, surah = it.surah) }
    }

    /** [v]'s words in order, grouped into at most [k] consecutive pieces. */
    fun chunks(v: Ayah, k: Int = 4): List<String> {
        val n = minOf(k, v.words.size)
        return List(n) { i -> v.words.subList(i * v.words.size / n, (i + 1) * v.words.size / n).joinToString(" ") }
    }

    /** How many pieces a verse is cut into for putting in order: a piece per three words or so, 2 to 6. */
    fun pieces(v: Ayah) = minOf(v.words.size, ((v.words.size + 2) / 3).coerceIn(2, 6))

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
        Murajaah.schedule(c, surah)
        Streak.record(c)
    }
}

/**
 * What is known about one verse ([verse] is its index in the surah): mistakes so far ([wrong], weighted), the day it was
 * last seen, and, once its surah has its ✓, the interval and the day it is next due for review (epoch days; 0 = none).
 */
data class VerseLog(val surah: Int, val verse: Int, val wrong: Int = 0, val lastSeen: Long = 0, val nextReview: Long = 0, val intervalDays: Int = 0) {
    val scheduled get() = intervalDays > 0
}

/** Review of memorised surahs, verse by verse, at growing intervals (1, 3, 7, 14, then every 30 days). */
object Murajaah {
    val STEPS = listOf(1, 3, 7, 14, 30)

    /** Scheduled once the surah gets its ✓: due tomorrow. A verse already scheduled keeps its place. */
    fun schedule(l: VerseLog, today: Long) = if (l.scheduled) l else l.copy(intervalDays = 1, nextReview = today + 1)

    /** A wrong answer in a quiz: counted, and a scheduled verse is due again tomorrow. */
    fun mistake(l: VerseLog, today: Long, weight: Int = 1) =
        l.copy(wrong = l.wrong + weight, lastSeen = today, intervalDays = if (l.scheduled) 1 else 0, nextReview = if (l.scheduled) today + 1 else l.nextReview)

    /**
     * A verse recited from memory. Fluent moves a scheduled verse to the next step, unless it was already seen today (a
     * forgotten verse asked again at the end of the session is relearnt, and still comes back tomorrow); unsure counts
     * lightly and keeps its interval; forgot counts heavily and brings it back tomorrow. A verse not yet scheduled is only
     * counted.
     */
    fun rate(l: VerseLog, r: Rating, today: Long): VerseLog = when (r) {
        Rating.FLUENT -> if (!l.scheduled || l.lastSeen == today) l.copy(lastSeen = today) else (STEPS.firstOrNull { it > l.intervalDays } ?: STEPS.last()).let { l.copy(lastSeen = today, intervalDays = it, nextReview = today + it) }
        Rating.UNSURE -> l.copy(wrong = l.wrong + 1, lastSeen = today, nextReview = if (l.scheduled) today + l.intervalDays else l.nextReview)
        Rating.FORGOT -> mistake(l, today, weight = 2)
    }

    /** The verses due on [today], surah by surah in pack order, each in verse order. */
    fun due(logs: Collection<VerseLog>, today: Long) =
        logs.filter { it.scheduled && it.nextReview <= today }.sortedWith(compareBy({ Hafalan.SURAHS.indexOf(it.surah) }, { it.verse }))

    private fun prefs(c: Context) = c.getSharedPreferences("murajaah", Context.MODE_PRIVATE)
    private fun today() = java.time.LocalDate.now().toEpochDay()

    private fun parse(key: String, json: String): VerseLog {
        val (s, v) = key.split(":").map { it.toInt() }
        val j = JSONObject(json)
        return VerseLog(s, v, j.optInt("wrong"), j.optLong("lastSeen"), j.optLong("nextReview"), j.optInt("intervalDays"))
    }

    fun get(c: Context, surah: Int, verse: Int) = prefs(c).getString("$surah:$verse", null)?.let { parse("$surah:$verse", it) } ?: VerseLog(surah, verse)

    private fun put(c: Context, l: VerseLog) = prefs(c).edit().putString("${l.surah}:${l.verse}",
        JSONObject().put("wrong", l.wrong).put("lastSeen", l.lastSeen).put("nextReview", l.nextReview).put("intervalDays", l.intervalDays).toString()).apply()

    fun schedule(c: Context, surah: Int) = repeat(Quran.COUNTS[surah - 1]) { put(c, schedule(get(c, surah, it), today())) }

    fun mistake(c: Context, surah: Int, verse: Int) = put(c, mistake(get(c, surah, verse), today()))

    fun rate(c: Context, surah: Int, verse: Int, r: Rating) = put(c, rate(get(c, surah, verse), r, today()))

    /** What is due today. A surah ✓ from before reviews existed gets its schedule here, the first time it is looked at. */
    fun due(c: Context): List<VerseLog> {
        val logs = prefs(c).all.mapNotNull { (k, v) -> (v as? String)?.let { parse(k, it) } }
        val known = logs.filter { it.scheduled }.map { it.surah }.toSet()
        Hafalan.SURAHS.filter { it !in known && Hafalan.done(c, it) }.forEach { schedule(c, it) }
        return due(prefs(c).all.mapNotNull { (k, v) -> (v as? String)?.let { parse(k, it) } }, today())
    }
}
