package com.kitsuneeesan.ruju

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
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
    val place: String, val gregorianDate: String, val hijriDate: String, val hijriDay: Int, val hijriBase: LocalDate,
    val times: List<LocalTime>, val sunrise: LocalTime, val focus: Int, val running: Boolean, val minutes: Int,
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
    val sunrise = LocalTime.parse(day.getString("terbit"))
    val tomorrowSubuh = tomorrow?.let { Shalat.times(it)[0] } ?: times[0]
    val time = now.toLocalTime()
    val (next, toNext) = Shalat.next(times, tomorrowSubuh, time)
    val current = Shalat.current(times, sunrise, tomorrowSubuh, time)
    val offset = Hijri.offset(c)
    val fast = Hijri.fasting(
        now, Shalat.imsak(day), times[3], tomorrow?.let(Shalat::imsak) ?: Shalat.imsak(day),
        Hijri.isRamadan(date, offset), Hijri.isRamadan(date.plusDays(1), offset),
    )
    // Hijri calendar turns at Maghrib on the Home screen.
    val hijriBase = Hijri.effectiveDate(now, times[3])
    val h = Hijri.date(hijriBase, offset)
    val (start, _) = nextRamadanStart(hijriBase, offset)
    val ramadan = when {
        h.get(ChronoField.MONTH_OF_YEAR) == 9 -> c.getString(R.string.home_ramadan_day, h.get(ChronoField.DAY_OF_MONTH))
        h.get(ChronoField.MONTH_OF_YEAR) == 8 -> c.getString(R.string.home_ramadan_in, ChronoUnit.DAYS.between(hijriBase, start).toInt())
        else -> null
    }
    val (s, a) = Quran.current(c)
    val puasa = Puasa.load(c)
    return HomeData(
        Shalat.location(c).second,
        date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)), Hijri.format(c, hijriBase), h.get(ChronoField.DAY_OF_MONTH), hijriBase,
        times, sunrise, current?.first ?: next, current != null, if (current != null) Shalat.minutesUntil(time, current.second) else toNext,
        fast, ramadan, Triple(s, a, runCatching { Quran.verse(c, s, a) }.getOrNull()),
        Streak.current(c), Streak.doneToday(c), Streak.best(c),
        if (current != null) {
            val elapsed = Shalat.minutesUntil(times[current.first], time).let { if (it > 12 * 60) 0 else it }
            val left = Shalat.minutesUntil(time, current.second)
            (elapsed.toFloat() / (elapsed + left).coerceAtLeast(1)).coerceIn(0f, 1f)
        } else null,
        IslamicDays.upcoming(hijriBase, offset, 400).firstOrNull(),
        puasa.balance.remaining, puasa.periods.isNotEmpty() || puasa.owed.isNotEmpty() || puasa.done.isNotEmpty(),
        Puasa.pendingRecap(date, puasa.periods)?.year,
        Puasa.daysUntilRamadan(date, puasa.periods, offset).takeIf { Puasa.beforeCard(it, puasa.balance.remaining) },
    )
}

@Composable
fun HomeScreen(onVerse: (Int, Int) -> Unit, onImsakiyah: () -> Unit, onQibla: () -> Unit, onIslamicDays: () -> Unit, onZakat: () -> Unit, onPuasa: (recap: Boolean) -> Unit) {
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
    var bacaTarget by remember { mutableStateOf(BacaQuran.load(context)) }
    var showTargetDialog by remember { mutableStateOf(false) }
    var cardLayout by remember { mutableStateOf(HomeLayout.load(context)) }
    var editingCards by remember { mutableStateOf(false) }
    var selectedCard by remember { mutableStateOf<HomeCard?>(null) }
    BackHandler(enabled = editingCards) { editingCards = false; selectedCard = null }
    // A prayer or reading target may have changed while away.
    LifecycleResumeEffect(Unit) {
        prayed = PrayerLog.mask(context)
        bacaTarget = BacaQuran.load(context)
        onPauseOrDispose {}
    }
    val prayerStreak = remember(prayed) { PrayerLog.streak(context) }
    val prayerBest = remember(prayed) { PrayerLog.best(context) }
    fun tick(i: Int) { prayed = PrayerLog.toggle(context, i); Reminder.changed(context, i) }
    fun openSettings() = context.startActivity(Intent(context, MainActivity::class.java))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp).padding(bottom = LocalDockPadding.current), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val d = data
        if (d == null) {
            if (failed) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    IconButton(onClick = ::openSettings) {
                        Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.home_settings), tint = c.onSurfaceVariant)
                    }
                }
                Text(stringResource(R.string.home_offline), color = c.onSurfaceVariant)
                Button(onClick = { failed = false; retry++ }) { Text(stringResource(R.string.retry)) }
            }
            return@Column
        }
        // Merged header: moon phase, Gregorian date, Hijri date + place, and direct settings button.
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 2.dp).rise(0), verticalAlignment = Alignment.CenterVertically) {
                MoonPhaseIcon(d.hijriDay)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(d.gregorianDate, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                    val sub = if (d.place.isNotBlank()) "${d.hijriDate} · ${d.place}" else d.hijriDate
                    Text(sub, Modifier.padding(top = 1.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = ::openSettings) {
                    Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.home_settings), tint = c.onSurfaceVariant)
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.rise(100), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(if (d.running) R.string.now else R.string.next).uppercase(), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                Text(stringResource(PRAYER_NAMES[d.focus]), Modifier.padding(top = 2.dp), fontSize = 44.sp, lineHeight = 50.sp,
                    fontWeight = FontWeight.Light, color = c.onSurface)
                Text(stringResource(if (d.running) R.string.time_left else R.string.time_in, countdown(context, d.minutes)) + " · %02d:%02d".format(d.times[d.focus].hour, d.times[d.focus].minute), color = c.onSurfaceVariant)
                }
                SunArc(d.times, d.sunrise, d.focus, Modifier.fillMaxWidth().height(168.dp).padding(top = 4.dp))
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
                ShortcutTile(R.drawable.ic_zakat, stringResource(R.string.zakat_title), onZakat, Modifier.weight(1f))
            }
            HomeCustomizableSection(
                data = d,
                prayed = prayed,
                prayerStreak = prayerStreak,
                prayerBest = prayerBest,
                bacaTarget = bacaTarget,
                layout = cardLayout,
                editing = editingCards,
                selected = selectedCard,
                onUpdateLayout = { updated -> cardLayout = updated; HomeLayout.save(context, updated) },
                onEnterEdit = { card -> editingCards = true; selectedCard = card },
                onSelect = { card -> selectedCard = card },
                onReset = { cardLayout = HomeLayout.reset(context); selectedCard = null },
                onDone = { editingCards = false; selectedCard = null },
                onVerse = onVerse,
                onImsakiyah = onImsakiyah,
                onIslamicDays = onIslamicDays,
                onPuasa = onPuasa,
                onOpenBacaDialog = { showTargetDialog = true },
            )
            if (showTargetDialog) {
                BacaSetupDialog(
                    current = bacaTarget,
                    onDismiss = { showTargetDialog = false },
                    onSave = { t2 -> BacaQuran.save(context, t2); bacaTarget = BacaQuran.load(context); showTargetDialog = false },
                    onClear = { BacaQuran.clear(context); bacaTarget = null; showTargetDialog = false },
                )
            }
        }
    }
}

private val CARD_HEIGHT_SMALL = 112.dp
private val CARD_HEIGHT_WIDE = 104.dp
/** Maximum card size on the home screen, matching the Verse of the Day card. */
private val CARD_HEIGHT_LARGE = 172.dp

private fun cardHeight(size: CardSize) = when (size) {
    CardSize.SMALL -> CARD_HEIGHT_SMALL
    CardSize.WIDE -> CARD_HEIGHT_WIDE
    CardSize.LARGE -> CARD_HEIGHT_LARGE
}

private fun isCardVisible(card: HomeCard, d: HomeData): Boolean = when (card) {
    HomeCard.VERSE -> true
    HomeCard.RAMADAN_FAST -> d.fast != null
    HomeCard.PUASA_RECAP -> d.recapYear != null
    HomeCard.PUASA_BEFORE -> d.beforeDays != null
    HomeCard.RAMADAN_DAY -> d.ramadanLine != null
    HomeCard.STREAK -> true
    HomeCard.BACA -> true
    HomeCard.ISLAMIC_DAY -> d.nextDay != null
}

@Composable
private fun HomeCustomizableSection(
    data: HomeData,
    prayed: Int,
    prayerStreak: Int,
    prayerBest: Int,
    bacaTarget: BacaTarget?,
    layout: List<HomeCardConfig>,
    editing: Boolean,
    selected: HomeCard?,
    onUpdateLayout: (List<HomeCardConfig>) -> Unit,
    onEnterEdit: (HomeCard) -> Unit,
    onSelect: (HomeCard) -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit,
    onVerse: (Int, Int) -> Unit,
    onImsakiyah: () -> Unit,
    onIslamicDays: () -> Unit,
    onPuasa: (recap: Boolean) -> Unit,
    onOpenBacaDialog: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val visible = remember(layout, data) { layout.filter { isCardVisible(it.card, data) } }
    val rows = remember(visible) { HomeLayout.packRows(visible) }
    val cardBounds = remember { HashMap<HomeCard, Rect>() }
    var draggingCard by remember { mutableStateOf<HomeCard?>(null) }
    var dragStartCenter by remember { mutableStateOf(Offset.Zero) }
    var totalDrag by remember { mutableStateOf(Offset.Zero) }
    var lastSwapMs by remember { mutableLongStateOf(0L) }

    val currentLayout by rememberUpdatedState(layout)
    val currentEditing by rememberUpdatedState(editing)
    val currentOnUpdate by rememberUpdatedState(onUpdateLayout)
    val currentOnEnterEdit by rememberUpdatedState(onEnterEdit)
    val currentOnSelect by rememberUpdatedState(onSelect)

    val resizeThresholdX = with(density) { 56.dp.toPx() }
    val resizeThresholdY = with(density) { 40.dp.toPx() }
    val gapPx = with(density) { 12.dp.roundToPx() }
    val animDuration = if (reduceMotion()) 0 else 180

    Column(Modifier.fillMaxWidth().rise(450), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (editing) {
            Surface(
                Modifier.fillMaxWidth().border(1.dp, c.outline.copy(alpha = .5f), RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                color = c.surfaceContainerHigh,
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.home_edit_title),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.labelMedium,
                            color = c.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(onReset, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                            Text(stringResource(R.string.home_edit_reset), style = MaterialTheme.typography.labelMedium)
                        }
                        TextButton(onDone, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                            Text(stringResource(R.string.home_edit_done), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    selected?.let { sel ->
                        val activeSize = layout.firstOrNull { it.card == sel }?.size ?: sel.defaultSize
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                stringResource(sel.titleRes),
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            CardSize.entries.forEach { option ->
                                val chosen = activeSize == option
                                val pillShape = RoundedCornerShape(10.dp)
                                Box(
                                    Modifier
                                        .clip(pillShape)
                                        .background(if (chosen) c.primary else c.surfaceVariant.copy(alpha = .7f))
                                        .clickable { onUpdateLayout(HomeLayout.resize(layout, sel, option)) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        stringResource(option.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (chosen) c.onPrimary else c.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Layout(
            content = {
                visible.forEach { item ->
                    key(item.card) {
                        val isDragged = draggingCard == item.card
                        val isSelected = editing && selected == item.card
                        val targetHeight by animateDpAsState(cardHeight(item.size), tween(animDuration), label = "card-height-${item.card.id}")
                        val shape = RoundedCornerShape(20.dp)
                        val cardColor = homeCardColor(item.card, data, prayed, bacaTarget, c)
                        val onCardTap = homeCardAction(item.card, data, onVerse, onImsakiyah, onIslamicDays, onPuasa, onOpenBacaDialog)
                        val borderColor = when {
                            isSelected -> c.primary
                            editing -> c.primary.copy(alpha = .35f)
                            else -> c.outline.copy(alpha = .75f)
                        }
                        val borderWidth = if (isSelected) 2.dp else 1.dp

                        fun startDrag(card: HomeCard) {
                            val rect = cardBounds[card] ?: return
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnEnterEdit(card)
                            draggingCard = card
                            dragStartCenter = rect.center
                            totalDrag = Offset.Zero
                            lastSwapMs = 0L
                        }

                        fun stepDrag(card: HomeCard, delta: Offset) {
                            if (draggingCard != card) return
                            totalDrag += delta
                            val pointer = dragStartCenter + totalDrag
                            val target = cardBounds.entries.firstOrNull { (k, rect) -> k != card && rect.contains(pointer) }?.key
                            val now = System.currentTimeMillis()
                            if (target != null && now - lastSwapMs > 180L) {
                                lastSwapMs = now
                                currentOnUpdate(HomeLayout.move(currentLayout, card, target))
                            }
                        }

                        fun endDrag() {
                            draggingCard = null
                            totalDrag = Offset.Zero
                        }

                        Box(
                            Modifier
                                .height(targetHeight)
                                .zIndex(if (isDragged) 10f else if (isSelected) 2f else 0f)
                                .graphicsLayer {
                                    if (isDragged) {
                                        val slotCenter = cardBounds[item.card]?.center ?: dragStartCenter
                                        val offset = (dragStartCenter + totalDrag) - slotCenter
                                        translationX = offset.x
                                        translationY = offset.y
                                        scaleX = 1.03f
                                        scaleY = 1.03f
                                    }
                                }
                                .clip(shape)
                                .background(cardColor.copy(alpha = if (isDragged) .95f else .72f))
                                .border(borderWidth, borderColor, shape)
                                .pointerInput(item.card) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { startDrag(item.card) },
                                        onDragEnd = { endDrag() },
                                        onDragCancel = { endDrag() },
                                    ) { change, dragAmount ->
                                        change.consume()
                                        stepDrag(item.card, dragAmount)
                                    }
                                }
                                .let { mod ->
                                    when {
                                        editing -> mod.clickable { currentOnSelect(item.card) }
                                        onCardTap != null -> mod.clickable(onClick = onCardTap)
                                        else -> mod
                                    }
                                },
                        ) {
                            val pad = if (item.size == CardSize.SMALL) 14.dp else 18.dp
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = pad, vertical = if (item.size == CardSize.SMALL) 12.dp else 14.dp),
                                verticalArrangement = if (item.size == CardSize.LARGE) Arrangement.SpaceBetween else Arrangement.Center,
                            ) {
                                HomeCardBody(
                                    card = item.card,
                                    size = item.size,
                                    data = data,
                                    prayed = prayed,
                                    prayerStreak = prayerStreak,
                                    prayerBest = prayerBest,
                                    bacaTarget = bacaTarget,
                                )
                            }

                            if (editing) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(c.surface.copy(alpha = .75f))
                                        .pointerInput(item.card) {
                                            detectDragGestures(
                                                onDragStart = { startDrag(item.card) },
                                                onDragEnd = { endDrag() },
                                                onDragCancel = { endDrag() },
                                            ) { change, dragAmount ->
                                                change.consume()
                                                stepDrag(item.card, dragAmount)
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painterResource(R.drawable.ic_drag),
                                        stringResource(R.string.murottal_move),
                                        Modifier.size(16.dp),
                                        tint = if (isSelected) c.primary else c.onSurfaceVariant,
                                    )
                                }

                                val resizeDesc = stringResource(R.string.home_card_resize)
                                Box(
                                    Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(34.dp)
                                        .semantics { contentDescription = resizeDesc }
                                        .pointerInput(item.card) {
                                            var startSize = item.size
                                            var dragSum = Offset.Zero
                                            detectDragGestures(
                                                onDragStart = {
                                                    startSize = currentLayout.firstOrNull { it.card == item.card }?.size ?: item.size
                                                    dragSum = Offset.Zero
                                                    currentOnSelect(item.card)
                                                },
                                                onDragEnd = { dragSum = Offset.Zero },
                                                onDragCancel = { dragSum = Offset.Zero },
                                            ) { change, dragAmount ->
                                                change.consume()
                                                dragSum += dragAmount
                                                val nextSize = HomeLayout.stepResize(startSize, dragSum.x, dragSum.y, resizeThresholdX, resizeThresholdY)
                                                val currentSize = currentLayout.firstOrNull { it.card == item.card }?.size
                                                if (nextSize != currentSize) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    currentOnUpdate(HomeLayout.resize(currentLayout, item.card, nextSize))
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.BottomEnd,
                                ) {
                                    val gripColor = if (isSelected) c.primary else c.onSurfaceVariant.copy(alpha = .7f)
                                    androidx.compose.foundation.Canvas(Modifier.padding(7.dp).size(12.dp)) {
                                        val w = size.width
                                        val h = size.height
                                        val stroke = 1.8.dp.toPx()
                                        drawLine(gripColor, Offset(w * .35f, h), Offset(w, h * .35f), stroke, StrokeCap.Round)
                                        drawLine(gripColor, Offset(w * .72f, h), Offset(w, h * .72f), stroke, StrokeCap.Round)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            Modifier.fillMaxWidth(),
        ) { measurables, constraints ->
            val maxW = constraints.maxWidth
            val halfW = ((maxW - gapPx) / 2).coerceAtLeast(1)
            val placeables = HashMap<HomeCard, androidx.compose.ui.layout.Placeable>(visible.size)
            visible.forEachIndexed { index, item ->
                val width = if (item.size.cols == 1) halfW else maxW
                placeables[item.card] = measurables[index].measure(Constraints.fixedWidth(width))
            }
            var totalHeight = 0
            val placements = ArrayList<Triple<HomeCard, Int, Int>>(visible.size)
            rows.forEachIndexed { rIdx, row ->
                var x = 0
                var rowH = 0
                row.forEach { item ->
                    val p = placeables[item.card]!!
                    placements += Triple(item.card, x, totalHeight)
                    x += p.width + gapPx
                    if (p.height > rowH) rowH = p.height
                }
                totalHeight += rowH + if (rIdx < rows.lastIndex) gapPx else 0
            }
            cardBounds.clear()
            layout(maxW, totalHeight) {
                placements.forEach { (card, x, y) ->
                    val p = placeables[card]!!
                    cardBounds[card] = Rect(x.toFloat(), y.toFloat(), (x + p.width).toFloat(), (y + p.height).toFloat())
                    p.placeRelative(x, y)
                }
            }
        }
    }
}

@Composable
private fun homeCardColor(
    card: HomeCard,
    d: HomeData,
    prayed: Int,
    bacaTarget: BacaTarget?,
    c: androidx.compose.material3.ColorScheme,
): Color = when (card) {
    HomeCard.VERSE -> c.surfaceContainerHigh
    HomeCard.RAMADAN_FAST -> c.surfaceContainer
    HomeCard.PUASA_RECAP -> c.tertiaryContainer
    HomeCard.PUASA_BEFORE -> c.secondaryContainer
    HomeCard.RAMADAN_DAY -> c.secondaryContainer
    HomeCard.STREAK -> if (prayed == PrayerLog.ALL) c.tertiaryContainer else c.surfaceContainerHigh
    HomeCard.BACA -> bacaTileColor(bacaTarget)
    HomeCard.ISLAMIC_DAY -> {
        val o = d.nextDay
        if (o != null && !d.hijriBase.isBefore(o.start)) c.tertiaryContainer else c.surfaceContainerHigh
    }
}

private fun homeCardAction(
    card: HomeCard,
    d: HomeData,
    onVerse: (Int, Int) -> Unit,
    onImsakiyah: () -> Unit,
    onIslamicDays: () -> Unit,
    onPuasa: (recap: Boolean) -> Unit,
    onOpenBacaDialog: () -> Unit,
): (() -> Unit)? = when (card) {
    HomeCard.VERSE -> { { onVerse(d.verse.first, d.verse.second) } }
    HomeCard.RAMADAN_FAST -> null
    HomeCard.PUASA_RECAP -> { { onPuasa(true) } }
    HomeCard.PUASA_BEFORE -> { { onPuasa(false) } }
    HomeCard.RAMADAN_DAY -> onImsakiyah
    HomeCard.STREAK -> null
    HomeCard.BACA -> onOpenBacaDialog
    HomeCard.ISLAMIC_DAY -> onIslamicDays
}

@Composable
private fun HomeCardBody(
    card: HomeCard,
    size: CardSize,
    data: HomeData,
    prayed: Int,
    prayerStreak: Int,
    prayerBest: Int,
    bacaTarget: BacaTarget?,
) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    when (card) {
        HomeCard.VERSE -> {
            val (s, a, verse) = data.verse
            val info = remember(s) { Surahs.all(context)[s - 1] }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.home_verse).uppercase(),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (size != CardSize.SMALL) {
                    Text("${info.latin} · $a", style = MaterialTheme.typography.labelSmall, letterSpacing = 0.sp, color = c.onSurfaceVariant)
                }
            }
            if (verse != null) {
                val arabic = verse.words.joinToString(" ") { it.first }
                when (size) {
                    CardSize.SMALL -> {
                        Text("${info.latin} · $a", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, color = c.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(arabic, Modifier.fillMaxWidth().padding(top = 4.dp), fontSize = 15.sp, lineHeight = 24.sp, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(verse.translation, Modifier.padding(top = 2.dp), fontSize = 11.sp, lineHeight = 15.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    CardSize.WIDE -> {
                        Text(arabic, Modifier.fillMaxWidth().padding(top = 4.dp), fontSize = 18.sp, lineHeight = 28.sp, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(verse.translation, Modifier.padding(top = 2.dp), fontSize = 12.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    CardSize.LARGE -> {
                        Text(arabic, Modifier.fillMaxWidth().padding(top = 8.dp), fontSize = 21.sp, lineHeight = 36.sp, textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(verse.translation, Modifier.padding(top = 6.dp), fontSize = 12.sp, lineHeight = 18.sp, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else {
                Text(stringResource(R.string.quran_offline), Modifier.padding(top = 8.dp), color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        HomeCard.RAMADAN_FAST -> {
            val (imsak, at) = data.fast ?: return
            val mins = Shalat.minutesUntil(LocalTime.now(), at.toLocalTime())
            Text(
                stringResource(if (imsak) R.string.ramadan_imsak else R.string.ramadan_iftar, "%02d:%02d".format(at.hour, at.minute), countdown(context, mins)),
                style = if (size == CardSize.LARGE) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                maxLines = if (size == CardSize.SMALL) 3 else 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HomeCard.PUASA_RECAP -> {
            val y = data.recapYear ?: return
            Text(
                stringResource(R.string.puasa_recap_card, y),
                style = if (size == CardSize.SMALL) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                color = c.onTertiaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.puasa_recap_card_hint) + " ›",
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = c.onTertiaryContainer,
                maxLines = if (size == CardSize.SMALL) 2 else 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HomeCard.PUASA_BEFORE -> {
            val days = data.beforeDays ?: return
            Text(
                stringResource(R.string.puasa_before_card, days, data.puasaRemaining),
                style = if (size == CardSize.LARGE) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                color = c.onSecondaryContainer,
                maxLines = if (size == CardSize.SMALL) 3 else 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HomeCard.RAMADAN_DAY -> {
            val ramadan = data.ramadanLine ?: return
            Text(
                ramadan,
                style = if (size == CardSize.SMALL) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                color = c.onSecondaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.home_imsakiyah) + " ›",
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = c.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HomeCard.STREAK -> {
            val title = if (prayerStreak == 0) stringResource(R.string.streak_none) else pluralStringResource(R.plurals.prayer_streak_days, prayerStreak, prayerStreak)
            val todayText = if (prayed == PrayerLog.ALL) stringResource(R.string.prayed_all) else stringResource(R.string.prayed_today, PrayerLog.count(prayed))
            val details = listOfNotNull(
                todayText,
                if (data.streak > 0) stringResource(R.string.streak_learning, data.streak) else null,
                if (prayerBest > prayerStreak) stringResource(R.string.streak_best, prayerBest) else null,
            ).joinToString(" · ")
            when (size) {
                CardSize.SMALL -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(painterResource(R.drawable.ic_flame), null, Modifier.size(20.dp), tint = if (prayerStreak > 0) c.tertiary else c.onSurfaceVariant)
                        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(todayText, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                CardSize.WIDE -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_flame), null, Modifier.size(28.dp), tint = if (prayerStreak > 0) c.tertiary else c.onSurfaceVariant)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(details, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                CardSize.LARGE -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_flame), null, Modifier.size(30.dp), tint = if (prayerStreak > 0) c.tertiary else c.onSurfaceVariant)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(todayText, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (data.streak > 0) {
                            Text(stringResource(R.string.streak_learning, data.streak), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                        }
                        if (prayerBest > prayerStreak) {
                            Text(stringResource(R.string.streak_best, prayerBest), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        HomeCard.BACA -> BacaQuranCardBody(bacaTarget, size)
        HomeCard.ISLAMIC_DAY -> {
            val o = data.nextDay ?: return
            val today = data.hijriBase
            val running = !today.isBefore(o.start)
            val title = stringResource(if (running) R.string.islamic_card_now else R.string.islamic_card_next, o.day.title.text)
            val sub = hijriSpan(o.day) + " · " + relativeDays(today, o)
            when (size) {
                CardSize.SMALL -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(painterResource(R.drawable.ic_lantern), null, Modifier.size(18.dp), tint = if (running) c.tertiary else c.primary)
                        Text(o.day.title.text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(relativeDays(today, o), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                CardSize.WIDE -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_lantern), null, Modifier.size(28.dp), tint = if (running) c.tertiary else c.primary)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text("›", fontSize = 28.sp, color = c.primary)
                    }
                }
                CardSize.LARGE -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_lantern), null, Modifier.size(30.dp), tint = if (running) c.tertiary else c.primary)
                        Spacer(Modifier.width(14.dp))
                        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Text(sub, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * Full-width 24-hour Hijri-day sine wave split by a center horizon line: Maghrib (left) -> Isya -> midnight ->
 * Subuh -> Terbit (center) forms the nighttime valley below the horizon, then Terbit -> Dzuhur -> Ashar -> Maghrib
 * (right) arches above it. Left-to-right matches one complete Maghrib-to-Maghrib Hijri day.
 */
@Composable
private fun SunArc(times: List<LocalTime>, sunrise: LocalTime, focus: Int, modifier: Modifier = Modifier) {
    val sunColor = MaterialTheme.colorScheme.secondary
    val moonColor = MaterialTheme.colorScheme.primary
    val line = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val still = reduceMotion()
    val sr = sunrise.toSecondOfDay()
    val mg = times.getOrNull(3)?.toSecondOfDay() ?: (sr + 12 * 3600)
    val daySec = (mg - sr).coerceAtLeast(1)
    fun stateAt(time: LocalTime) = OrbitMath.stateAt(time.toSecondOfDay(), sr, mg)
    val markers = remember(times, sunrise) { (times.mapIndexed { i, time -> time to i } + (sunrise to -1)).sortedBy { it.first } }
    val (initU, initNight) = stateAt(LocalTime.now())
    var isNight by remember(times) { mutableStateOf(initNight) }
    val motion = remember(times) { Animatable(initU) }
    val draw = remember { Animatable(if (still) 1f else 0f) }
    val pop = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) { delay(300); draw.animateTo(1f, tween(2000, easing = CubicBezierEasing(.4f, 0f, .2f, 1f))) } }
    LaunchedEffect(Unit) { if (!still) { delay(2100); pop.animateTo(1f, tween(600, easing = CubicBezierEasing(.3f, 1.6f, .5f, 1f))) } }
    val halo = if (still) null else rememberInfiniteTransition(label = "sun-halo").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "halo",
    )
    // Keeps moving continuously with the clock while the screen is open.
    LaunchedEffect(motion) {
        while (true) {
            val (nextU, nextNight) = stateAt(LocalTime.now().plusSeconds(1))
            if (nextNight != isNight) {
                isNight = nextNight
                motion.snapTo(nextU)
                delay(1000)
            } else if (!still && nextU > motion.value) {
                motion.animateTo(nextU, tween(1000, easing = LinearEasing))
            } else {
                motion.snapTo(stateAt(LocalTime.now()).first)
                delay(1000)
            }
        }
    }
    androidx.compose.foundation.Canvas(modifier.clearAndSetSemantics {}) {
        if (times.size < 5) return@Canvas
        val left = 12.dp.toPx(); val right = size.width - 12.dp.toPx()
        val top = 12.dp.toPx(); val bottom = size.height - 14.dp.toPx()
        val w = OrbitMath.wave(left, top, right, bottom, daySec)
        val horizonY = w.horizonY
        fun point(u: Float, night: Boolean): androidx.compose.ui.geometry.Offset {
            val (x, y) = OrbitMath.point(w, u, night)
            return androidx.compose.ui.geometry.Offset(x, y)
        }
        fun Path.appendWave(from: Float, to: Float, night: Boolean, move: Boolean) {
            if (move) point(from, night).let { moveTo(it.x, it.y) }
            val n = ((to - from) * 96).toInt().coerceAtLeast(1)
            for (i in 1..n) { val p = point(from + (to - from) * i / n, night); lineTo(p.x, p.y) }
        }
        fun wave(from: Float, to: Float, night: Boolean) = Path().apply { appendWave(from, to, night, move = true) }
        val u = motion.value
        val orbColor = if (isNight) moonColor else sunColor
        val dash = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx()))
        val trailBrush = Brush.verticalGradient(
            0f to sunColor.copy(alpha = .92f),
            1f to moonColor.copy(alpha = .92f),
            startY = horizonY - w.ampUp * 0.45f,
            endY = horizonY + w.ampDown * 0.45f,
        )
        // Horizon line separating the nighttime valley (left) from the daytime crest (right).
        drawLine(line.copy(alpha = .08f), Offset(0f, horizonY), Offset(size.width, horizonY), 1.dp.toPx())

        val trails = OrbitMath.trails(u, isNight, draw.value)
        trails.dayDashed?.let { drawPath(wave(it.start, it.endInclusive, night = false), line.copy(alpha = .22f), style = Stroke(1.2.dp.toPx(), pathEffect = dash)) }
        trails.nightDashed?.let { drawPath(wave(it.start, it.endInclusive, night = true), line.copy(alpha = .22f), style = Stroke(1.2.dp.toPx(), pathEffect = dash)) }
        val activePath = Path().apply {
            trails.nightActive?.let { appendWave(it.start, it.endInclusive, night = true, move = true) }
            trails.dayActive?.let { appendWave(it.start, it.endInclusive, night = false, move = trails.nightActive == null) }
        }
        if (!activePath.isEmpty) drawPath(activePath, trailBrush, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))

        markers.forEach { (time, prayer) ->
            val (at, atNight) = stateAt(time)
            val p = point(at, atNight)
            val passed = OrbitMath.isMarkerPassed(at, atNight, u, isNight)
            when {
                prayer == 3 -> {
                    drawCircle(muted, 2.5.dp.toPx(), p)
                    val rightEnd = point(1f, night = false)
                    if (prayer == focus) drawCircle(orbColor, 3.dp.toPx(), rightEnd, style = Stroke(1.5.dp.toPx()))
                    else drawCircle(muted.copy(alpha = .45f), 2.5.dp.toPx(), rightEnd)
                }
                prayer == focus -> drawCircle(orbColor, 3.dp.toPx(), p, style = Stroke(1.5.dp.toPx()))
                prayer < 0 -> drawCircle(if (!isNight) muted else muted.copy(alpha = .45f), 2.dp.toPx(), p)
                else -> drawCircle(if (passed) muted else muted.copy(alpha = .45f), 2.5.dp.toPx(), p)
            }
        }
        val orb = point(u, isNight)
        val h = halo?.value ?: 0f
        val pVal = pop.value.coerceIn(0f, 1f)
        drawCircle(orbColor.copy(alpha = (.12f - .08f * h) * pVal), 14.dp.toPx() * (1f + .5f * h) * pop.value, orb)
        if (!isNight) {
            val coreR = 4.8.dp.toPx() * pop.value
            val rayIn = 7.dp.toPx() * pop.value
            val rayOut = 9.5.dp.toPx() * pop.value
            val rayStroke = 1.4.dp.toPx()
            for (i in 0 until 8) {
                val angle = i * (Math.PI / 4.0)
                val cos = kotlin.math.cos(angle).toFloat()
                val sin = kotlin.math.sin(angle).toFloat()
                drawLine(
                    sunColor.copy(alpha = .9f * pVal),
                    androidx.compose.ui.geometry.Offset(orb.x + rayIn * cos, orb.y + rayIn * sin),
                    androidx.compose.ui.geometry.Offset(orb.x + rayOut * cos, orb.y + rayOut * sin),
                    rayStroke,
                    cap = StrokeCap.Round,
                )
            }
            drawCircle(sunColor.copy(alpha = pVal), coreR, orb)
        } else {
            drawCircle(moonColor.copy(alpha = pVal), 6.dp.toPx() * pop.value, orb)
        }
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
        Text(label, Modifier.padding(horizontal = 2.dp), fontSize = 11.sp, lineHeight = 13.sp, color = c.onSurfaceVariant, maxLines = 2, textAlign = TextAlign.Center)
    }
}

