package com.kitsuneeesan.ruju

import com.batoulapps.adhan2.CalculationMethod
import com.batoulapps.adhan2.CalculationParameters
import com.batoulapps.adhan2.Coordinates
import com.batoulapps.adhan2.HighLatitudeRule
import com.batoulapps.adhan2.Madhab
import com.batoulapps.adhan2.PrayerAdjustments
import com.batoulapps.adhan2.PrayerTimes
import com.batoulapps.adhan2.data.DateComponents
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import kotlin.math.abs

/** Whose Fajr and Isha angles to use abroad. The names are proper names, the same in every language. */
enum class Method(val label: String, internal val params: () -> CalculationParameters) {
    MWL("Muslim World League", { CalculationMethod.MUSLIM_WORLD_LEAGUE.parameters }),
    MAKKAH("Umm al-Qura, Makkah", { CalculationMethod.UMM_AL_QURA.parameters }),
    // 18° for both, plus the minutes JAKIM adds to be safe (compared with its own e-Solat timetable).
    JAKIM("JAKIM, Malaysia", { CalculationParameters(fajrAngle = 18.0, ishaAngle = 18.0, methodAdjustments = PrayerAdjustments(fajr = 2, dhuhr = 3, asr = 2, maghrib = 2, isha = 2)) }),
    SINGAPORE("MUIS, Singapore", { CalculationMethod.SINGAPORE.parameters }),
    EGYPT("Egyptian General Authority of Survey", { CalculationMethod.EGYPTIAN.parameters }),
    TURKEY("Diyanet, Türkiye", { CalculationMethod.TURKEY.parameters }),
    ISNA("ISNA, North America", { CalculationMethod.NORTH_AMERICA.parameters }),
    KARACHI("University of Islamic Sciences, Karachi", { CalculationMethod.KARACHI.parameters }),
    DUBAI("Dubai", { CalculationMethod.DUBAI.parameters }),
    QATAR("Qatar", { CalculationMethod.QATAR.parameters }),
    KUWAIT("Kuwait", { CalculationMethod.KUWAIT.parameters }),
    MOONSIGHTING("Moonsighting Committee", { CalculationMethod.MOON_SIGHTING_COMMITTEE.parameters });

    companion object {
        fun of(country: String) = when (country) {
            "SA" -> MAKKAH
            "MY" -> JAKIM
            "SG", "BN" -> SINGAPORE
            "EG" -> EGYPT
            "TR" -> TURKEY
            "US", "CA" -> ISNA
            "PK", "IN", "BD", "AF" -> KARACHI
            "AE" -> DUBAI
            "QA" -> QATAR
            "KW" -> KUWAIT
            "GB", "IE" -> MOONSIGHTING
            else -> MWL
        }
    }
}

/** A place outside Indonesia. EQuran.id has no schedule for it, so the times are worked out on the phone, offline. */
class Abroad(val country: String, val lat: Double, val lon: Double, val method: Method, val hanafi: Boolean) {

    /** [date]'s times under EQuran.id's names, so the rest of the app needn't know the difference; null where the sun doesn't rise or set. */
    fun day(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): JSONObject? {
        val base = method.params()
        val params = base.copy(
            madhab = if (hanafi) Madhab.HANAFI else Madhab.SHAFI,
            // In summer far from the equator twilight can last all night; this keeps Fajr and Isha a share of the night apart from the sun.
            highLatitudeRule = if (abs(lat) > 48) HighLatitudeRule.SEVENTH_OF_THE_NIGHT else HighLatitudeRule.TWILIGHT_ANGLE,
            // Umm al-Qura: Isha comes 90 minutes after Maghrib, 120 in Ramadan.
            prayerAdjustments = PrayerAdjustments(isha = if (method == Method.MAKKAH && HijrahDate.from(date).get(ChronoField.MONTH_OF_YEAR) == 9) 30 else 0),
        )
        val t = runCatching { PrayerTimes(Coordinates(lat, lon), DateComponents(date.year, date.monthValue, date.dayOfMonth), params) }.getOrNull() ?: return null
        val at = listOf(t.fajr, t.sunrise, t.dhuhr, t.asr, t.maghrib, t.isha).map { Instant.ofEpochMilli(it.toEpochMilliseconds()).atZone(zone).toLocalDateTime() }
        if (at.take(5).any { it.toLocalDate() != date }) return null
        return JSONObject().put("tanggal_lengkap", date.toString()).apply {
            listOf("subuh", "terbit", "dzuhur", "ashar", "maghrib", "isya").zip(at).forEach { (k, x) ->
                // ponytail: an Isha past midnight (far west in a time zone, midsummer) shows as 23:59, since a day's times must stay in order.
                put(k, if (x.toLocalDate() == date) "%02d:%02d".format(java.util.Locale.ROOT, x.hour, x.minute) else "23:59")
            }
        }
    }

    companion object {
        /** Certainly not Indonesia, whatever the network says: outside the box around the whole country. */
        fun surely(lat: Double, lon: Double) = lat !in -11.2..6.3 || lon !in 94.8..141.2
    }
}
