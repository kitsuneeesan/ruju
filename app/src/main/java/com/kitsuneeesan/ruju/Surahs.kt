package com.kitsuneeesan.ruju

import android.content.Context
import org.json.JSONArray

/** A surah's names and facts, from assets/surahs.json (made by tools/gen_surahs.py); available offline. [meaning] is in the translation's language. */
class SurahInfo(val n: Int, val latin: String, val ar: String, val meaning: String, val meccan: Boolean, val verses: Int) {
}

object Surahs {
    @Volatile private var cache: Pair<Quran.Lang, List<SurahInfo>>? = null

    fun all(c: Context): List<SurahInfo> {
        val lang = Quran.lang(c)
        return cache?.takeIf { it.first == lang }?.second ?: synchronized(this) {
            cache?.takeIf { it.first == lang }?.second ?: JSONArray(c.assets.open("surahs.json").bufferedReader().use { it.readText() }).let { a ->
                List(a.length()) {
                    a.getJSONObject(it).run { SurahInfo(getInt("n"), getString("latin"), getString("ar"), optString(lang.key).ifEmpty { getString("en") }, getString("place") == "makkah", getInt("verses")) }
                }
            }.also { cache = lang to it }
        }
    }

    private fun prefs(c: Context) = c.getSharedPreferences("reader", Context.MODE_PRIVATE)

    /** Where the reader was last left, as (surah, ayah), or null if it never was opened. */
    fun lastRead(c: Context): Pair<Int, Int>? = prefs(c).takeIf { it.contains("last_surah") }?.let { it.getInt("last_surah", 1) to it.getInt("last_ayah", 1) }

    fun setLastRead(c: Context, surah: Int, ayah: Int) = prefs(c).edit().putInt("last_surah", surah).putInt("last_ayah", ayah).apply()

    fun arabicSize(c: Context) = prefs(c).getInt("ar_size", 28)

    fun setArabicSize(c: Context, sp: Int) = prefs(c).edit().putInt("ar_size", sp.coerceIn(20, 44)).apply()
}
