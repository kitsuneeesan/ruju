package com.kitsuneeesan.ruju

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/** What the player is doing, in a few words: why it stopped, that it is loading, or the reciter. */
@Composable
private fun status() = Murottal.message ?: if (Murottal.loading) stringResource(R.string.murottal_loading) else Audio.reciter.displayName

/** "Verse 12" or "Basmala". */
@Composable
private fun where(ayah: Int) = if (ayah == 0) stringResource(R.string.murottal_basmala) else stringResource(R.string.murottal_ayah, ayah)

/** Previous / next: a tap moves by verse, holding moves by surah. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Skip(icon: Int, label: Int, box: Dp, size: Dp, onTap: () -> Unit, onHold: () -> Unit) {
    Box(Modifier.size(box).clip(CircleShape).combinedClickable(onClick = onTap, onLongClick = onHold, role = Role.Button), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), stringResource(label), Modifier.size(size))
    }
}

/** The one button with a background: play / pause (a spinner while the next verse downloads). */
@Composable
private fun PlayPause(box: Dp, size: Dp) {
    val c = LocalContext.current
    androidx.compose.material3.FilledIconButton({ Murottal.toggle(c) }, Modifier.size(box), shape = CircleShape) {
        if (Murottal.loading) CircularProgressIndicator(Modifier.size(size), strokeWidth = 2.dp)
        else Icon(painterResource(if (Murottal.playing) R.drawable.ic_pause else R.drawable.ic_play),
            stringResource(if (Murottal.playing) R.string.murottal_pause else R.string.murottal_play), Modifier.size(size), tint = MaterialTheme.colorScheme.onPrimary)
    }
}

/** Three quiet orbits with two bodies going round (40 s and 90 s), and at the centre a wedge for how far into the surah ([progress]). */
@Composable
private fun OrbitArt(diameter: Dp, progress: Float) {
    val accent = MaterialTheme.colorScheme.primary
    val gold = MaterialTheme.colorScheme.secondary
    val border = MaterialTheme.colorScheme.onSurface
    val still = reduceMotion()
    val smoothProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (still) tween(0) else tween(180, easing = LinearEasing),
        label = "orbit-progress",
    )
    val orbit = rememberInfiniteTransition(label = "murottal-orbits")
    val outerAngle by orbit.animateFloat(0f, if (still) 0f else 360f, infiniteRepeatable(tween(40_000, easing = LinearEasing)), label = "outer-dot")
    val innerAngle by orbit.animateFloat(360f, if (still) 360f else 0f, infiniteRepeatable(tween(90_000, easing = LinearEasing)), label = "inner-dot")
    Canvas(Modifier.size(diameter).clearAndSetSemantics {}) {
        val r = size.minDimension / 2f
        listOf(.94f, .72f, .49f).forEachIndexed { i, f ->
            drawCircle(border.copy(alpha = when (i) { 0 -> .06f; 1 -> .09f; else -> .05f }), r * f, style = Stroke(1.dp.toPx()))
        }
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(gold.copy(alpha = .05f), r * .31f, center)
        drawCircle(gold.copy(alpha = .25f), r * .31f, center, style = Stroke(1.dp.toPx()))
        if (smoothProgress > 0f) drawArc(accent.copy(alpha = .18f), -90f, 360f * smoothProgress, true,
            Offset(center.x - r * .31f, center.y - r * .31f), androidx.compose.ui.geometry.Size(r * .62f, r * .62f))
        rotate(outerAngle, center) {
            val point = Offset(center.x + r * .72f, center.y)
            drawCircle(accent.copy(alpha = .12f), 10.dp.toPx(), point)
            drawCircle(accent, 4.dp.toPx(), point)
        }
        rotate(innerAngle, center) {
            drawCircle(accent, 2.dp.toPx(), Offset(center.x, center.y - r * .94f))
        }
    }
}

/**
 * The thin player above the navigation bar while something is queued: surah and verse, the reciter or what is
 * happening, previous / play-pause / next, and a 2 dp line for how far into the surah. A tap on the text opens the
 * full player; swiping it down while paused closes it.
 */
@Composable
fun MiniPlayer(onOpen: () -> Unit) {
    val c = LocalContext.current
    val s = Murottal.surah
    if (s == 0) return
    val info = remember(s) { Surahs.all(c).getOrNull(s - 1) }
    val count = Quran.COUNTS[s - 1]
    var drag by remember { mutableFloatStateOf(0f) }
    Surface(
        Modifier.padding(horizontal = 20.dp).fillMaxWidth().pointerInput(Unit) {
            detectVerticalDragGestures(onDragEnd = { if (drag > 80f && !Murottal.playing) Murottal.close(c); drag = 0f }) { _, dy -> drag += dy }
        },
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(28.dp),
        shadowElevation = 6.dp,
    ) {
        Column {
            Row(Modifier.height(56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(onClick = onOpen)) {
                    Text("${info?.latin ?: s} · " + if (Murottal.pos.ayah == 0) stringResource(R.string.murottal_basmala) else "${Murottal.pos.ayah}/$count",
                        style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(status(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Skip(R.drawable.ic_skip_previous, R.string.murottal_prev, 40.dp, 20.dp, { Murottal.prev(c) }, { Murottal.prevSurah(c) })
                PlayPause(40.dp, 20.dp)
                Skip(R.drawable.ic_skip_next, R.string.murottal_next, 40.dp, 20.dp, { Murottal.next(c) }, { Murottal.nextSurah(c) })
            }
            LinearProgressIndicator({ Murottal.pos.ayah / count.toFloat() }, Modifier.fillMaxWidth().height(2.dp), gapSize = 0.dp, drawStopIndicator = {})
        }
    }
}

/** The sleep timer's state in a few words: off, the end of the surah, or the minutes left. */
@Composable
private fun timerLabel(): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Murottal.timerEnd) { while (Murottal.timerEnd > 0) { now = System.currentTimeMillis(); delay(15_000) } }
    return when {
        Murottal.timerSurahEnd -> stringResource(R.string.murottal_timer_surah)
        Murottal.timerEnd > 0 -> stringResource(R.string.murottal_timer_min, ((Murottal.timerEnd - now) / 60_000 + 1).toInt().coerceAtLeast(1))
        else -> stringResource(R.string.murottal_timer)
    }
}

/** Paginated verse card for the full murottal player: tap to turn pages when a verse exceeds one card. */
@Composable
private fun MurottalVerseCard(surah: Int, ayah: Int, words: List<String>, translation: String?, compact: Boolean) {
    val cs = MaterialTheme.colorScheme
    val metaPrefix = where(ayah)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val arabicStyle = remember(cs.onSurface) {
        TextStyle(fontSize = 19.sp, lineHeight = 34.sp, textAlign = TextAlign.Center, color = cs.onSurface)
    }
    val trStyle = remember(cs.onSurfaceVariant) {
        TextStyle(fontSize = 12.sp, lineHeight = 18.sp, textAlign = TextAlign.Center, color = cs.onSurfaceVariant)
    }
    val dotsStyle = remember(cs.onSurfaceVariant) {
        TextStyle(fontSize = 10.sp, lineHeight = 14.sp, textAlign = TextAlign.Center, color = cs.onSurfaceVariant.copy(alpha = .75f))
    }
    var page by remember(surah, ayah) { mutableIntStateOf(0) }

    Surface(
        Modifier.fillMaxWidth().padding(top = 14.dp).border(1.dp, cs.outline, RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        color = cs.surfaceVariant.copy(alpha = .55f),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val horizontalPadPx = with(density) { 32.dp.roundToPx() }
            val contentWidthPx = (with(density) { maxWidth.roundToPx() } - horizontalPadPx).coerceAtLeast(1)
            val gapPx = with(density) { 6.dp.roundToPx() }
            val trSample = if (compact) "A\nA" else "A\nA\nA"
            val maxTotalHeight = remember(contentWidthPx, compact, density.fontScale, density.density) {
                val boxConstraints = Constraints(maxWidth = contentWidthPx)
                measurer.measure("ا\nا", arabicStyle, constraints = boxConstraints, layoutDirection = LayoutDirection.Rtl).size.height +
                    gapPx +
                    measurer.measure(trSample, trStyle, constraints = boxConstraints).size.height
            }
            val pages = remember(words, metaPrefix, translation, contentWidthPx, maxTotalHeight, density.fontScale, density.density) {
                val boxConstraints = Constraints(maxWidth = contentWidthPx)
                val singleMetaHeight = measurer.measure(metaPrefix, trStyle, constraints = boxConstraints).size.height
                val maxArabicHeight = (maxTotalHeight - gapPx - singleMetaHeight).coerceAtLeast(1)
                fun arHeight(t: String) = measurer.measure(t, arabicStyle, constraints = boxConstraints, layoutDirection = LayoutDirection.Rtl).size.height
                fun trHeight(t: String) = measurer.measure(t, trStyle, constraints = boxConstraints).size.height
                Quran.paginateVerse(
                    arabicWords = words,
                    metaPrefix = metaPrefix,
                    translation = translation,
                    fitsArabic = { arHeight(it) <= maxArabicHeight },
                    fitsTranslation = { trHeight(it) <= maxTotalHeight },
                    fitsCombined = { ar, tr -> arHeight(ar) + gapPx + trHeight(tr) <= maxTotalHeight },
                )
            }
            val current = page.coerceIn(0, pages.lastIndex)
            val shown = pages[current]
            val minContentHeight = if (pages.size <= 1) 0.dp else with(density) { maxTotalHeight.toDp() }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = pages.size > 1) { page = (current + 1) % pages.size }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.fillMaxWidth().then(if (minContentHeight > 0.dp) Modifier.heightIn(min = minContentHeight) else Modifier),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    shown.arabic?.let { ar ->
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(ar, style = arabicStyle)
                        }
                    }
                    Text(
                        shown.bottom,
                        Modifier.padding(top = if (shown.arabic != null) 6.dp else 0.dp),
                        style = trStyle,
                    )
                }
                if (pages.size > 1) {
                    val dotPrefix = if (shown.arabic == null && !shown.bottom.startsWith(metaPrefix)) metaPrefix else ""
                    Text(
                        Quran.dots(current, pages.size, dotPrefix),
                        Modifier.padding(top = 8.dp),
                        style = dotsStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * The full player (Murottal mockup): the sleep timer and the queue up top, the orbits and the surah's names, the verse
 * being recited (optional), a thin line over its verses, shuffle · previous · play/pause · next · repeat, and the audio
 * credit. Swipe sideways over the names to change surah.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MurottalScreen(onClose: () -> Unit, onQueue: () -> Unit) {
    BackHandler(onBack = onClose)
    val c = LocalContext.current
    val s = Murottal.surah
    if (s == 0) { LaunchedEffect(Unit) { onClose() }; return }
    val info = remember(s) { Surahs.all(c)[s - 1] }
    val count = Quran.COUNTS[s - 1]
    val first = MurottalQueue.first(s, Murottal.basmala)
    val verses by produceState<org.json.JSONObject?>(null, s, Murottal.showText) {
        value = if (Murottal.showText) withContext(Dispatchers.IO) { runCatching { Quran.surah(c, s) }.getOrNull() } else null
    }
    var timerDialog by remember { mutableStateOf(false) }
    var drag by remember(s) { mutableStateOf<Float?>(null) }
    val cs = MaterialTheme.colorScheme
    val compact = LocalConfiguration.current.screenHeightDp < 740
    val diameter = if (compact) 172.dp else 220.dp
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(painterResource(R.drawable.ic_expand_more), stringResource(R.string.murottal_collapse), Modifier.size(22.dp), tint = cs.onSurfaceVariant) }
            Text("${stringResource(R.string.murottal_queue)} · ${Murottal.name}", Modifier.weight(1f), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // The sleep timer: an icon, with the time left beside it while it runs.
            val timing = Murottal.timerEnd > 0 || Murottal.timerSurahEnd
            Row(Modifier.height(44.dp).clip(CircleShape).clickable(role = Role.Button) { timerDialog = true }.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_timer), stringResource(R.string.murottal_timer), Modifier.size(20.dp), tint = if (timing) cs.primary else cs.onSurfaceVariant)
                if (timing) Text(timerLabel(), Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelMedium, color = cs.primary)
            }
            IconButton(onQueue) { Icon(painterResource(R.drawable.ic_queue), stringResource(R.string.murottal_queue), Modifier.size(22.dp), tint = cs.onSurfaceVariant) }
        }
        // One uninterrupted timeline for the surah: the current verse's audio fills its interval.
        val verseSlots = (count - first + 1).coerceAtLeast(1)
        val position = (Murottal.pos.ayah - first + Murottal.audioProgress).coerceIn(0f, verseSlots.toFloat())
        Column(Modifier.weight(1f).fillMaxWidth().pointerInput(s) {
                var dx = 0f
                detectHorizontalDragGestures(onDragEnd = { if (dx < -120f) Murottal.nextSurah(c) else if (dx > 120f) Murottal.prevSurah(c); dx = 0f }) { _, d -> dx += d }
            },
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            key(s) { OrbitArt(diameter, (drag ?: position) / verseSlots) }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(info.ar, Modifier.padding(top = 8.dp), fontSize = 34.sp, lineHeight = 46.sp, color = cs.onSurface, textAlign = TextAlign.Center)
            }
            Text(info.latin, Modifier.padding(top = 1.dp), fontSize = 22.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
            Text("${info.meaning} · " + stringResource(R.string.hafalan_verses, count), Modifier.padding(top = 3.dp),
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val ayah = Murottal.pos.ayah
            val lang = Quran.lang(c)
            val words = remember(verses, ayah) {
                if (ayah == 0) BISMILLAH.split(' ').filter { it.isNotEmpty() }
                else verses?.optJSONArray("ayat")?.optJSONObject(ayah - 1)?.optJSONArray("w")?.let { w ->
                    List(w.length()) { w.getJSONArray(it).getString(0) }
                }
            }
            val translation = remember(verses, ayah, lang) {
                if (ayah > 0) verses?.optJSONArray("ayat")?.optJSONObject(ayah - 1)?.let { Quran.translation(it, lang) } else null
            }
            if (Murottal.showText && words != null) {
                MurottalVerseCard(s, ayah, words, translation, compact)
            }
        }
        // A thin 2 dp line with a 12 dp dot, as in the mockup; it still drags and seeks like a slider.
        Slider(drag ?: position, { drag = it }, Modifier.fillMaxWidth().padding(top = 16.dp).height(24.dp), enabled = count >= first,
            valueRange = 0f..verseSlots.toFloat(), steps = 0,
            onValueChangeFinished = {
                drag?.let { value ->
                    val bounded = value.coerceIn(0f, verseSlots.toFloat())
                    val offset = bounded.toInt().coerceAtMost(verseSlots - 1)
                    val fraction = if (bounded >= verseSlots) 1f else bounded - offset
                    Murottal.seekPosition(c, first + offset, fraction)
                }
                drag = null
            },
            thumb = { Box(Modifier.size(12.dp).clip(CircleShape).background(cs.primary)) },
            track = { state ->
                val f = ((state.value - state.valueRange.start) / (state.valueRange.endInclusive - state.valueRange.start).coerceAtLeast(.001f)).coerceIn(0f, 1f)
                Canvas(Modifier.fillMaxWidth().height(2.dp)) {
                    val y = size.height / 2f
                    drawLine(cs.onSurface.copy(alpha = .1f), Offset(0f, y), Offset(size.width, y), size.height, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    drawLine(cs.primary, Offset(0f, y), Offset(size.width * f, y), size.height, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                }
            })
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            val shown = drag?.let { (first + it.toInt()).coerceAtMost(count) } ?: Murottal.pos.ayah
            Text(where(shown), fontSize = 11.sp, color = cs.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text("$count", fontSize = 11.sp, color = cs.onSurfaceVariant)
        }
        Murottal.message?.let { Text(it, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = cs.error, textAlign = TextAlign.Center) }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton({ Murottal.toggleShuffle(c) }, Modifier.size(44.dp)) {
                Icon(painterResource(R.drawable.ic_shuffle), stringResource(R.string.murottal_shuffle), Modifier.size(20.dp),
                    tint = if (Murottal.shuffle) cs.primary else cs.onSurfaceVariant)
            }
            Skip(R.drawable.ic_skip_previous, R.string.murottal_prev, 48.dp, 24.dp, { Murottal.prev(c) }, { Murottal.prevSurah(c) })
            PlayPause(64.dp, 22.dp)
            Skip(R.drawable.ic_skip_next, R.string.murottal_next, 48.dp, 24.dp, { Murottal.next(c) }, { Murottal.nextSurah(c) })
            IconButton({ Murottal.cycleRepeat(c) }, Modifier.size(44.dp)) {
                val r = Murottal.repeat
                Icon(painterResource(if (r == Repeat.SURAH) R.drawable.ic_repeat_one else R.drawable.ic_repeat),
                    stringResource(when (r) { Repeat.OFF -> R.string.murottal_repeat_off; Repeat.QUEUE -> R.string.murottal_repeat_queue; Repeat.SURAH -> R.string.murottal_repeat_surah }),
                    Modifier.size(20.dp), tint = if (r == Repeat.OFF) cs.onSurfaceVariant else cs.primary)
            }
        }
        Text(Audio.credit(c), Modifier.padding(top = 24.dp, bottom = 8.dp), fontSize = 10.sp, letterSpacing = 0.sp, color = cs.onSurfaceVariant)
    }
    if (timerDialog) {
        val options = listOf(0, 15, 30, 45, 60, -1)
        val chosen = when { Murottal.timerSurahEnd -> -1; Murottal.timerEnd > 0 -> -2; else -> 0 }
        AlertDialog(
            onDismissRequest = { timerDialog = false },
            title = { Text(stringResource(R.string.murottal_timer)) },
            text = {
                Column {
                    options.forEach { m ->
                        Row(Modifier.fillMaxWidth().clickable { Murottal.timer(c, m); timerDialog = false }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(m == chosen, { Murottal.timer(c, m); timerDialog = false })
                            Text(when (m) { 0 -> stringResource(R.string.murottal_timer_off); -1 -> stringResource(R.string.murottal_timer_surah); else -> stringResource(R.string.murottal_timer_min, m) })
                        }
                    }
                }
            },
            confirmButton = { TextButton({ timerDialog = false }) { Text(stringResource(R.string.audio_cancel)) } },
        )
    }
}

/** The queue: tap a surah to play it, swipe it away to remove it, hold and drag it to move it; ✓ when all its verses are on the phone, ⇣ when not. */
@Composable
fun MurottalQueueScreen(onBack: () -> Unit, onSettings: () -> Unit) {
    BackHandler(onBack = onBack)
    val c = LocalContext.current
    val surahs = remember { Surahs.all(c) }
    var dragging by remember { mutableStateOf<Int?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val rowPx = with(LocalDensity.current) { 64.dp.toPx() }
    val progress = Murottal.queueDownload
    val ready = remember(Murottal.queue, progress) { Murottal.queue.distinct().associateWith { Audio.ready(c, it, Quran.COUNTS[it - 1]) } }
    val cs = MaterialTheme.colorScheme
    if (Murottal.queue.isEmpty()) { LaunchedEffect(Unit) { onBack() }; return }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.hafalan_back), Modifier.size(24.dp)) }
            Text(stringResource(R.string.murottal_queue) + " · " + Murottal.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton(onSettings) { Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.murottal_settings), Modifier.size(24.dp)) }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(Murottal.queue, key = { i, s -> "$i:$s" }) { i, s ->
                val state = rememberSwipeToDismissBoxState()
                val current = i == Murottal.pos.index
                SwipeToDismissBox(
                    state, backgroundContent = {}, Modifier.zIndex(if (dragging == i) 1f else 0f).graphicsLayer { translationY = if (dragging == i) offset else 0f },
                    enableDismissFromStartToEnd = false, onDismiss = { Murottal.remove(c, i) },
                ) {
                    Surface(color = if (dragging == i) cs.surfaceContainerHigh else cs.surface) {
                        Row(Modifier.fillMaxWidth().height(64.dp).clickable { Murottal.playAt(c, i) }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(40.dp).pointerInput(i) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { dragging = i; offset = 0f },
                                        onDragEnd = {
                                            val to = (i + (offset / rowPx).roundToInt()).coerceIn(0, Murottal.queue.lastIndex)
                                            dragging = null; offset = 0f
                                            Murottal.move(c, i, to)
                                        },
                                        onDragCancel = { dragging = null; offset = 0f },
                                    ) { change, d -> change.consume(); offset += d.y }
                                },
                                contentAlignment = Alignment.Center,
                            ) { Icon(painterResource(R.drawable.ic_drag), stringResource(R.string.murottal_move), Modifier.size(20.dp), tint = cs.onSurfaceVariant) }
                            Text("$s", Modifier.width(40.dp), color = cs.primary, style = MaterialTheme.typography.titleSmall)
                            Column(Modifier.weight(1f)) {
                                Text(surahs[s - 1].latin, style = MaterialTheme.typography.titleMedium, color = if (current) cs.primary else cs.onSurface)
                                Text(stringResource(R.string.hafalan_verses, Quran.COUNTS[s - 1]), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                            Icon(painterResource(if (ready[s] == true) R.drawable.ic_check else R.drawable.ic_download),
                                stringResource(if (ready[s] == true) R.string.murottal_saved else R.string.murottal_not_saved),
                                Modifier.padding(end = 12.dp).size(18.dp), tint = if (ready[s] == true) cs.primary else cs.onSurfaceVariant)
                        }
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

/** One downloaded surah: how many of its verses are on the phone and their size. */
private class Saved(val surah: Int, val files: Int, val bytes: Long)

/** The player's settings, styled with grouped rounded cards and accent headings like the widget settings. */
@Composable
fun MurottalSettingsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val c = LocalContext.current
    val surahs = remember { Surahs.all(c) }
    var tick by remember { mutableIntStateOf(0) }
    val reciter = Audio.reciter
    var translationSetting by remember { mutableStateOf(Quran.setting(c)) }
    val saved by produceState<List<Saved>?>(null, tick, reciter) {
        value = withContext(Dispatchers.IO) {
            File(c.filesDir, "audio/${reciter.folder}").listFiles().orEmpty().mapNotNull { d ->
                val n = d.name.toIntOrNull()?.takeIf { it in 1..114 } ?: return@mapNotNull null
                val files = d.listFiles { f -> f.name.endsWith(".mp3") && f.length() > 0 }.orEmpty()
                if (files.isEmpty()) null else Saved(n, files.size, files.sumOf { it.length() })
            }.sortedBy { it.surah }
        }
    }
    var forget by remember { mutableStateOf<Int?>(null) }  // a surah, or 0 for all
    var pickReciter by remember { mutableStateOf(false) }
    var pickTranslation by remember { mutableStateOf(false) }
    val bgColor = colorResource(R.color.ui_bg)
    val cardColor = colorResource(R.color.ui_card)
    val textColor = colorResource(R.color.ui_text)
    val mutedColor = colorResource(R.color.ui_muted)
    val lineColor = colorResource(R.color.ui_line)
    val accentColor = colorResource(R.color.w_accent)
    val onAccentColor = colorResource(R.color.ui_on_accent)

    @Composable fun Heading(res: Int, trailing: (@Composable () -> Unit)? = null) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, top = 24.dp, end = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(res),
                Modifier.weight(1f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = accentColor,
            )
            trailing?.invoke()
        }
    }

    @Composable fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = cardColor) {
            Column(Modifier.fillMaxWidth(), content = content)
        }
    }

    @Composable fun CardDivider() {
        HorizontalDivider(Modifier.padding(horizontal = 18.dp), thickness = 1.dp, color = lineColor)
    }

    @Composable fun SettingsRow(
        title: String,
        subtitle: String? = null,
        end: @Composable (() -> Unit)? = null,
        onClick: (() -> Unit)? = null,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .let { if (onClick != null) it.clickable(onClick = onClick) else it }
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, color = textColor)
                subtitle?.let { Text(it, Modifier.padding(top = 2.dp), fontSize = 13.sp, color = mutedColor) }
            }
            end?.let {
                Box(Modifier.padding(start = 12.dp)) { it() }
            }
        }
    }

    @Composable fun ToggleRow(title: Int, hint: Int?, on: Boolean, set: (Boolean) -> Unit) {
        SettingsRow(
            title = stringResource(title),
            subtitle = hint?.let { stringResource(it) },
            end = {
                Switch(
                    checked = on,
                    onCheckedChange = set,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = onAccentColor,
                        checkedTrackColor = accentColor,
                        uncheckedBorderColor = mutedColor,
                        uncheckedThumbColor = mutedColor,
                        uncheckedTrackColor = cardColor,
                    ),
                )
            },
            onClick = { set(!on) },
        )
    }

    @Composable fun ValueChevron(value: String) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                value,
                Modifier.padding(end = 4.dp),
                fontSize = 15.sp,
                color = mutedColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(18.dp), tint = mutedColor)
        }
    }

    val translationLabels = listOf(R.string.translation_follow_short, R.string.translation_id_short, R.string.translation_en_short)
    val list = saved
    LazyColumn(
        Modifier.fillMaxSize().background(bgColor),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 32.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.hafalan_back), Modifier.size(24.dp), tint = textColor) }
                Text(stringResource(R.string.murottal_settings), fontSize = 28.sp, fontWeight = FontWeight.Medium, color = textColor)
            }

            Heading(R.string.translation_section)
            SettingsCard {
                SettingsRow(
                    title = stringResource(R.string.translation_title),
                    end = { ValueChevron(stringResource(translationLabels[translationSetting.ordinal])) },
                    onClick = { pickTranslation = true },
                )
            }
            Text(
                stringResource(R.string.translation_hint),
                Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp),
                fontSize = 13.sp,
                color = mutedColor,
            )

            Heading(R.string.murottal_reciter_section)
            SettingsCard {
                SettingsRow(
                    title = stringResource(R.string.murottal_set_reciter),
                    end = { ValueChevron(reciter.displayName) },
                    onClick = { pickReciter = true },
                )
                CardDivider()
                ToggleRow(R.string.murottal_set_basmala, R.string.murottal_set_basmala_hint, Murottal.basmala) {
                    Murottal.setBasmala(c, it)
                    MurottalService.instance?.queueChanged()
                }
                CardDivider()
                ToggleRow(R.string.murottal_set_text, null, Murottal.showText) { Murottal.setShowText(c, it) }
                CardDivider()
                ToggleRow(R.string.murottal_set_wifi, null, Murottal.wifiOnly) { Murottal.setWifiOnly(c, it) }
                CardDivider()
                ToggleRow(R.string.murottal_set_only, R.string.murottal_set_only_hint, Murottal.onlyDownloaded) {
                    Murottal.setOnlyDownloaded(c, it)
                    MurottalService.instance?.queueChanged()
                }
            }

            Heading(
                R.string.murottal_downloads,
                trailing = if (!list.isNullOrEmpty()) {
                    { TextButton({ forget = 0 }) { Text(stringResource(R.string.murottal_delete_all), color = accentColor) } }
                } else null,
            )
            SettingsCard {
                if (list.isNullOrEmpty()) {
                    SettingsRow(
                        title = if (list == null) "…" else stringResource(R.string.murottal_downloads_empty),
                    )
                } else {
                    list.forEachIndexed { index, d ->
                        if (index > 0) CardDivider()
                        SettingsRow(
                            title = "${d.surah}. ${surahs[d.surah - 1].latin}",
                            subtitle = stringResource(R.string.murottal_downloaded_verses, d.files, Quran.COUNTS[d.surah - 1], Formatter.formatShortFileSize(c, d.bytes)),
                            end = {
                                IconButton({ forget = d.surah }) {
                                    Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.audio_delete), Modifier.size(20.dp), tint = mutedColor)
                                }
                            },
                        )
                    }
                }
            }
            Text(
                if (list == null) "…" else stringResource(R.string.murottal_downloads_total, Formatter.formatShortFileSize(c, list.sumOf { it.bytes })),
                Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp),
                fontSize = 13.sp,
                color = mutedColor,
            )

            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 28.dp)
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(accentColor)
                    .clickable(onClick = onBack)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.done), fontSize = 16.sp, fontWeight = FontWeight.Medium, color = onAccentColor)
            }
        }
    }
    forget?.let { n ->
        AlertDialog(
            onDismissRequest = { forget = null },
            text = { Text(stringResource(if (n == 0) R.string.murottal_delete_all_confirm else R.string.audio_delete_confirm)) },
            confirmButton = {
                TextButton({
                    if (n == 0) saved.orEmpty().forEach { Audio.delete(c, it.surah) } else Audio.delete(c, n)
                    forget = null; tick++
                }) { Text(stringResource(R.string.audio_delete)) }
            },
            dismissButton = { TextButton({ forget = null }) { Text(stringResource(R.string.audio_cancel)) } },
        )
    }
    if (pickTranslation) {
        val choices = listOf(R.string.translation_follow, R.string.translation_id, R.string.translation_en)
        AlertDialog(
            onDismissRequest = { pickTranslation = false },
            title = { Text(stringResource(R.string.translation_title)) },
            text = {
                Column {
                    choices.forEachIndexed { i, res ->
                        val option = Quran.Tr.entries[i]
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                Quran.setSetting(c, option)
                                translationSetting = option
                                pickTranslation = false
                                thread { QuranWidget.render(c) }
                            }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(option == translationSetting, {
                                Quran.setSetting(c, option)
                                translationSetting = option
                                pickTranslation = false
                                thread { QuranWidget.render(c) }
                            })
                            Text(stringResource(res), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = { TextButton({ pickTranslation = false }) { Text(stringResource(R.string.audio_cancel)) } },
        )
    }
    if (pickReciter) AlertDialog(
        onDismissRequest = { pickReciter = false },
        title = { Text(stringResource(R.string.murottal_set_reciter)) },
        text = {
            Column {
                Reciter.entries.forEach { r ->
                    Row(Modifier.fillMaxWidth().clickable {
                        Audio.setReciter(c, r)
                        MurottalService.instance?.reciterChanged()
                        pickReciter = false
                    }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(r == reciter, {
                            Audio.setReciter(c, r)
                            MurottalService.instance?.reciterChanged()
                            pickReciter = false
                        })
                        Text(r.displayName, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton({ pickReciter = false }) { Text(stringResource(R.string.audio_cancel)) } },
    )
}

/** A playlist the murottal can start from: its name and the surahs in it; [range] lets the user pick the first and last surah. */
private class Playlist(val name: String, val surahs: List<Int>, val range: Boolean = false)

/**
 * "Play murottal" from the Quran tab, as a screen: first the playlists (the whole Quran, Juz Amma, the memorisation
 * packs, a range of surahs), then, inside one, its surahs; tap a surah to play the playlist from it, or the button to
 * play it from the start.
 */
@Composable
fun MurottalLibrary(open: Int?, onOpenPack: (Int?) -> Unit, onBack: () -> Unit, onPlaying: () -> Unit) {
    val c = LocalContext.current
    val surahs = remember { Surahs.all(c) }
    val packs = stringArrayResource(R.array.hafalan_packs)
    val all = stringResource(R.string.murottal_source_all)
    val juzAmma = stringResource(R.string.murottal_source_juzamma)
    val rangeName = stringResource(R.string.murottal_source_range)
    val lists = buildList {
        add(Playlist(all, (1..114).toList())); add(Playlist(juzAmma, (78..114).toList()))
        Hafalan.PACKS.forEachIndexed { p, pack -> add(Playlist(stringResource(R.string.hafalan_pack, p, packs[p]), pack)) }
        add(Playlist(rangeName, emptyList(), range = true))
    }
    var from by rememberSaveable { mutableStateOf("1") }
    var to by rememberSaveable { mutableStateOf("114") }
    BackHandler { if (open != null) onOpenPack(null) else onBack() }
    val cs = MaterialTheme.colorScheme
    val chosen = open?.let { lists.getOrNull(it) }
    if (chosen == null) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onBack) { Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.hafalan_back), Modifier.size(24.dp)) }
                    Text(stringResource(R.string.murottal_play_button), style = MaterialTheme.typography.titleLarge)
                }
            }
            itemsIndexed(lists) { i, l ->
                Row(Modifier.fillMaxWidth().clickable { onOpenPack(i) }.padding(horizontal = 8.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(l.name, style = MaterialTheme.typography.titleMedium)
                        if (!l.range) Text(pluralStringResource(R.plurals.murottal_playlist_count, l.surahs.size, l.surahs.size), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(20.dp), tint = cs.onSurfaceVariant)
                }
                HorizontalDivider()
            }
        }
    } else {
        val a = from.toIntOrNull()?.coerceIn(1, 114) ?: 1
        val b = (to.toIntOrNull()?.coerceIn(1, 114) ?: 114).coerceAtLeast(a)
        val list = if (chosen.range) (a..b).toList() else chosen.surahs
        val title = if (chosen.range) stringResource(R.string.murottal_range_name, a, b) else chosen.name
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ onOpenPack(null) }) { Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.hafalan_back), Modifier.size(24.dp)) }
                    Text(chosen.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (chosen.range) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(from, { from = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f), label = { Text(stringResource(R.string.murottal_range_from)) },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(to, { to = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f), label = { Text(stringResource(R.string.murottal_range_to)) },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
                FilledTonalButton({ Murottal.play(c, list, title); onPlaying() }, Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    Icon(painterResource(R.drawable.ic_play), null, Modifier.size(18.dp))
                    Text(stringResource(R.string.murottal_play_all), Modifier.padding(start = 8.dp))
                }
            }
            itemsIndexed(list, key = { _, s -> s }) { i, s ->
                Row(Modifier.fillMaxWidth().clickable { Murottal.play(c, list, title, i); onPlaying() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("$s", Modifier.width(44.dp), color = cs.primary, style = MaterialTheme.typography.titleMedium)
                    Column(Modifier.weight(1f)) {
                        Text(surahs[s - 1].latin, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.hafalan_verses, Quran.COUNTS[s - 1]), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    Text(surahs[s - 1].ar, fontSize = 20.sp)
                }
                HorizontalDivider()
            }
        }
    }
}
