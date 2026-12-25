package com.kitsuneeesan.ruju

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class OrbitAndBookmarkTest {
    @Test fun parsesAndDeduplicatesBookmarks() {
        val parsed = Surahs.parseBookmarks("2:255, 1:1, 2:255, bad, 0:1, 115:1, 1:8, 114:6")
        assertEquals(listOf(2 to 255, 1 to 1, 114 to 6), parsed)
        assertEquals("2:255,1:1,114:6", Surahs.formatBookmarks(parsed))
        assertEquals(emptyList<Pair<Int, Int>>(), Surahs.parseBookmarks(""))
    }

    @Test fun orbitWaveTracksDayNightContinuously() {
        val sr = LocalTime.of(5, 45).toSecondOfDay()
        val mg = LocalTime.of(18, 5).toSecondOfDay()
        val noon = LocalTime.of(12, 0).toSecondOfDay()
        val nightLate = LocalTime.of(23, 50).toSecondOfDay()
        val afterMidnight = LocalTime.of(0, 10).toSecondOfDay()

        val (uSr, nightSr) = OrbitMath.stateAt(sr, sr, mg)
        assertFalse(nightSr)
        assertEquals(0f, uSr, 0.001f)

        val (uNoon, nightNoon) = OrbitMath.stateAt(noon, sr, mg)
        assertFalse(nightNoon)
        assertTrue(uNoon in 0.45f..0.55f)

        val (uMg, nightMg) = OrbitMath.stateAt(mg, sr, mg)
        assertTrue(nightMg)
        assertEquals(0f, uMg, 0.001f)

        val (uLate, nightLateFlag) = OrbitMath.stateAt(nightLate, sr, mg)
        val (uAfter, nightAfterFlag) = OrbitMath.stateAt(afterMidnight, sr, mg)
        assertTrue(nightLateFlag && nightAfterFlag)
        assertTrue(uAfter > uLate)
    }

    @Test fun orbitWaveGeometryJoinsAtHorizon() {
        val w = OrbitMath.wave(10f, 20f, 290f, 160f, 12 * 3600 + 1800)
        val (startNightX, startNightY) = OrbitMath.point(w, 0f, night = true)
        val (endNightX, endNightY) = OrbitMath.point(w, 1f, night = true)
        val (startDayX, startDayY) = OrbitMath.point(w, 0f, night = false)
        val (endDayX, endDayY) = OrbitMath.point(w, 1f, night = false)
        val (_, valleyY) = OrbitMath.point(w, 0.5f, night = true)
        val (_, peakY) = OrbitMath.point(w, 0.5f, night = false)
        assertEquals(w.left, startNightX, 0.01f)
        assertEquals(w.horizonY, startNightY, 0.01f)
        assertEquals(w.xMid, endNightX, 0.01f)
        assertEquals(w.horizonY, endNightY, 0.01f)
        assertEquals(w.xMid, startDayX, 0.01f)
        assertEquals(w.horizonY, startDayY, 0.01f)
        assertEquals(w.right, endDayX, 0.01f)
        assertEquals(w.horizonY, endDayY, 0.01f)
        assertTrue(valleyY > w.horizonY)
        assertTrue(peakY < w.horizonY)
    }

    private fun assertRange(expected: ClosedFloatingPointRange<Float>, actual: ClosedFloatingPointRange<Float>?) {
        assertTrue("Expected non-null range $expected", actual != null)
        assertEquals(expected.start, actual!!.start, 1e-4f)
        assertEquals(expected.endInclusive, actual.endInclusive, 1e-4f)
    }

    @Test fun hijriOrbitTrailsStartFromMaghribAndKeepNightDuringDay() {
        val atMaghrib = OrbitMath.trails(0f, isNight = true)
        assertEquals(null, atMaghrib.nightActive)
        assertEquals(null, atMaghrib.dayActive)
        assertRange(0f..1f, atMaghrib.nightDashed)
        assertRange(0f..1f, atMaghrib.dayDashed)

        val midNight = OrbitMath.trails(0.4f, isNight = true)
        assertRange(0f..0.4f, midNight.nightActive)
        assertRange(0.4f..1f, midNight.nightDashed)
        assertEquals(null, midNight.dayActive)
        assertRange(0f..1f, midNight.dayDashed)

        val midDay = OrbitMath.trails(0.35f, isNight = false)
        assertRange(0f..1f, midDay.nightActive)
        assertEquals(null, midDay.nightDashed)
        assertRange(0f..0.35f, midDay.dayActive)
        assertRange(0.35f..1f, midDay.dayDashed)

        assertTrue(OrbitMath.isMarkerPassed(0.8f, atNight = true, u = 0.2f, isNight = false))
        assertTrue(OrbitMath.isMarkerPassed(0.1f, atNight = false, u = 0.2f, isNight = false))
        assertFalse(OrbitMath.isMarkerPassed(0.6f, atNight = false, u = 0.2f, isNight = false))
        assertFalse(OrbitMath.isMarkerPassed(0.1f, atNight = false, u = 0.5f, isNight = true))
        assertTrue(OrbitMath.isMarkerPassed(0.2f, atNight = true, u = 0.5f, isNight = true))
    }
}
