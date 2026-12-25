package com.kitsuneeesan.ruju

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

class AbroadTest {
    private val keys = listOf("subuh", "terbit", "dzuhur", "ashar", "maghrib", "isya")
    private fun times(country: String, lat: Double, lon: Double, zone: String, date: String, hanafi: Boolean = false) =
        Abroad(country, lat, lon, Method.of(country), hanafi).day(LocalDate.parse(date), ZoneId.of(zone))!!.let { d -> keys.map(d::getString) }

    /** Within [slack] minutes of a published time. */
    private fun near(expected: String, actual: List<String>, slack: Int = 1) = expected.split(' ').zip(actual).forEachIndexed { i, (e, a) ->
        val off = abs(LocalTime.parse(e).toSecondOfDay() - LocalTime.parse(a).toSecondOfDay()) / 60
        assertTrue("${keys[i]}: expected $e, got $a ($actual)", off <= slack)
    }

    @Test fun matchesAladhan() {
        near("05:34 06:56 12:21 15:25 17:46 19:16", times("SA", 21.4225, 39.8262, "Asia/Riyadh", "2026-12-25"))
        near("04:11 05:39 12:22 15:42 19:06 20:36", times("SA", 21.4225, 39.8262, "Asia/Riyadh", "2026-06-21"))
        near("05:32 06:48 12:34 15:52 18:21 20:21", times("SA", 21.4225, 39.8262, "Asia/Riyadh", "2027-02-20"), 2) // Ramadan: Isha 120 min
        near("05:39 07:03 13:05 16:30 19:06 20:21", times("SG", 1.3521, 103.8198, "Asia/Singapore", "2026-12-25"))
        near("02:37 04:26 11:43 15:32 19:00 20:42", times("JP", 35.6762, 139.6503, "Asia/Tokyo", "2026-06-21"))
        near("05:16 06:49 11:55 14:43 17:02 18:25", times("EG", 30.0444, 31.2357, "Africa/Cairo", "2026-12-25"))
        near("03:45 05:25 12:58 16:58 20:31 22:11", times("US", 40.7128, -74.006, "America/New_York", "2026-06-21"))
        near("05:53 07:14 12:32 16:14 17:50 19:11", times("PK", 24.8607, 67.0011, "Asia/Karachi", "2026-12-25", hanafi = true))
        near("04:55 06:17 11:34 14:31 16:51 18:21", times("QA", 25.2854, 51.531, "Asia/Qatar", "2026-12-25"))
        near("05:15 06:40 11:48 14:37 16:56 18:19", times("KW", 29.3759, 47.9774, "Asia/Kuwait", "2026-12-25"))
        // The Moonsighting Committee adds 5 minutes to Dhuhr and 3 to Maghrib; Aladhan (12:01, 15:56) leaves them out.
        near("06:24 08:05 12:06 13:39 15:59 17:34", times("GB", 51.5074, -0.1278, "Europe/London", "2026-12-25"))
    }

    /** JAKIM's own timetable for Kuala Lumpur (e-Solat, WLY01) through the year; early is what matters, so nothing may be more than a minute before it. */
    @Test fun matchesJakim() = """
        2026-01-15 06:13 07:23 13:25 16:48 19:23 20:36
        2026-03-15 06:12 07:19 13:25 16:34 19:27 20:36
        2026-05-15 05:50 07:01 13:12 16:34 19:20 20:33
        2026-07-15 05:58 07:10 13:22 16:46 19:30 20:45
        2026-09-15 05:57 07:04 13:11 16:12 19:14 20:23
        2026-11-15 05:49 06:58 13:01 16:22 18:59 20:11
        2026-12-25 06:03 07:14 13:16 16:39 19:13 20:28
    """.trim().lines().forEach { val (date, expected) = it.trim().split(' ', limit = 2); near(expected, times("MY", 3.139, 101.6869, "Asia/Kuala_Lumpur", date), 1) }

    /** The app counts from one time to the next, so a day's times must be in order all year, everywhere there is one. */
    @Test fun inOrderAllYear() {
        val places = listOf(
            Triple("SA", 21.4 to 39.8, "Asia/Riyadh"), Triple("CH", 47.37 to 8.54, "Europe/Zurich"), Triple("DE", 52.5 to 13.4, "Europe/Berlin"),
            Triple("FR", 48.86 to 2.35, "Europe/Paris"), Triple("GB", 55.95 to -3.19, "Europe/London"), Triple("NO", 59.9 to 10.75, "Europe/Oslo"),
            Triple("CN", 43.8 to 87.6, "Asia/Shanghai"), Triple("AU", -33.87 to 151.2, "Australia/Sydney"), Triple("NZ", -41.3 to 174.8, "Pacific/Auckland"),
            Triple("US", 47.6 to -122.3, "America/Los_Angeles"), Triple("TR", 41.0 to 29.0, "Europe/Istanbul"),
        )
        for ((country, at, zone) in places) for (i in 0L..364L) {
            val date = LocalDate.of(2027, 1, 1).plusDays(i)
            val t = times(country, at.first, at.second, zone, date.toString())
            assertEquals("$zone $date", t.distinct().sorted(), t)
        }
    }

    @Test fun noSunset() = assertNull(Abroad("NO", 69.65, 18.96, Method.MWL, false).day(LocalDate.of(2027, 6, 21), ZoneId.of("Europe/Oslo")))

    @Test fun surelyAbroad() {
        for ((lat, lon) in listOf(5.89 to 95.32, -8.5 to 140.4, -10.9 to 122.8, -6.2 to 106.8)) assertFalse(Abroad.surely(lat, lon)) // Sabang, Merauke, Rote, Jakarta
        for ((lat, lon) in listOf(21.4 to 39.8, 35.7 to 139.7, 51.5 to -0.1)) assertTrue(Abroad.surely(lat, lon))
    }
}
