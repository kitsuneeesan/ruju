package com.kitsuneeesan.ruju

import org.junit.Assert.assertEquals
import org.junit.Test

class StreakTest {
    @Test fun firstDayStartsAtOne() = assertEquals(1, Streak.next(-1, 0, 100))
    @Test fun sameDayDoesNotCountTwice() = assertEquals(4, Streak.next(100, 4, 100))
    @Test fun nextDayAddsOne() = assertEquals(5, Streak.next(99, 4, 100))
    @Test fun aMissedDayStartsOver() = assertEquals(1, Streak.next(97, 4, 100))
    @Test fun standingSurvivesUntilTheEndOfTomorrow() {
        assertEquals(4, Streak.standing(100, 4, 100))  // done today
        assertEquals(4, Streak.standing(99, 4, 100))   // done yesterday: still alive today
        assertEquals(0, Streak.standing(98, 4, 100))   // missed yesterday: broken
        assertEquals(0, Streak.standing(-1, 0, 100))   // never started
    }
}
