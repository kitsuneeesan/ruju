package com.kitsuneeesan.ruju

import org.junit.Assert.assertEquals
import org.junit.Test

class QiblaTest {
    @Test fun jakartaFacesNorthWestish() = assertEquals(295.0, Qibla.bearing(-6.2088, 106.8456), 1.0)
    @Test fun bogorIsNearJakarta() = assertEquals(295.0, Qibla.bearing(-6.5971, 106.8060), 1.5)
    @Test fun londonFacesSouthEast() = assertEquals(119.0, Qibla.bearing(51.5074, -0.1278), 1.0)
    @Test fun newYorkFacesNorthEast() = assertEquals(58.0, Qibla.bearing(40.7128, -74.0060), 1.0)
    @Test fun turnPicksTheShortWay() {
        assertEquals(20.0, Qibla.turn(350.0, 10.0), 1e-9)   // across north, to the right
        assertEquals(-20.0, Qibla.turn(10.0, 350.0), 1e-9)  // across north, to the left
        assertEquals(0.0, Qibla.turn(295.0, 295.0), 1e-9)
        assertEquals(-90.0, Qibla.turn(180.0, 90.0), 1e-9)
        // Unwrapped continuous headings (>360 or negative) must still return -180..180.
        assertEquals(30.0, Qibla.turn(700.0, 10.0), 1e-9)
        assertEquals(-10.0, Qibla.turn(-700.0, 10.0), 1e-9)
        assertEquals(-65.0, Qibla.turn(720.0, 295.0), 1e-9)
    }
}
