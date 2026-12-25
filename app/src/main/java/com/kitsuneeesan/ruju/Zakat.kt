package com.kitsuneeesan.ruju

import android.content.Context
import java.time.LocalDate

/**
 * Zakat sums in whole rupiah, following PMA 52/2014 (as amended by PMA 31/2019): 2.5% once the nisab, the value of
 * 85 grams of gold, is reached. Only the figures below are kept, on the phone; what the user owns or earns never is.
 */
object Zakat {
    /** The year BAZNAS's figures below are for (SK 14 and 15 of 2026). Update the three together. */
    const val YEAR = 2026

    /** A figure the sums need: BAZNAS's own until the user types another, or 0 when there is none to offer. */
    enum class Figure(val key: String, val baznas: Long) {
        FITRAH("fitrah", 50_000),
        INCOME("income_nisab", 7_640_144),
        GOLD("gold_price", 0),
    }

    /** [on] is the day the user typed it; null means it is BAZNAS's. */
    data class Value(val amount: Long, val on: LocalDate?) {
        /** From an earlier year, so probably replaced by now. */
        fun old(today: LocalDate) = (on?.year ?: YEAR) < today.year
    }

    private fun prefs(c: Context) = c.getSharedPreferences("zakat", Context.MODE_PRIVATE)

    fun load(c: Context, f: Figure): Value = prefs(c).run {
        val own = getLong(f.key, 0)
        if (own > 0) Value(own, LocalDate.ofEpochDay(getLong("${f.key}_day", 0))) else Value(f.baznas, null)
    }

    /** Keep the user's own figure; 0 goes back to BAZNAS's. */
    fun save(c: Context, f: Figure, amount: Long): Value {
        prefs(c).edit().apply {
            if (amount <= 0 || amount == f.baznas) remove(f.key).remove("${f.key}_day")
            else putLong(f.key, amount).putLong("${f.key}_day", LocalDate.now().toEpochDay())
        }.apply()
        return load(c, f)
    }

    /** What is due, or how far [base] is below the nisab. */
    data class Result(val base: Long, val nisab: Long) {
        val reached get() = nisab > 0 && base >= nisab
        /** 2.5%, rounded up so it is never short. */
        val due get() = if (reached) (base + 39) / 40 else 0
        val short get() = (nisab - base).coerceAtLeast(0)
    }

    fun income(salary: Long, bonus: Long, nisab: Long) = Result(salary + bonus, nisab)

    /** [others] are rupiah: money, silver, securities, the business's current assets; its short-term debts come off. */
    fun wealth(goldMg: Long, goldPrice: Long, others: List<Long>, debts: Long) =
        Result((goldMg * goldPrice / 1000 + others.sum() - debts).coerceAtLeast(0), 85 * goldPrice)

    /** 2.5 kg of rice a person, as "7.5" (in tenths, so no rounding). */
    fun riceTenths(people: Int) = people * 25

    /** Typed rupiah to a number; at most 12 digits (9 for a price), so no sum can overflow. */
    fun digits(s: String, max: Int = 12) = s.filter { it in '0'..'9' }.trimStart('0').take(max)

    /** Typed grams ("12,5" or "12.5") to milligrams; null when it isn't a number of up to 6 digits and 3 decimals. */
    fun milligrams(s: String): Long? {
        if (s.isEmpty()) return 0
        val m = Regex("""(\d{0,6})(?:[.,](\d{0,3}))?""").matchEntire(s) ?: return null
        return (m.groupValues[1].ifEmpty { "0" }).toLong() * 1000 + m.groupValues[2].padEnd(3, '0').toLong()
    }

    /** "7640144" to "7.640.144". */
    fun grouped(digits: String) = digits.reversed().chunked(3).joinToString(".").reversed()

    fun rupiah(n: Long) = "Rp" + grouped(n.toString())

    /** Where the cursor goes between typed digits and their grouped look, counted from the right as the dots are. */
    fun toGrouped(n: Int, at: Int): Int { val right = n - at; return n + (n - 1).coerceAtLeast(0) / 3 - right - (right - 1).coerceAtLeast(0) / 3 }
    fun fromGrouped(n: Int, at: Int): Int { val right = n + (n - 1).coerceAtLeast(0) / 3 - at; return n - (right - right / 4) }
}
