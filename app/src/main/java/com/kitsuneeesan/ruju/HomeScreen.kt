package com.kitsuneeesan.ruju

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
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
    val place: String, val gregorianDate: String, val hijriDate: String, val hijriDay: Int, val times: List<LocalTime>, val sunrise: LocalTime, val focus: Int, val running: Boolean, val minutes: Int,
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
        date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)), Hijri.format(c, date), h.get(ChronoField.DAY_OF_MONTH),
        times, LocalTime.parse(day.getString("terbit")), current?.first ?: next, current != null, if (current != null) Shalat.minutesUntil(time, current.second) else toNext,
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
    var showTargetDialog by remember { mutableStateOf(false) }
    // A prayer may have been ticked from its notification in the meantime.
    LifecycleResumeEffect(Unit) { prayed = PrayerLog.mask(context); onPauseOrDispose {} }
    val prayerStreak = remember(prayed) { PrayerLog.streak(context) }
    val prayerBest = remember(prayed) { PrayerLog.best(context) }
    fun tick(i: Int) { prayed = PrayerLog.toggle(context, i); Reminder.changed(context, i) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp).padding(bottom = LocalDockPadding.current), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Box {
                var menuOpen by remember { mutableStateOf(false) }
                IconButton(onClick = { menuOpen = true }) {
                    Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.more_options), tint = c.onSurfaceVariant)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.home_settings)) },
                        onClick = { menuOpen = false; context.startActivity(Intent(context, MainActivity::class.java)) },
                    )
                }
            }
            Image(
                painterResource(R.drawable.ruju_calligraphy), stringResource(R.string.app_name),
                Modifier.size(width = 62.dp, height = 30.dp), colorFilter = ColorFilter.tint(c.onSurface),
            )
        }
        val d = data
        if (d == null) {
            if (failed) {
                Text(stringResource(R.string.home_offline), color = c.onSurfaceVariant)
                Button(onClick = { failed = false; retry++ }) { Text(stringResource(R.string.retry)) }
            }
            return@Column
        }
        // The mockup's order: date, the next prayer, the sun's path drawing itself, the five times, the shortcuts, the verse.
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 2.dp).rise(0), verticalAlignment = Alignment.CenterVertically) {
                MoonPhaseIcon(d.hijriDay)
                Column(Modifier.padding(start = 10.dp)) {
                    Text(d.gregorianDate, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                    Text(d.hijriDate, Modifier.padding(top = 1.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.rise(100), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(if (d.running) R.string.now else R.string.next).uppercase(), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                Text(stringResource(PRAYER_NAMES[d.focus]), Modifier.padding(top = 2.dp), fontSize = 44.sp, lineHeight = 50.sp,
                    fontWeight = FontWeight.Light, color = c.onSurface)
                Text(stringResource(if (d.running) R.string.time_left else R.string.time_in, countdown(context, d.minutes)) + " · %02d:%02d".format(d.times[d.focus].hour, d.times[d.focus].minute), color = c.onSurfaceVariant)
                }
                SunArc(d.times, d.sunrise, d.focus, Modifier.fillMaxWidth().height(156.dp).padding(top = 4.dp))
            }
            // The five times, flat: the focused one in a pill, the ones already past dimmed.
            Row(Modifier.fillMaxWidth().rise(250)) {
                d.times.forEachIndexed { i, t ->
                    val on = i == d.focus
                    val ticked = PrayerLog.has(prayed, i)
                    val past = i < d.focus && !ticked
                    // A prayer can be ticked once its time has begun (earlier ones too, to fill a day in afterwards).
                    val open = d.times[i] <= LocalTime.now()
                    val pill = RoundedCornerShape(14.dp)
                    Column(
                        Modifier.weight(1f).padding(horizontal = 2.dp).clip(pill)
                            .then(if (on) Modifier.background(c.secondary.copy(alpha = .08f)).border(1.dp, c.secondary.copy(alpha = .22f), pill) else Modifier)
                            .clickable(enabled = open) { tick(i) }.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val tint = if (on) c.secondary else if (past) c.onSurfaceVariant.copy(alpha = 0.5f) else c.onSurfaceVariant
                        Text(stringResource(PRAYER_NAMES[i]), Modifier.padding(top = 4.dp), fontSize = 11.sp, color = tint)
                        Text("%02d:%02d".format(t.hour, t.minute), style = MaterialTheme.typography.titleSmall, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                            color = if (on) c.onSurface else if (past) c.onSurface.copy(alpha = 0.5f) else c.onSurface)
                        // The check: an accent ring with a tick once prayed, a quiet ring otherwise (fainter before its time).
                        val ring = if (ticked) c.primary else c.onSurfaceVariant.copy(alpha = if (open) .45f else .22f)
                        androidx.compose.foundation.Canvas(Modifier.padding(top = 6.dp).size(14.dp)) {
                            val w = 1.5.dp.toPx(); val u = size.width / 14f
                            drawCircle(ring, 6 * u, style = Stroke(w))
                            if (ticked) drawPath(Path().apply { moveTo(4.2f * u, 7.2f * u); lineTo(6.1f * u, 9f * u); lineTo(9.8f * u, 5.2f * u) }, ring,
                                style = Stroke(w, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().rise(350), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShortcutTile(R.drawable.ic_compass, stringResource(R.string.qibla_title), onQibla, Modifier.weight(1f))
                ShortcutTile(R.drawable.ic_moon, stringResource(R.string.puasa_title) + if (d.puasaRemaining > 0) " · ${d.puasaRemaining}" else "", { onPuasa(false) }, Modifier.weight(1f))
                ShortcutTile(R.drawable.ic_quran, stringResource(R.string.baca_quick), { showTargetDialog = true }, Modifier.weight(1f))
                ShortcutTile(R.drawable.ic_calendar, stringResource(R.string.islamic_title), onIslamicDays, Modifier.weight(1f))
            }
            val (s, a, verse) = d.verse
            val info = Surahs.all(context)[s - 1]
            Tile(Modifier.fillMaxWidth().rise(450), { onVerse(s, a) }, padding = 0.dp) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.home_verse).uppercase(), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                        Text("${info.latin} · $a", style = MaterialTheme.typography.labelSmall, letterSpacing = 0.sp, color = c.onSurfaceVariant)
                    }
                    if (verse != null) {
                        Text(verse.words.joinToString(" ") { it.first }, Modifier.fillMaxWidth().padding(top = 10.dp), fontSize = 21.sp, lineHeight = 38.sp, textAlign = TextAlign.End)
                        Text(verse.translation, Modifier.padding(top = 6.dp), fontSize = 12.sp, lineHeight = 18.sp, color = c.onSurfaceVariant)
                    } else {
                        Text(stringResource(R.string.quran_offline), Modifier.padding(top = 10.dp), color = c.onSurfaceVariant)
                    }
                }
            }
            // Below the mockup's screen: Ramadan, the fasting record's cards, the streak, the reading target and the next Islamic day.
            Column(Modifier.rise(550), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            d.fast?.let { (imsak, at) ->
                val mins = Shalat.minutesUntil(LocalTime.now(), at.toLocalTime())
                Tile(Modifier.fillMaxWidth(), null, c.surfaceContainer) {
                    Text(stringResource(if (imsak) R.string.ramadan_imsak else R.string.ramadan_iftar,
                        "%02d:%02d".format(at.hour, at.minute), countdown(context, mins)), style = MaterialTheme.typography.bodyMedium)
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
            d.ramadanLine?.let { ramadan ->
                Tile(Modifier.fillMaxWidth(), onImsakiyah, c.secondaryContainer) {
                    Text(ramadan, style = MaterialTheme.typography.titleMedium, color = c.onSecondaryContainer)
                    Text(stringResource(R.string.home_imsakiyah) + " ›", style = MaterialTheme.typography.bodySmall, color = c.primary)
                }
            }
            Tile(Modifier.fillMaxWidth(), null, if (prayed == PrayerLog.ALL) c.tertiaryContainer else c.surfaceContainerHigh) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_flame), null, Modifier.size(28.dp), tint = if (prayerStreak > 0) c.tertiary else c.onSurfaceVariant)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(if (prayerStreak == 0) stringResource(R.string.streak_none) else pluralStringResource(R.plurals.prayer_streak_days, prayerStreak, prayerStreak), style = MaterialTheme.typography.titleMedium)
                        Text(listOfNotNull(
                            if (prayed == PrayerLog.ALL) stringResource(R.string.prayed_all) else stringResource(R.string.prayed_today, PrayerLog.count(prayed)),
                            if (d.streak > 0) stringResource(R.string.streak_learning, d.streak) else null,
                            if (prayerBest > prayerStreak) stringResource(R.string.streak_best, prayerBest) else null,
                        ).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                    }
                }
            }
            // Reading target tile
            BacaQuranTile(Modifier.fillMaxWidth(), showTargetDialog) { showTargetDialog = it }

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
            }
        }
    }
}

/**
 * The day's sun path from Fajr (left) to Isha (right) over a thin horizon. As the screen opens the part already
 * travelled draws itself (2 s, after 0.3 s), then the sun pops in (0.6 s at 2.1 s) and its halo starts to breathe
 * (4 s). Past prayers are light dots, later ones quiet, the next one an accent ring; sunrise is a small dot.
 */
@Composable
private fun SunArc(times: List<LocalTime>, sunrise: LocalTime, focus: Int, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val line = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val still = reduceMotion()
    val startSeconds = times.first().toSecondOfDay()
    val spanSeconds = (times.last().toSecondOfDay() - startSeconds).coerceAtLeast(1)
    fun progressAt(time: LocalTime) = ((time.toSecondOfDay() - startSeconds).toFloat() / spanSeconds).coerceIn(0f, 1f)
    val markers = remember(times, sunrise) { (times.mapIndexed { i, time -> time to i } + (sunrise to -1)).sortedBy { it.first } }
    val motion = remember(times.first(), times.last()) { Animatable(progressAt(LocalTime.now())) }
    val draw = remember { Animatable(if (still) 1f else 0f) }
    val pop = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) { delay(300); draw.animateTo(1f, tween(2000, easing = CubicBezierEasing(.4f, 0f, .2f, 1f))) } }
    LaunchedEffect(Unit) { if (!still) { delay(2100); pop.animateTo(1f, tween(600, easing = CubicBezierEasing(.3f, 1.6f, .5f, 1f))) } }
    val halo = if (still) null else rememberInfiniteTransition(label = "sun-halo").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "halo",
    )
    // The sun keeps moving with the clock while the screen is open.
    LaunchedEffect(motion) {
        while (true) {
            val next = progressAt(LocalTime.now().plusSeconds(1))
            if (!still && next > motion.value) motion.animateTo(next, tween(1000, easing = LinearEasing))
            else { motion.snapTo(progressAt(LocalTime.now())); delay(1000) }
        }
    }
    androidx.compose.foundation.Canvas(modifier.clearAndSetSemantics {}) {
        if (times.size < 2) return@Canvas
        val left = 8.dp.toPx(); val right = size.width - 8.dp.toPx()
        val base = size.height - 8.dp.toPx(); val top = 8.dp.toPx()
        fun point(f: Float): androidx.compose.ui.geometry.Offset {
            val angle = Math.PI * (1.0 - f)
            val x = (left + right) / 2f + (right - left) / 2f * kotlin.math.cos(angle).toFloat()
            val y = base - (base - top) * kotlin.math.sin(angle).toFloat()
            return androidx.compose.ui.geometry.Offset(x, y)
        }
        fun arc(from: Float, to: Float) = Path().apply {
            val p0 = point(from); moveTo(p0.x, p0.y)
            val n = ((to - from) * 64).toInt().coerceAtLeast(1)
            for (i in 1..n) { val p = point(from + (to - from) * i / n); lineTo(p.x, p.y) }
        }
        val f = motion.value
        drawLine(line.copy(alpha = .08f), androidx.compose.ui.geometry.Offset(0f, base), androidx.compose.ui.geometry.Offset(size.width, base), 1.dp.toPx())
        drawPath(arc(f, 1f), line.copy(alpha = .22f), style = Stroke(1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx()))))
        if (draw.value > 0f && f > 0f) drawPath(arc(0f, f * draw.value), accent.copy(alpha = .9f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
        markers.forEach { (time, prayer) ->
            val at = progressAt(time)
            val p = point(at)
            when {
                prayer == focus -> drawCircle(accent, 3.dp.toPx(), p, style = Stroke(1.5.dp.toPx()))
                prayer < 0 -> drawCircle(muted.copy(alpha = .45f), 2.dp.toPx(), p)
                else -> drawCircle(if (at <= f) muted else muted.copy(alpha = .45f), 2.5.dp.toPx(), p)
            }
        }
        val sun = point(f)
        val h = halo?.value ?: 0f
        drawCircle(accent.copy(alpha = (.12f - .08f * h) * pop.value.coerceIn(0f, 1f)), 14.dp.toPx() * (1f + .5f * h) * pop.value, sun)
        drawCircle(accent.copy(alpha = pop.value.coerceIn(0f, 1f)), 6.dp.toPx() * pop.value, sun)
    }
}

/** Quiet outlined surface shared by the home screen tiles. */
@Composable
internal fun Tile(modifier: Modifier, onClick: (() -> Unit)?, color: Color = MaterialTheme.colorScheme.surfaceContainerHigh, padding: androidx.compose.ui.unit.Dp = 18.dp, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.clip(shape).background(color.copy(alpha = .72f)).border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .75f), shape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(padding), content = content)
}

/** The moon as it looks on Hijri [day]: a thin crescent on the 1st, full on the 14th–15th, waning after; not astronomy. */
@Composable
private fun MoonPhaseIcon(day: Int) {
    val c = MaterialTheme.colorScheme
    val disc = if (androidx.compose.foundation.isSystemInDarkTheme()) Color(0xFF1B2236) else c.surfaceVariant
    androidx.compose.foundation.Canvas(Modifier.size(22.dp).clearAndSetSemantics {}) {
        val r = 9.dp.toPx(); val cx = size.width / 2f; val cy = size.height / 2f
        drawCircle(disc, r)
        val p = moonPhase(day)
        val k = kotlin.math.cos(2 * Math.PI * p).toFloat()  // 1 when new, -1 when full
        val rx = r * kotlin.math.abs(k)
        val waxing = p < .5f
        val lit = Path().apply {
            moveTo(cx, cy - r)
            arcTo(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r), -90f, if (waxing) 180f else -180f, false)
            // Back up along the terminator: it bulges away from the lit limb while a crescent, towards it once gibbous.
            val bulgeLeft = (waxing && k < 0) || (!waxing && k > 0)
            arcTo(androidx.compose.ui.geometry.Rect(cx - rx, cy - r, cx + rx, cy + r), 90f, if (bulgeLeft) 180f else -180f, false)
            close()
        }
        drawPath(lit, c.secondary)
    }
}

/** How far through the lunar month Hijri [day] is: 0 new, 0.5 full, towards 1 new again. */
internal fun moonPhase(day: Int) = ((day.coerceIn(1, 30) - 1) + .5f) / 29.53f

@Composable
private fun ShortcutTile(icon: Int, label: String, onClick: () -> Unit, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.height(76.dp).clip(shape).background(c.surfaceVariant.copy(alpha = .48f))
        .border(1.dp, c.outline.copy(alpha = .5f), shape).clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(painterResource(icon), null, Modifier.size(21.dp), tint = c.onSurfaceVariant)
        Text(label, fontSize = 11.sp, color = c.onSurfaceVariant, maxLines = 1, textAlign = TextAlign.Center)
    }
}

