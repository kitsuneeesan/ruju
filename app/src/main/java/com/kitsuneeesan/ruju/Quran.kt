package com.kitsuneeesan.ruju

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.LocalDate

/**
 * Verse-of-the-day reader: walks the Quran from 1:1 to 114:6, one verse per day. Each verse is shown
 * line by line (each Arabic line with its transliteration right underneath) on pages, then its translation.
 * Surahs are cached offline after their first download.
 */
object Quran {
    /** Verses per surah (1..114). */
    val COUNTS = intArrayOf(
        7, 286, 200, 176, 120, 165, 206, 75, 129, 109, 123, 111, 43, 52, 99, 128, 111, 110, 98, 135, 112, 78, 118, 64,
        77, 227, 93, 88, 69, 60, 34, 30, 73, 54, 45, 83, 182, 88, 75, 85, 54, 53, 89, 59, 37, 35, 38, 29, 18, 45, 60,
        49, 62, 55, 78, 96, 29, 22, 24, 13, 14, 11, 11, 18, 12, 12, 30, 52, 52, 44, 28, 28, 20, 56, 40, 31, 50, 40, 46,
        42, 29, 19, 36, 25, 22, 17, 19, 26, 30, 20, 15, 21, 11, 8, 8, 19, 5, 8, 8, 11, 11, 8, 3, 9, 5, 4, 7, 3, 6, 3,
        5, 4, 5, 6,
    )
    val TOTAL = COUNTS.sum()

    private const val API = "https://api.quran.com/api/v4"

    /** A translation the verses come with: its key in a surah's verses and its quran.com id. */
    enum class Lang(val key: String, val id: Int) { ID("id", 33), EN("en", 20) }  // Kementerian Agama; Saheeh International

    /** The translation setting: follow the app's language (the default), or always Indonesian or English. */
    enum class Tr { FOLLOW, ID, EN }

    fun setting(c: Context) = Tr.entries.firstOrNull { it.name == prefs(c).getString("translation", null) } ?: Tr.FOLLOW

    fun setSetting(c: Context, t: Tr) = prefs(c).edit().putString("translation", t.name).apply()

    /** The translation in use; it also picks the language of prayer meanings, dzikir and surah name meanings. */
    fun lang(c: Context) = when (setting(c)) {
        Tr.ID -> Lang.ID
        Tr.EN -> Lang.EN
        Tr.FOLLOW -> if (appInIndonesian()) Lang.ID else Lang.EN
    }

    /** A verse's translation in [lang]; a surah saved before English was offered (or only kept in Indonesian) gives that. */
    fun translation(v: JSONObject, lang: Lang) = v.optString(lang.key).ifEmpty { v.getString(Lang.ID.key) }

    /**
     * Pack items into groups, keeping their order; [fits] says whether a candidate group still fits.
     * Used for words into lines, lines into pages, and translation words into pages.
     */
    fun <T> lines(items: List<T>, fits: (List<T>) -> Boolean): List<List<T>> {
        val out = mutableListOf<MutableList<T>>()
        for (item in items) {
            // An item too big on its own still gets a group of its own.
            if (out.isEmpty() || !fits(out.last() + item)) out += mutableListOf<T>()
            out.last() += item
        }
        return out
    }

    /** Move [delta] verses from [surah]:[ayah], wrapping between 114:6 and 1:1. */
    fun step(surah: Int, ayah: Int, delta: Int): Pair<Int, Int> {
        var i = Math.floorMod((0 until surah - 1).sumOf { COUNTS[it] } + ayah - 1 + delta, TOTAL)
        var s = 0
        while (i >= COUNTS[s]) i -= COUNTS[s++]
        return s + 1 to i + 1
    }

    private fun prefs(c: Context) = c.getSharedPreferences("quran", Context.MODE_PRIVATE)

    /** Current verse, advanced by one for every day that passed since it was last shown. */
    @Synchronized
    fun current(c: Context, today: LocalDate = LocalDate.now()): Pair<Int, Int> {
        val p = prefs(c)
        val day = today.toEpochDay()
        val days = (day - p.getLong("day", day)).coerceAtLeast(0).toInt()
        val pos = step(p.getInt("surah", 1), p.getInt("ayah", 1), days)
        val edit = p.edit().putInt("surah", pos.first).putInt("ayah", pos.second).putLong("day", day)
        if (days > 0) edit.putInt("page", 0) // a new verse starts on its first page
        edit.apply()
        return pos
    }

    /** Previous/next verse buttons. */
    @Synchronized
    fun move(c: Context, delta: Int) {
        val (s, a) = current(c)
        val (ns, na) = step(s, a, delta)
        prefs(c).edit().putInt("surah", ns).putInt("ayah", na).putInt("page", 0).apply()
    }

    /** How long the random-verse widget keeps a verse before it picks another. */
    private const val RANDOM_HOURS = 3L

    /**
     * A random verse: uniform over the whole Quran when its surah is [available] (saved, bundled, or fetched by the
     * caller's check), otherwise uniform over the available surahs by verse count, so it never needs the network.
     */
    fun randomVerse(rnd: kotlin.random.Random, available: (Int) -> Boolean): Pair<Int, Int> {
        val any = step(1, 1, rnd.nextInt(TOTAL))
        if (available(any.first)) return any
        val surahs = (1..114).filter(available).ifEmpty { (78..114).toList() }
        val i = rnd.nextInt(surahs.sumOf { COUNTS[it - 1] })
        var left = i
        for (s in surahs) { if (left < COUNTS[s - 1]) return s to left + 1; left -= COUNTS[s - 1] }
        return surahs.last() to 1
    }

    private fun randomPrefs(c: Context) = c.getSharedPreferences("quran_random", Context.MODE_PRIVATE)

    /** The random widget's verse; a new one when it is older than [RANDOM_HOURS] or there is none yet. */
    @Synchronized
    fun randomCurrent(c: Context, now: Long = System.currentTimeMillis()): Pair<Int, Int> {
        val p = randomPrefs(c)
        val s = p.getInt("surah", 0)
        return if (s != 0 && now - p.getLong("at", 0) < RANDOM_HOURS * 3_600_000L) s to p.getInt("ayah", 1) else shuffle(c, now)
    }

    /** Pick another random verse (what the shuffle button does). Downloads its surah if needed, falling back to saved ones offline. */
    @Synchronized
    fun shuffle(c: Context, now: Long = System.currentTimeMillis()): Pair<Int, Int> {
        val pos = randomVerse(kotlin.random.Random.Default) { n -> n >= 78 || isSaved(c, n) || runCatching { surah(c, n) }.isSuccess }
        randomPrefs(c).edit().putInt("surah", pos.first).putInt("ayah", pos.second).putLong("at", now).putInt("page", 0).apply()
        return pos
    }

    fun randomPage(c: Context) = randomPrefs(c).getInt("page", 0)

    @Synchronized
    fun turnRandomPage(c: Context) = randomPrefs(c).edit().putInt("page", randomPage(c) + 1).apply()

    /** Taps on the verse turn pages; the widget wraps this count around the verse's page count. */
    fun page(c: Context) = prefs(c).getInt("page", 0)

    @Synchronized
    fun turnPage(c: Context) = prefs(c).edit().putInt("page", page(c) + 1).apply()

    /** A verse as its words (Arabic to transliteration) and translation. */
    data class Verse(val words: List<Pair<String, String>>, val translation: String)

    /** Verse [surah]:[ayah]; may download the surah. Blocking. */
    fun verse(c: Context, surah: Int, ayah: Int): Verse {
        val v = surah(c, surah).getJSONArray("ayat").getJSONObject(ayah - 1)
        val w = v.getJSONArray("w")
        return Verse(List(w.length()) { w.getJSONArray(it).let { p -> p.getString(0) to p.getString(1) } }, translation(v, lang(c)))
    }

    /** The offline copy of surah [n]: Indonesian ones where they always were, English ones beside them in en/. */
    private fun file(c: Context, n: Int, lang: Lang) = File(c.filesDir, if (lang == Lang.ID) "verses/$n.json" else "verses/${lang.key}/$n.json")

    fun isSaved(c: Context, n: Int) = file(c, n, lang(c)).exists()

    /** Footnote markers (`<sup foot_note=…>1</sup>`) and any other markup in the translation. */
    private fun plain(html: String) = html.replace(Regex("<sup[^>]*>.*?</sup>"), "").replace(Regex("<[^>]+>"), "").trim()

    /**
     * Surah [n] as {nomor, namaLatin, arti, ayat: [{w: [[arabic, latin], …], id or en}]} in [lang] (read a verse's text
     * with [translation]), from the offline copy or downloaded (and saved) on first use. When English can't be had
     * (offline, not saved yet), the Indonesian one stands in rather than nothing. Blocking.
     */
    fun surah(c: Context, n: Int, lang: Lang = lang(c)): JSONObject {
        val f = file(c, n, lang)
        if (f.exists()) return JSONObject(f.readText())
        // Al-Fatihah and Juz Amma ship with the app (assets/juzamma) in both translations, so they work offline from the start.
        if (n in Hafalan.SURAHS) try { return JSONObject(c.assets.open("juzamma/$n.json").bufferedReader().use { it.readText() }) } catch (_: IOException) {}
        return try { download(f, n, lang) } catch (e: IOException) { if (lang == Lang.ID) throw e else surah(c, n, Lang.ID) }
    }

    private fun download(f: File, n: Int, lang: Lang): JSONObject {
        val chapter = requestJson("$API/chapters/$n?language=${lang.key}").getJSONObject("chapter")
        val ayat = JSONArray()
        var page: Int? = 1
        while (page != null) {
            val res = requestJson(
                "$API/verses/by_chapter/$n?language=${lang.key}&words=true&word_fields=text_uthmani" +
                    "&translations=${lang.id}&per_page=50&page=$page",
            )
            val verses = res.getJSONArray("verses")
            for (i in 0 until verses.length()) {
                val v = verses.getJSONObject(i)
                val words = v.getJSONArray("words")
                val w = JSONArray()
                for (j in 0 until words.length()) {
                    val word = words.getJSONObject(j)
                    if (word.optString("char_type_name") != "word") continue // skip the verse-end marker
                    val latin = word.optJSONObject("transliteration")?.optString("text").orEmpty()
                    w.put(JSONArray().put(word.getString("text_uthmani")).put(if (latin == "null") "" else latin))
                }
                val tr = v.getJSONArray("translations").getJSONObject(0).getString("text")
                ayat.put(JSONObject().put("w", w).put(lang.key, plain(tr)))
            }
            page = res.getJSONObject("pagination").optInt("next_page").takeIf { it > 0 }
        }
        if (ayat.length() != COUNTS[n - 1]) throw IOException("Surah $n: got ${ayat.length()} of ${COUNTS[n - 1]} verses")
        val slim = JSONObject()
            .put("nomor", n).put("namaLatin", chapter.getString("name_simple"))
            .put("arti", chapter.getJSONObject("translated_name").getString("name"))
            .put("ayat", ayat)
        f.parentFile!!.mkdirs()
        // Write then rename, so a half-written file is never mistaken for a saved surah.
        val tmp = File(f.parentFile, "$n.tmp")
        tmp.writeText(slim.toString())
        tmp.renameTo(f)
        return slim
    }
}
