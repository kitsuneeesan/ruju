package com.kitsuneeesan.ruju

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit

internal val PRAYER_NAMES = intArrayOf(R.string.subuh, R.string.dzuhur, R.string.ashar, R.string.maghrib, R.string.isya)

/** "2h 10m" / "45m". */
internal fun countdown(c: Context, minutes: Int) =
    if (minutes >= 60) c.getString(R.string.countdown_hm, minutes / 60, minutes % 60) else c.getString(R.string.countdown_m, minutes)

/** Everything the home screen shows, worked out off the main thread. */
private class HomeData(
    val place: String, val dates: String, val times: List<LocalTime>, val focus: Int, val running: Boolean, val minutes: Int,
    val fast: Pair<Boolean, LocalDateTime>?, val ramadanLine: String?, val verse: Triple<Int, Int, Quran.Verse?>,
)

/** First day of the Ramadan this Hijri year (or the next one, once it has passed), under the user's day offset. */
internal fun nextRamadanStart(date: LocalDate, offset: Int): Pair<LocalDate, Int> {
    val h = Hijri.date(date, offset)
    val year = h.get(ChronoField.YEAR).let { if (h.get(ChronoField.MONTH_OF_YEAR) > 9) it + 1 else it }
    val first = HijrahDate.of(year, 9, 1)
    return LocalDate.from(first).minusDays(offset.toLong()) to first.lengthOfMonth()
}

private fun load(c: Context): HomeData? {
    val now = LocalDateTime.now()
    val date = now.toLocalDate()
    val day = Shalat.day(c, date) ?: return null
    val tomorrow = Shalat.day(c, date.plusDays(1))
    val times = Shalat.times(day)
    val tomorrowSubuh = tomorrow?.let { Shalat.times(it)[0] } ?: times[0]
    val time = now.toLocalTime()
    val (next, toNext) = Shalat.next(times, tomorrowSubuh, time)
    val current = Shalat.current(times, LocalTime.parse(day.getString("terbit")), tomorrowSubuh, time)
    val offset = Hijri.offset(c)
    val fast = Hijri.fasting(
        now, Shalat.imsak(day), times[3], tomorrow?.let(Shalat::imsak) ?: Shalat.imsak(day),
        Hijri.isRamadan(date, offset), Hijri.isRamadan(date.plusDays(1), offset),
    )
    val h = Hijri.date(date, offset)
    val (start, _) = nextRamadanStart(date, offset)
    val ramadan = when {
        h.get(ChronoField.MONTH_OF_YEAR) == 9 -> c.getString(R.string.home_ramadan_day, h.get(ChronoField.DAY_OF_MONTH))
        h.get(ChronoField.MONTH_OF_YEAR) == 8 -> c.getString(R.string.home_ramadan_in, ChronoUnit.DAYS.between(date, start).toInt())
        else -> null
    }
    val (s, a) = Quran.current(c)
    return HomeData(
        Shalat.location(c).second,
        date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)) + " · " + Hijri.format(c, date),
        times, current?.first ?: next, current != null, if (current != null) Shalat.minutesUntil(time, current.second) else toNext,
        fast, ramadan, Triple(s, a, runCatching { Quran.verse(c, s, a) }.getOrNull()),
    )
}

@Composable
fun HomeScreen(onVerse: (Int, Int) -> Unit, onImsakiyah: () -> Unit) {
    val context = LocalContext.current
    var data by remember { mutableStateOf<HomeData?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    // Refresh now and then on every minute change, so the countdowns stay in step with the clock.
    LaunchedEffect(retry) {
        while (true) {
            val d = withContext(Dispatchers.IO) { runCatching { load(context) }.getOrNull() }
            if (d != null) data = d
            failed = d == null && data == null
            delay(60_000L - System.currentTimeMillis() % 60_000L + 500)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(data?.place ?: stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
                data?.let { Text(it.dates, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            TextButton(onClick = { context.startActivity(Intent(context, MainActivity::class.java)) }) { Text(stringResource(R.string.home_settings)) }
        }
        val d = data
        if (d == null) {
            if (failed) {
                Text(stringResource(R.string.home_offline), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { failed = false; retry++ }) { Text(stringResource(R.string.retry)) }
            }
            return@Column
        }
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(Modifier.padding(20.dp)) {
                Text(stringResource(if (d.running) R.string.now else R.string.next), color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(stringResource(PRAYER_NAMES[d.focus]) + " · " + "%02d:%02d".format(d.times[d.focus].hour, d.times[d.focus].minute),
                    style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                val left = countdown(context, d.minutes)
                Text(stringResource(if (d.running) R.string.time_left else R.string.time_in, left), color = MaterialTheme.colorScheme.onPrimaryContainer)
                d.fast?.let { (imsak, at) ->
                    val mins = Shalat.minutesUntil(LocalTime.now(), at.toLocalTime())
                    Text(stringResource(if (imsak) R.string.ramadan_imsak else R.string.ramadan_iftar, "%02d:%02d".format(at.hour, at.minute), countdown(context, mins)),
                        Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(vertical = 14.dp, horizontal = 8.dp)) {
                d.times.forEachIndexed { i, t ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        val on = i == d.focus
                        Text(stringResource(PRAYER_NAMES[i]), fontSize = 12.sp, color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("%02d:%02d".format(t.hour, t.minute), style = MaterialTheme.typography.titleMedium, color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        d.ramadanLine?.let {
            Card(Modifier.fillMaxWidth().clickable(onClick = onImsakiyah), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(it, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.home_imsakiyah) + " ›", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        val (s, a, verse) = d.verse
        val info = Surahs.all(context)[s - 1]
        Card(Modifier.fillMaxWidth().clickable { onVerse(s, a) }) {
            Column(Modifier.padding(20.dp)) {
                Text(stringResource(R.string.home_verse), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${info.latin} · QS $s:$a", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
                if (verse != null) {
                    Text(verse.words.joinToString(" ") { it.first }, Modifier.fillMaxWidth(), fontSize = 26.sp, lineHeight = 46.sp, textAlign = TextAlign.Start)
                    Text(verse.words.joinToString(" ") { it.second }, Modifier.padding(top = 8.dp), fontSize = 13.sp, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(verse.translation, Modifier.padding(top = 6.dp), fontSize = 15.sp)
                } else {
                    Text(stringResource(R.string.quran_offline), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
