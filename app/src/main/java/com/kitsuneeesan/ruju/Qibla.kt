package com.kitsuneeesan.ruju

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** The direction of the Kaaba from a place: initial great-circle bearing, in degrees clockwise from true north (0..360). */
object Qibla {
    private const val KAABA_LAT = 21.4225
    private const val KAABA_LON = 39.8262

    fun bearing(lat: Double, lon: Double): Double {
        val p1 = Math.toRadians(lat)
        val p2 = Math.toRadians(KAABA_LAT)
        val dl = Math.toRadians(KAABA_LON - lon)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    /** How far to turn from [heading] to face [target], in -180..180 (negative is to the left). */
    fun turn(heading: Double, target: Double): Double = ((((target - heading) % 360.0) + 540.0) % 360.0) - 180.0
}
