package com.kitsuneeesan.ruju

import org.junit.Assert.assertEquals
import org.junit.Test

class RecitationFollowTest {
    @Test fun movesForwardAndSkipsMissedWords() {
        assertEquals(1 to 1, nextTrackedWord(null, 1 to 1, locked = false))
        assertEquals(1 to 2, nextTrackedWord(1 to 1, 1 to 2, locked = false))
        // Skips missed word (1:3) directly to matched word (1:4).
        assertEquals(1 to 4, nextTrackedWord(1 to 2, 1 to 4, locked = false))
        assertEquals(2 to 1, nextTrackedWord(1 to 4, 2 to 1, locked = false))
    }

    @Test fun suppressesBackwardJitterUnlessLockedRepeat() {
        // Unlocked 1-word or cross-ayah jitter stays put.
        assertEquals(1 to 5, nextTrackedWord(1 to 5, 1 to 4, locked = false))
        assertEquals(2 to 2, nextTrackedWord(2 to 2, 1 to 7, locked = false))
        // Locked 1-word jitter still suppressed; explicit 2+ word or earlier-ayah locked repeat relocates.
        assertEquals(1 to 5, nextTrackedWord(1 to 5, 1 to 4, locked = true))
        assertEquals(1 to 3, nextTrackedWord(1 to 5, 1 to 3, locked = true))
        assertEquals(1 to 6, nextTrackedWord(2 to 2, 1 to 6, locked = true))
    }
}
