package com.kitsuneeesan.ruju

import android.content.Context

/** Card size presets for the customizable area below the prayer schedule; [LARGE] matches Verse of the Day. */
enum class CardSize(val cols: Int, val labelRes: Int) {
    SMALL(1, R.string.home_size_small),
    WIDE(2, R.string.home_size_medium),
    LARGE(2, R.string.home_size_large),
}

/** Identifiers for the customizable cards below the prayer schedule, in their default order. */
enum class HomeCard(val id: String, val defaultSize: CardSize, val titleRes: Int) {
    VERSE("verse", CardSize.LARGE, R.string.home_verse),
    RAMADAN_FAST("ramadan_fast", CardSize.WIDE, R.string.ramadan_imsak_label),
    PUASA_RECAP("puasa_recap", CardSize.WIDE, R.string.puasa_title),
    PUASA_BEFORE("puasa_before", CardSize.WIDE, R.string.puasa_title),
    RAMADAN_DAY("ramadan_day", CardSize.WIDE, R.string.home_imsakiyah),
    STREAK("streak", CardSize.WIDE, R.string.home_card_streak),
    BACA("baca", CardSize.WIDE, R.string.baca_title),
    ISLAMIC_DAY("islamic_day", CardSize.WIDE, R.string.islamic_title),
}

data class HomeCardConfig(val card: HomeCard, val size: CardSize)

/**
 * Persistence, 2-column row packing, reordering, and bounded resizing for the cards below the prayer schedule.
 */
object HomeLayout {
    private const val PREF = "home_layout"
    private const val KEY = "cards"

    fun defaults(): List<HomeCardConfig> = HomeCard.entries.map { HomeCardConfig(it, it.defaultSize) }

    fun parse(raw: String?): List<HomeCardConfig> {
        val seen = HashSet<HomeCard>()
        val out = ArrayList<HomeCardConfig>(HomeCard.entries.size)
        raw.orEmpty().split(',').forEach { token ->
            val parts = token.trim().split(':')
            if (parts.isEmpty()) return@forEach
            val card = HomeCard.entries.firstOrNull { it.id == parts[0] } ?: return@forEach
            if (!seen.add(card)) return@forEach
            val size = parts.getOrNull(1)?.let { s -> CardSize.entries.firstOrNull { it.name == s } } ?: card.defaultSize
            out += HomeCardConfig(card, size)
        }
        HomeCard.entries.forEach { card ->
            if (seen.add(card)) out += HomeCardConfig(card, card.defaultSize)
        }
        return out
    }

    fun format(items: List<HomeCardConfig>): String = items.joinToString(",") { "${it.card.id}:${it.size.name}" }

    fun load(c: Context): List<HomeCardConfig> = parse(c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, null))

    fun save(c: Context, items: List<HomeCardConfig>) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY, format(items)).apply()
    }

    fun reset(c: Context): List<HomeCardConfig> {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().remove(KEY).apply()
        return defaults()
    }

    /** Packs 1-column cards into pairs and gives 2-column cards their own full-width row. */
    fun packRows(items: List<HomeCardConfig>): List<List<HomeCardConfig>> {
        val rows = ArrayList<List<HomeCardConfig>>()
        var left: HomeCardConfig? = null
        for (item in items) {
            if (item.size.cols >= 2) {
                left?.let { rows += listOf(it); left = null }
                rows += listOf(item)
            } else if (left == null) {
                left = item
            } else {
                rows += listOf(left, item)
                left = null
            }
        }
        left?.let { rows += listOf(it) }
        return rows
    }

    /** Moves [from] to the position currently occupied by [to], preserving all other items' relative order. */
    fun move(items: List<HomeCardConfig>, from: HomeCard, to: HomeCard): List<HomeCardConfig> {
        if (from == to) return items
        val fromIdx = items.indexOfFirst { it.card == from }
        val toIdx = items.indexOfFirst { it.card == to }
        if (fromIdx < 0 || toIdx < 0) return items
        val mutable = items.toMutableList()
        val moved = mutable.removeAt(fromIdx)
        mutable.add(toIdx, moved)
        return mutable
    }

    fun resize(items: List<HomeCardConfig>, card: HomeCard, size: CardSize): List<HomeCardConfig> =
        items.map { if (it.card == card) it.copy(size = size) else it }

    /** Maps a corner resize drag delta from [start] to the matching preset, capped at [CardSize.LARGE]. */
    fun stepResize(start: CardSize, dx: Float, dy: Float, thresholdX: Float, thresholdY: Float): CardSize = when (start) {
        CardSize.SMALL -> when {
            dy > thresholdY -> CardSize.LARGE
            dx > thresholdX -> CardSize.WIDE
            else -> CardSize.SMALL
        }
        CardSize.WIDE -> when {
            dx < -thresholdX -> CardSize.SMALL
            dy > thresholdY -> CardSize.LARGE
            else -> CardSize.WIDE
        }
        CardSize.LARGE -> when {
            dx < -thresholdX -> CardSize.SMALL
            dy < -thresholdY -> CardSize.WIDE
            else -> CardSize.LARGE
        }
    }
}
