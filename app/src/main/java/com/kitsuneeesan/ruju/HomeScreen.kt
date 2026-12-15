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
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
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
    val streak: Int, val streakDoneToday: Boolean, val bestStreak: Int,
    /** How far through the running prayer time we are (0..1), or null between prayers. */
    val progress: Float?,
    /** The next (or running) annual Islamic day. */
    val nextDay: IslamicDays.Occ?,
    /** Fasts still to make up, and whether anything is recorded yet (the tile says what to do first if not). */
    val puasaRemaining: Int, val puasaStarted: Boolean,
    /** The Ramadan whose recap is waiting, and the days to the next Ramadan while fasts are still owed and it is close. */
    val recapYear: Int?, val beforeDays: Int?,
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
    val puasa = Puasa.load(c)
    return HomeData(
        Shalat.location(c).second,
        date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)) + " · " + Hijri.format(c, date),
        times, current?.first ?: next, current != null, if (current != null) Shalat.minutesUntil(time, current.second) else toNext,
        fast, ramadan, Triple(s, a, runCatching { Quran.verse(c, s, a) }.getOrNull()),
        Streak.current(c), Streak.doneToday(c), Streak.best(c),
        if (current != null) {
            val elapsed = Shalat.minutesUntil(times[current.first], time).let { if (it > 12 * 60) 0 else it }
            val left = Shalat.minutesUntil(time, current.second)
            (elapsed.toFloat() / (elapsed + left).coerceAtLeast(1)).coerceIn(0f, 1f)
        } else null,
        IslamicDays.upcoming(date, offset, 400).firstOrNull(),
        puasa.balance.remaining, puasa.periods.isNotEmpty() || puasa.owed.isNotEmpty() || puasa.done.isNotEmpty(),
        Puasa.pendingRecap(date, puasa.periods)?.year,
        Puasa.daysUntilRamadan(date, puasa.periods, offset).takeIf { Puasa.beforeCard(it, puasa.balance.remaining) },
    )
}

@Composable
fun HomeScreen(onVerse: (Int, Int) -> Unit, onImsakiyah: () -> Unit, onQibla: () -> Unit, onIslamicDays: () -> Unit, onPuasa: (recap: Boolean) -> Unit) {
    val context = LocalContext.current
    var data by remember { mutableStateOf<HomeData?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    // Back from Settings (place, translation) or from another app: load again rather than wait for the next minute.
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { resumed++; onPauseOrDispose {} }
    // Refresh now and then on every minute change, so the countdowns stay in step with the clock.
    LaunchedEffect(retry, resumed) {
        while (true) {
            val d = withContext(Dispatchers.IO) { runCatching { load(context) }.getOrNull() }
            if (d != null) data = d
            failed = d == null && data == null
            delay(60_000L - System.currentTimeMillis() % 60_000L + 500)
        }
    }
    val c = MaterialTheme.colorScheme
    // The prayer checklist lives in prefs; read it here so a tap updates the row, the hero and the streak at once.
    var prayed by remember { mutableIntStateOf(PrayerLog.mask(context)) }
    // A prayer may have been ticked from its notification in the meantime.
    LifecycleResumeEffect(Unit) { prayed = PrayerLog.mask(context); onPauseOrDispose {} }
    val prayerStreak = remember(prayed) { PrayerLog.streak(context) }
    val prayerBest = remember(prayed) { PrayerLog.best(context) }
    fun tick(i: Int) { prayed = PrayerLog.toggle(context, i); Reminder.changed(context, i) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_pin), null, Modifier.size(20.dp), tint = c.primary)
                    Text(data?.place ?: stringResource(R.string.app_name), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.headlineMedium)
                }
                data?.let { Text(it.dates, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant) }
            }
            IconButton(onClick = { context.startActivity(Intent(context, MainActivity::class.java)) }) {
                Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.home_settings), tint = c.onSurfaceVariant)
            }
        }
        val d = data
        if (d == null) {
            if (failed) {
                Text(stringResource(R.string.home_offline), color = c.onSurfaceVariant)
                Button(onClick = { failed = false; retry++ }) { Text(stringResource(R.string.retry)) }
            }
            return@Column
        }
        // The hero: what is happening now / next, with the prayer's own icon faint in the corner.
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = c.primaryContainer)) {
            Box {
                Icon(painterResource(PRAYER_ICONS[d.focus]), null, Modifier.align(Alignment.TopEnd).padding(14.dp).size(76.dp), tint = c.onPrimaryContainer.copy(alpha = 0.15f))
                Column(Modifier.padding(24.dp)) {
                    Text(stringResource(if (d.running) R.string.now else R.string.next).uppercase(), style = MaterialTheme.typography.labelLarge, color = c.onPrimaryContainer.copy(alpha = 0.7f))
                    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
                        Text(stringResource(PRAYER_NAMES[d.focus]), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold, color = c.onPrimaryContainer)
                        Text("%02d:%02d".format(d.times[d.focus].hour, d.times[d.focus].minute), Modifier.padding(start = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleLarge, color = c.onPrimaryContainer)
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(if (d.running) R.string.time_left else R.string.time_in, countdown(context, d.minutes)), Modifier.weight(1f), color = c.onPrimaryContainer)
                        // A small "prayed" toggle for the running prayer, level with the countdown.
                        if (d.running && d.times[d.focus] <= LocalTime.now()) {
                            val small = Modifier.height(34.dp)
                            val pad = PaddingValues(horizontal = 14.dp)
                            if (PrayerLog.has(prayed, d.focus)) FilledTonalButton({ tick(d.focus) }, small, contentPadding = pad) {
                                Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp))
                                Text(stringResource(R.string.prayed), Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelLarge)
                            } else Button({ tick(d.focus) }, small, contentPadding = pad) { Text(stringResource(R.string.mark_prayed), style = MaterialTheme.typography.labelLarge) }
                        }
                    }
                    d.progress?.let {
                        LinearProgressIndicator({ it }, Modifier.fillMaxWidth().padding(top = 16.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = c.primary, trackColor = c.onPrimaryContainer.copy(alpha = 0.15f), drawStopIndicator = {})
                    }
                    d.fast?.let { (imsak, at) ->
                        val mins = Shalat.minutesUntil(LocalTime.now(), at.toLocalTime())
                        Text(stringResource(if (imsak) R.string.ramadan_imsak else R.string.ramadan_iftar, "%02d:%02d".format(at.hour, at.minute), countdown(context, mins)),
                            Modifier.padding(top = 14.dp), style = MaterialTheme.typography.titleMedium, color = c.onPrimaryContainer)
                    }
                }
            }
        }
        // The five times, flat: the focused one in a pill, the ones already past dimmed.
        Row(Modifier.fillMaxWidth()) {
            d.times.forEachIndexed { i, t ->
                val on = i == d.focus
                val ticked = PrayerLog.has(prayed, i)
                val past = i < d.focus && !ticked
                // A prayer can be ticked once its time has begun (earlier ones too, to fill a day in afterwards).
                val open = d.times[i] <= LocalTime.now()
                Column(
                    Modifier.weight(1f).padding(horizontal = 2.dp).clip(RoundedCornerShape(20.dp)).background(if (on) c.primary else Color.Transparent)
                        .clickable(enabled = open) { tick(i) }.padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val tint = if (on) c.onPrimary else if (past) c.onSurfaceVariant.copy(alpha = 0.5f) else c.onSurfaceVariant
                    Icon(painterResource(PRAYER_ICONS[i]), null, Modifier.size(22.dp), tint = tint)
                    Text(stringResource(PRAYER_NAMES[i]), Modifier.padding(top = 4.dp), fontSize = 12.sp, color = tint)
                    Text("%02d:%02d".format(t.hour, t.minute), style = MaterialTheme.typography.titleSmall, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        color = if (on) c.onPrimary else if (past) c.onSurface.copy(alpha = 0.5f) else c.onSurface)
                    // The checkbox: filled when prayed, an outline once the time has begun, nothing before that.
                    val ring = if (on) c.onPrimary else c.outline
                    Box(
                        Modifier.padding(top = 8.dp).size(18.dp).clip(CircleShape).then(when {
                            ticked -> Modifier.background(if (on) c.onPrimary else c.tertiary)
                            open -> Modifier.border(1.5.dp, ring.copy(alpha = 0.7f), CircleShape)
                            else -> Modifier
                        }),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (ticked) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(12.dp), tint = if (on) c.primary else c.onTertiary)
                    }
                }
            }
        }
        // The review of a Ramadan that is over, and the reminder before the next one while fasts are still to make up.
        d.recapYear?.let { y ->
            Tile(Modifier.fillMaxWidth(), { onPuasa(true) }, c.tertiaryContainer) {
                Text(stringResource(R.string.puasa_recap_card, y), style = MaterialTheme.typography.titleMedium, color = c.onTertiaryContainer)
                Text(stringResource(R.string.puasa_recap_card_hint) + " ›", style = MaterialTheme.typography.bodySmall, color = c.onTertiaryContainer)
            }
        }
        d.beforeDays?.let { days ->
            Tile(Modifier.fillMaxWidth(), { onPuasa(false) }, c.secondaryContainer) {
                Text(stringResource(R.string.puasa_before_card, days, d.puasaRemaining), style = MaterialTheme.typography.bodyMedium, color = c.onSecondaryContainer)
            }
        }
        // Imsakiyah (in Sha'ban and Ramadan) and the fasting record, side by side; the record alone otherwise.
        val puasaTile: @Composable (Modifier) -> Unit = { m ->
            Tile(m, { onPuasa(false) }, c.surfaceContainer) {
                Text(stringResource(R.string.puasa_title), style = MaterialTheme.typography.titleMedium)
                Text(when { d.puasaRemaining > 0 -> pluralStringResource(R.plurals.puasa_tile_remaining, d.puasaRemaining, d.puasaRemaining); d.puasaStarted -> stringResource(R.string.puasa_tile_clear); else -> stringResource(R.string.puasa_tile_start) } + " ›",
                    style = MaterialTheme.typography.bodySmall, color = c.primary)
            }
        }
        val ramadan = d.ramadanLine
        if (ramadan != null) Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(Modifier.weight(1f).fillMaxHeight(), onImsakiyah, c.secondaryContainer) {
                Text(ramadan, style = MaterialTheme.typography.titleMedium, color = c.onSecondaryContainer)
                Text(stringResource(R.string.home_imsakiyah) + " ›", style = MaterialTheme.typography.bodySmall, color = c.primary)
            }
            puasaTile(Modifier.weight(1f).fillMaxHeight())
        } else puasaTile(Modifier.fillMaxWidth())
        // Two quiet tiles side by side: Qibla and the streak.
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(Modifier.weight(1f).fillMaxHeight(), onQibla) {
                Icon(painterResource(R.drawable.ic_compass), null, Modifier.size(28.dp), tint = c.primary)
                Text(stringResource(R.string.qibla_title), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.qibla_tile_hint) + " ›", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
            Tile(Modifier.weight(1f).fillMaxHeight(), null, if (prayed == PrayerLog.ALL) c.tertiaryContainer else c.surfaceContainerHigh) {
                Icon(painterResource(R.drawable.ic_flame), null, Modifier.size(28.dp), tint = if (prayerStreak > 0) c.tertiary else c.onSurfaceVariant)
                Text(if (prayerStreak == 0) stringResource(R.string.streak_none) else pluralStringResource(R.plurals.prayer_streak_days, prayerStreak, prayerStreak), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
                Text(if (prayed == PrayerLog.ALL) stringResource(R.string.prayed_all) else stringResource(R.string.prayed_today, PrayerLog.count(prayed)), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                if (d.streak > 0) Text(stringResource(R.string.streak_learning, d.streak), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                if (prayerBest > prayerStreak) Text(stringResource(R.string.streak_best, prayerBest), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
        }
        d.nextDay?.let { o ->
            val today = LocalDate.now()
            val running = !today.isBefore(o.start)
            Tile(Modifier.fillMaxWidth(), onIslamicDays, if (running) c.tertiaryContainer else c.surfaceContainerHigh) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_lantern), null, Modifier.size(28.dp), tint = if (running) c.tertiary else c.primary)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(stringResource(if (running) R.string.islamic_card_now else R.string.islamic_card_next, o.day.title.text), style = MaterialTheme.typography.titleMedium)
                        Text(hijriSpan(o.day) + " · " + relativeDays(today, o), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                    }
                    Text("›", fontSize = 28.sp, color = c.primary)
                }
            }
        }
        val (s, a, verse) = d.verse
        val info = Surahs.all(context)[s - 1]
        Text(stringResource(R.string.home_verse).uppercase(), Modifier.padding(start = 4.dp).offset(y = 8.dp), style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
        Tile(Modifier.fillMaxWidth(), { onVerse(s, a) }, c.surfaceContainerHigh, padding = 24.dp) {
            if (verse != null) {
                Text(verse.words.joinToString(" ") { it.first }, Modifier.fillMaxWidth(), fontSize = 28.sp, lineHeight = 50.sp, textAlign = TextAlign.End)
                Text(verse.words.joinToString(" ") { it.second }, Modifier.padding(top = 10.dp), fontSize = 13.sp, fontStyle = FontStyle.Italic, color = c.onSurfaceVariant)
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = c.outlineVariant)
                Text(verse.translation, fontSize = 15.sp)
            } else {
                Text(stringResource(R.string.quran_offline), color = c.onSurfaceVariant)
            }
            Text("${info.latin} · $s:$a ›", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelLarge, color = c.primary)
        }
    }
}

/** A plain tonal surface: the one container the home screen uses for everything below the hero. */
@Composable
internal fun Tile(modifier: Modifier, onClick: (() -> Unit)?, color: Color = MaterialTheme.colorScheme.surfaceContainerHigh, padding: androidx.compose.ui.unit.Dp = 18.dp, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(modifier.clip(shape).background(color).let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(padding), content = content)
}

internal val PRAYER_ICONS = intArrayOf(R.drawable.ic_subuh, R.drawable.ic_dzuhur, R.drawable.ic_ashar, R.drawable.ic_maghrib, R.drawable.ic_isya)

