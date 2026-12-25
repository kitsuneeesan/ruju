package com.kitsuneeesan.ruju

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeLayoutTest {
    @Test fun parsesAndPreservesAllCards() {
        val parsed = HomeLayout.parse("streak:SMALL, bad:LARGE, streak:WIDE, verse:WIDE")
        assertEquals(HomeCard.entries.size, parsed.size)
        assertEquals(HomeCardConfig(HomeCard.STREAK, CardSize.SMALL), parsed[0])
        assertEquals(HomeCardConfig(HomeCard.VERSE, CardSize.WIDE), parsed[1])
        assertEquals(HomeLayout.defaults(), HomeLayout.parse(null))
        assertEquals(HomeLayout.defaults(), HomeLayout.parse(HomeLayout.format(HomeLayout.defaults())))
    }

    @Test fun packsTwoColumnRows() {
        val items = listOf(
            HomeCardConfig(HomeCard.VERSE, CardSize.LARGE),
            HomeCardConfig(HomeCard.STREAK, CardSize.SMALL),
            HomeCardConfig(HomeCard.BACA, CardSize.SMALL),
            HomeCardConfig(HomeCard.ISLAMIC_DAY, CardSize.SMALL),
            HomeCardConfig(HomeCard.RAMADAN_DAY, CardSize.WIDE),
        )
        val rows = HomeLayout.packRows(items)
        assertEquals(
            listOf(
                listOf(HomeCard.VERSE),
                listOf(HomeCard.STREAK, HomeCard.BACA),
                listOf(HomeCard.ISLAMIC_DAY),
                listOf(HomeCard.RAMADAN_DAY),
            ),
            rows.map { r -> r.map { it.card } },
        )
    }

    @Test fun movesAndResizesWithinBounds() {
        val base = listOf(
            HomeCardConfig(HomeCard.VERSE, CardSize.LARGE),
            HomeCardConfig(HomeCard.STREAK, CardSize.WIDE),
            HomeCardConfig(HomeCard.BACA, CardSize.WIDE),
        )
        val moved = HomeLayout.move(base, HomeCard.BACA, HomeCard.VERSE)
        assertEquals(listOf(HomeCard.BACA, HomeCard.VERSE, HomeCard.STREAK), moved.map { it.card })

        val resized = HomeLayout.resize(moved, HomeCard.STREAK, CardSize.SMALL)
        assertEquals(CardSize.SMALL, resized.first { it.card == HomeCard.STREAK }.size)

        assertEquals(CardSize.WIDE, HomeLayout.stepResize(CardSize.SMALL, 80f, 0f, 50f, 40f))
        assertEquals(CardSize.LARGE, HomeLayout.stepResize(CardSize.SMALL, 80f, 60f, 50f, 40f))
        assertEquals(CardSize.LARGE, HomeLayout.stepResize(CardSize.WIDE, 0f, 60f, 50f, 40f))
        assertEquals(CardSize.SMALL, HomeLayout.stepResize(CardSize.WIDE, -80f, 0f, 50f, 40f))
        // Capped at LARGE (Verse of the Day size) even when dragged further out.
        assertEquals(CardSize.LARGE, HomeLayout.stepResize(CardSize.LARGE, 200f, 200f, 50f, 40f))
        assertEquals(CardSize.WIDE, HomeLayout.stepResize(CardSize.LARGE, 0f, -60f, 50f, 40f))
        assertEquals(CardSize.SMALL, HomeLayout.stepResize(CardSize.LARGE, -80f, 0f, 50f, 40f))
    }
}
