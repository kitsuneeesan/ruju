package com.kitsuneeesan.ruju

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ZakatTest {
    @Test fun incomeAtAndBelowTheNisab() {
        val n = Zakat.Figure.INCOME.baznas
        assertEquals(191_004, Zakat.income(n, 0, n).due) // 2.5% of 7,640,144 is 191,003.6
        val below = Zakat.income(n - 1, 0, n)
        assertFalse(below.reached); assertEquals(0, below.due); assertEquals(1, below.short)
        assertEquals(250_000, Zakat.income(8_000_000, 2_000_000, n).due)
        assertEquals(n, Zakat.income(0, 0, n).short)
    }

    @Test fun wealthAddsEverythingUpAgainst85Grams() {
        val price = 2_000_000L
        assertEquals(4_250_000, Zakat.wealth(85_000, price, emptyList(), 0).due) // gold alone, exactly the nisab
        assertFalse(Zakat.wealth(84_999, price, emptyList(), 0).reached)
        assertEquals(170_000_000, Zakat.wealth(10_000, price, listOf(100_000_000, 60_000_000), 10_000_000).base)
        assertEquals(0, Zakat.wealth(0, price, listOf(5_000_000), 9_000_000).base) // debts above assets
        assertFalse(Zakat.wealth(85_000, 0, listOf(1_000_000_000), 0).reached) // no gold price yet, so no nisab
    }

    @Test fun theLargestInputsDoNotOverflow() {
        val most = Zakat.digits("9".repeat(40)).toLong()
        val r = Zakat.wealth(Zakat.milligrams("999999,999")!!, Zakat.digits("9".repeat(40), 9).toLong(), List(4) { most }, 0)
        assertTrue(r.base > 4 * most && r.due > 0)
    }

    @Test fun typing() {
        assertEquals("7640144", Zakat.digits("Rp 07.640.144")); assertEquals("", Zakat.digits("-"))
        assertEquals(12_500L, Zakat.milligrams("12,5")); assertEquals(12_050L, Zakat.milligrams("12.05")); assertEquals(0L, Zakat.milligrams(""))
        assertEquals(500L, Zakat.milligrams(",5")); assertEquals(null, Zakat.milligrams("1,2,3"))
        assertEquals("Rp7.640.144", Zakat.rupiah(7_640_144)); assertEquals("Rp0", Zakat.rupiah(0)); assertEquals("Rp100", Zakat.rupiah(100))
        assertEquals(75, Zakat.riceTenths(3))
    }

    @Test fun theCursorStaysOnItsDigit() {
        for (n in 0..12) {
            val shown = Zakat.grouped("1".repeat(n))
            assertEquals(0, Zakat.toGrouped(n, 0)); assertEquals(shown.length, Zakat.toGrouped(n, n))
            for (i in 0..n) {
                assertEquals(i, shown.take(Zakat.toGrouped(n, i)).count { it == '1' })
                assertEquals(i, Zakat.fromGrouped(n, Zakat.toGrouped(n, i)))
            }
            for (t in 0..shown.length) assertTrue(Zakat.fromGrouped(n, t) in 0..n)
        }
    }

    @Test fun oldFigures() {
        assertFalse(Zakat.Value(1, null).old(LocalDate.of(Zakat.YEAR, 12, 31)))
        assertTrue(Zakat.Value(1, null).old(LocalDate.of(Zakat.YEAR + 1, 1, 1)))
        assertFalse(Zakat.Value(1, LocalDate.of(2027, 1, 2)).old(LocalDate.of(2027, 5, 1)))
    }
}
