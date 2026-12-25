package com.kitsuneeesan.ruju

/**
 * Guesses how far a surah has been read from what is on screen. A verse counts once it has been shown whole and there was
 * time to read it ([SECONDS_PER_WORD]); the time spent runs on from verse to verse, so scrolling on a little early is fine.
 * Verses jumped over don't count, nor do those after them.
 *
 * [words] gives a verse's length, [ayah] how far the target already is in this surah (null: it isn't this surah's turn).
 */
internal class ReadingClock(private var ayah: Int?, private val words: (Int) -> Int) {
    private var seen = ayah ?: 0
    private var time = 0f
    private var held: IntRange? = null

    /** [visible] was on screen for [seconds] more, with the target at [at]. Returns how far the surah is read now. */
    fun tick(at: Int?, visible: IntRange, seconds: Float): Int? {
        if (at != ayah) {
            // Moved from outside: the user marked a verse. Take their word for it until they scroll on.
            ayah = at
            seen = at ?: 0
            time = 0f
            held = visible
        }
        if (at == null || visible == held) return at
        held = null
        if (visible.first > seen + 1) return at
        seen = maxOf(seen, visible.last)
        time += seconds
        var n: Int = at
        while (n < seen && time >= cost(n + 1)) time -= cost(++n)
        // Nothing left to read here: don't save up time for the next page, beyond a long verse that is partly in view.
        if (n == seen) time = time.coerceAtMost(cost(n + 1))
        ayah = n
        return n
    }

    private fun cost(verse: Int) = (words(verse) * SECONDS_PER_WORD).coerceAtLeast(1f)

    private companion object {
        /** 200 words a minute: faster than most people recite, so real reading isn't missed; a glance at the page is. */
        const val SECONDS_PER_WORD = .3f
    }
}

/** Which verses in a row were recited aloud, from the word the listener is at. */
internal class RecitedVerses {
    private var first = 0
    private var at = 0

    /** Now at [word] of [ayah], which has [words]. Returns the verses finished since the reciter last skipped any, if any. */
    fun at(ayah: Int, word: Int, words: Int): IntRange? {
        // Two very short verses can go by between two updates; more than that is a jump.
        if (first == 0 || ayah > at + 2 || ayah < first) first = ayah
        at = ayah
        return (first..if (word >= words) ayah else ayah - 1).takeUnless { it.isEmpty() }
    }
}
