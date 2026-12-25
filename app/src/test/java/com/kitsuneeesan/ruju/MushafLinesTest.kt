package com.kitsuneeesan.ruju

import org.junit.Assert.assertEquals
import org.junit.Test

class MushafLinesTest {
    @Test
    fun versesFlowOnTheSameLine() {
        // Three verses of 2, 3 and 1 words, each word 30 wide: three fit in 100 with a 5 gap.
        val lines = breakMushafLines(listOf(2, 3, 1), maxWidth = 100f, space = 5f) { 30f }
        assertEquals(listOf(3, 3), lines.map { it.size })
        assertEquals(listOf(0, 0, 1), lines[0].map { it.ayah })
        assertEquals(MushafWord(2, 0), lines[1].last())
    }

    @Test
    fun aWordWiderThanTheLineStillGetsItsOwnLine() {
        assertEquals(listOf(1, 1), breakMushafLines(listOf(2), maxWidth = 10f, space = 5f) { 30f }.map { it.size })
    }

    @Test
    fun incrementalLineBreakingMatchesFullPass() {
        val counts = listOf(4, 3, 5, 2, 6, 3, 4, 2)
        val widths = { w: MushafWord -> 22f + ((w.ayah * 7 + w.wordIdx * 11) % 19) }
        val full = breakMushafLines(counts, maxWidth = 135f, space = 6f, width = widths)
        val (first, used) = breakMushafLinesIncremental(emptyList(), 0f, 0, counts.take(3), maxWidth = 135f, space = 6f, width = widths)
        val (combined, _) = breakMushafLinesIncremental(first, used, 3, counts, maxWidth = 135f, space = 6f, width = widths)
        assertEquals(full, combined)
    }
}
