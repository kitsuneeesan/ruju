package com.kitsuneeesan.ruju

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** GET (or POST when [body] is given) a JSON endpoint; throws on an HTTP error status. Blocking. */
fun requestJson(url: String, body: JSONObject? = null): JSONObject {
    val conn = URL(url).openConnection() as HttpURLConnection
    // Stay well inside the ~10s a widget broadcast receiver is allowed to run.
    conn.connectTimeout = 8000
    conn.readTimeout = 8000
    if (body != null) {
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.outputStream.use { it.write(body.toString().toByteArray()) }
    }
    try {
        val ok = conn.responseCode < 400
        val json = JSONObject((if (ok) conn.inputStream else conn.errorStream).bufferedReader().use { it.readText() })
        // EQuran.id puts a readable reason in "message" (e.g. an unknown kab/kota).
        if (!ok) throw IOException(json.optString("message").ifEmpty { "HTTP ${conn.responseCode}" })
        return json
    } finally {
        conn.disconnect()
    }
}

object Shalat {
    val KEYS = listOf("subuh", "dzuhur", "ashar", "maghrib", "isya")
    private const val API = "https://equran.id/api/v2/shalat"
    private const val CACHE = "jadwal|"

    fun prefs(c: Context) = c.getSharedPreferences("shalat", Context.MODE_PRIVATE)

    fun location(c: Context): Pair<String, String> {
        val p = prefs(c)
        return p.getString("provinsi", "Jawa Barat")!! to p.getString("kabkota", "Kota Bogor")!!
    }

    fun saveLocation(c: Context, provinsi: String, kabkota: String) =
        prefs(c).edit().putString("provinsi", provinsi).putString("kabkota", kabkota).remove("abroad").apply()

    /** Outside Indonesia: the country and city stand in for the province and regency, and the coordinates are what the times come from. */
    private fun saveAbroad(c: Context, code: String, country: String, city: String, at: Location) =
        prefs(c).edit().putString("provinsi", country).putString("kabkota", city)
            .putString("abroad", "$code|${at.latitude}|${at.longitude}").apply()

    /** The place outside Indonesia the times are for, with the chosen method (the country's own unless set); null in Indonesia. */
    fun abroad(c: Context): Abroad? {
        val p = prefs(c)
        val (code, lat, lon) = p.getString("abroad", null)?.split('|') ?: return null
        return Abroad(code, lat.toDouble(), lon.toDouble(), method(c) ?: Method.of(code), p.getBoolean("hanafi", false))
    }

    /** The method picked in Settings, null = follow the country. */
    fun method(c: Context): Method? = prefs(c).getString("method", null)?.let { m -> Method.entries.firstOrNull { it.name == m } }
    fun setMethod(c: Context, m: Method?) = prefs(c).edit().putString("method", m?.name).apply()
    fun setHanafi(c: Context, on: Boolean) = prefs(c).edit().putBoolean("hanafi", on).apply()

    fun isAuto(c: Context) = prefs(c).getBoolean("auto", true)
    fun setAuto(c: Context, on: Boolean) = prefs(c).edit().putBoolean("auto", on).apply()

    fun hasLocation(c: Context, permission: String = Manifest.permission.ACCESS_COARSE_LOCATION) =
        c.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** Detect where the phone is (a kab/kota, or a city abroad) and save it. Returns false when it couldn't be determined. Blocking. */
    fun autoLocate(c: Context): Boolean {
        if (!hasLocation(c)) return false
        val loc = currentLocation(c) ?: return false
        val addr = address(c, loc, Locale.forLanguageTag("id-ID"))
        // Offline there is no address, but coordinates far outside Indonesia and the phone's time zone still say which country it is.
        val code = addr?.countryCode?.uppercase(Locale.ROOT)
            ?: android.icu.util.TimeZone.getRegion(java.util.TimeZone.getDefault().id).takeIf { Abroad.surely(loc.latitude, loc.longitude) && it != "ID" }
            ?: return false
        if (code != "ID") {
            val language = c.resources.configuration.locales[0]
            val country = Locale("", code).getDisplayCountry(language)
            val known = address(c, loc, language) ?: addr
            saveAbroad(c, code, country, known?.run { locality ?: subAdminArea ?: adminArea } ?: country, loc)
            return true
        }
        val provinsi = match(provinces(), addr?.adminArea) ?: return false
        val cities = cities(provinsi)
        val kabkota = match(cities, addr?.subAdminArea) ?: match(cities, addr?.locality) ?: return false
        saveLocation(c, provinsi, kabkota)
        return true
    }

    @Suppress("DEPRECATION")
    private fun address(c: Context, at: Location, language: Locale) =
        if (!Geocoder.isPresent()) null
        else runCatching { Geocoder(c, language).getFromLocation(at.latitude, at.longitude, 1)?.firstOrNull() }.getOrNull()

    /** With automatic location on: follow the phone, and if it moved to another place redo everything timed by the prayers. Blocking. */
    fun follow(c: Context): Boolean {
        if (!isAuto(c)) return false
        val before = location(c) to prefs(c).getString("abroad", null)
        runCatching { autoLocate(c) }
        if (location(c) to prefs(c).getString("abroad", null) == before) return false
        BaseWidget.render(c)
        Adhan.scheduleNext(c)
        Reminder.scheduleNext(c)
        return true
    }

    /** Keep the coming year's schedule on the phone, so Indonesia works offline too. Only the missing months are fetched; blocking. */
    fun saveYear(c: Context) {
        if (abroad(c) != null) return
        val first = YearMonth.now()
        for (i in 0L..11L) first.plusMonths(i).let { m -> runCatching { month(c, m.year, m.monthValue) }.onFailure { return } }
    }

    /** Instant cached OS fix across all providers (no blocking); null if none is stored yet. */
    @SuppressLint("MissingPermission")
    internal fun lastKnownLocation(c: Context): Location? {
        if (!hasLocation(c)) return null
        val lm = c.getSystemService(LocationManager::class.java)
        val providers = (lm.getProviders(true) + LocationManager.PASSIVE_PROVIDER).distinct()
        return providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    @SuppressLint("MissingPermission")
    internal fun currentLocation(c: Context, maxAgeMs: Long = 5 * 60_000L, timeoutSec: Long = 4L): Location? {
        val last = lastKnownLocation(c)
        if (last != null && System.currentTimeMillis() - last.time in 0..maxAgeMs) return last
        val lm = c.getSystemService(LocationManager::class.java)
        val enabled = lm.getProviders(true)
        val provider = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .firstOrNull { it in enabled } ?: return last
        if (Build.VERSION.SDK_INT >= 30) {
            val latch = CountDownLatch(1)
            val cancel = CancellationSignal()
            var fix: Location? = null
            runCatching {
                lm.getCurrentLocation(provider, cancel, c.mainExecutor) { fix = it; latch.countDown() }
                if (!latch.await(timeoutSec, TimeUnit.SECONDS)) cancel.cancel()
            }
            fix?.let { return it }
        }
        return last
    }

    /** Last resolved coordinates for Qibla; city-geocoded entries stay scoped to the saved city. */
    internal fun savedCoords(c: Context): Triple<Double, Double, Boolean>? {
        val p = prefs(c)
        if (!p.contains("coords_lat") || !p.contains("coords_lon")) return null
        val precise = p.getBoolean("coords_precise", false)
        val (prov, city) = location(c)
        if (!precise && p.getString("coords_city", null) != "$prov|$city") return null
        return Triple(
            java.lang.Double.longBitsToDouble(p.getLong("coords_lat", 0L)),
            java.lang.Double.longBitsToDouble(p.getLong("coords_lon", 0L)),
            precise,
        )
    }

    internal fun saveCoords(c: Context, lat: Double, lon: Double, precise: Boolean) {
        val (prov, city) = location(c)
        prefs(c).edit()
            .putLong("coords_lat", java.lang.Double.doubleToRawLongBits(lat))
            .putLong("coords_lon", java.lang.Double.doubleToRawLongBits(lon))
            .putBoolean("coords_precise", precise)
            .putString("coords_city", "$prov|$city")
            .apply()
    }

    private fun norm(s: String) = s.lowercase()
        .replace("daerah khusus ibukota", "dki").replace("daerah istimewa", "di")
        .replace("kabupaten", "kab").replace("provinsi", "").replace(".", "")
        .replace(Regex("\\s+"), " ").trim()

    /** Map a Geocoder name ("Daerah Istimewa Yogyakarta", "Kota Jakarta Selatan") onto the API's list. */
    fun match(options: List<String>, name: String?): String? {
        val n = norm(name ?: return null)
        val o = options.map { it to norm(it) }
        return o.firstOrNull { it.second == n }?.first
            ?: o.filter { n.startsWith(it.second + " ") }.maxByOrNull { it.second.length }?.first
            ?: o.firstOrNull { it.second.endsWith(" $n") || n.endsWith(" ${it.second}") }?.first
    }

    private fun call(path: String, body: JSONObject?) = requestJson(API + path, body).also {
        if (it.optInt("code") != 200) throw IOException(it.optString("message"))
    }

    private fun JSONArray.strings() = List(length()) { getString(it) }

    fun provinces() = call("/provinsi", null).getJSONArray("data").strings()

    fun cities(provinsi: String) =
        call("/kabkota", JSONObject().put("provinsi", provinsi)).getJSONArray("data").strings()

    /** Monthly schedule for the saved location; months before the current one (or for another place) are dropped. */
    fun month(c: Context, year: Int, month: Int): JSONArray {
        abroad(c)?.let { a -> return JSONArray((1..YearMonth.of(year, month).lengthOfMonth()).mapNotNull { a.day(LocalDate.of(year, month, it)) }) }
        val (provinsi, kabkota) = location(c)
        val key = "$CACHE$provinsi|$kabkota|$year-$month"
        val p = prefs(c)
        p.getString(key, null)?.let { return JSONArray(it) }
        val body = JSONObject().put("provinsi", provinsi).put("kabkota", kabkota)
            .put("bulan", month).put("tahun", year)
        val days = call("", body).getJSONObject("data").getJSONArray("jadwal")
        val edit = p.edit()
        val now = LocalDate.now()
        val place = "$CACHE$provinsi|$kabkota|"
        p.all.keys.filter { it.startsWith(CACHE) }.filter { k ->
            val (y, m) = k.substringAfterLast('|').split('-').map { it.toInt() }
            !k.startsWith(place) || y * 12 + m < now.year * 12 + now.monthValue
        }.forEach { edit.remove(it) }
        edit.putString(key, days.toString()).apply()
        return days
    }

    fun find(days: JSONArray, date: LocalDate): JSONObject? =
        (0 until days.length()).map { days.getJSONObject(it) }
            .firstOrNull { it.getString("tanggal_lengkap") == date.toString() }

    fun times(day: JSONObject) = KEYS.map { LocalTime.parse(day.getString(it)) }

    /** [date]'s entry, from its own month (so it works across month ends); null when offline and not cached. May hit the network. */
    fun day(c: Context, date: LocalDate): JSONObject? =
        runCatching { abroad(c).let { if (it != null) it.day(date) else find(month(c, date.year, date.monthValue), date) } }.getOrNull()

    /** Imsak (the fasting cut-off before Fajr); 10 minutes before Subuh if an older cache lacks it. */
    fun imsak(day: JSONObject): LocalTime =
        day.optString("imsak").takeIf { it.isNotEmpty() }?.let(LocalTime::parse) ?: LocalTime.parse(day.getString("subuh")).minusMinutes(10)

    /**
     * Index (into KEYS) of the next prayer and minutes until it.
     * After Isya it is tomorrow's Subuh; [tomorrowSubuh] falls back to today's when
     * tomorrow is in a month we haven't fetched (last day of month, ~1 min off).
     */
    fun next(today: List<LocalTime>, tomorrowSubuh: LocalTime, now: LocalTime): Pair<Int, Int> {
        val nowMin = now.hour * 60 + now.minute
        today.forEachIndexed { i, t ->
            val m = t.hour * 60 + t.minute
            if (m > nowMin) return i to m - nowMin
        }
        return 0 to 24 * 60 - nowMin + tomorrowSubuh.hour * 60 + tomorrowSubuh.minute
    }

    /**
     * The prayer whose time is running now and when it ends: Fajr until sunrise, Dhuhr..Maghrib until
     * the next prayer, Isha until the next Fajr (also covers the hours after midnight). Null between
     * sunrise and Dhuhr, when no obligatory prayer is due.
     */
    fun current(today: List<LocalTime>, sunrise: LocalTime, tomorrowSubuh: LocalTime, now: LocalTime): Pair<Int, LocalTime>? {
        val n = now.withSecond(0).withNano(0)
        return when {
            n < today[0] -> 4 to today[0]
            n < sunrise -> 0 to sunrise
            n < today[1] -> null
            else -> (4 downTo 1).first { n >= today[it] }.let { it to if (it < 4) today[it + 1] else tomorrowSubuh }
        }
    }

    /** Whole minutes from [now] until [t], wrapping past midnight. */
    fun minutesUntil(now: LocalTime, t: LocalTime): Int =
        ((t.hour * 60 + t.minute) - (now.hour * 60 + now.minute) + 24 * 60) % (24 * 60)

    /** Fraction of [start]..[end] that has passed at [now]; handles windows that cross midnight (Isha). */
    fun elapsed(start: LocalTime, end: LocalTime, now: LocalTime): Float {
        fun min(t: LocalTime) = t.hour * 60 + t.minute
        val day = 24 * 60
        val total = (min(end) - min(start) + day) % day
        val done = (min(now) - min(start) + day) % day
        return if (total == 0) 0f else (done.toFloat() / total).coerceIn(0f, 1f)
    }

    /** Fraction of the gap between the previous prayer and the next one that has passed (0..1). */
    fun progress(times: List<LocalTime>, next: Int, minutes: Int): Float {
        fun min(t: LocalTime) = t.hour * 60 + t.minute
        val gap = if (next > 0) min(times[next]) - min(times[next - 1]) else 24 * 60 - min(times[4]) + min(times[0])
        return ((gap - minutes).toFloat() / gap).coerceIn(0f, 1f)
    }
}
