package com.kitsuneeesan.ruju

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/** What the player is doing, in a few words: why it stopped, that it is loading, or the reciter. */
@Composable
private fun status() = Murottal.message ?: if (Murottal.loading) stringResource(R.string.murottal_loading) else stringResource(R.string.murottal_reciter)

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
    FilledTonalIconButton({ Murottal.toggle(c) }, Modifier.size(box)) {
        if (Murottal.loading) CircularProgressIndicator(Modifier.size(size), strokeWidth = 2.dp)
        else Icon(painterResource(if (Murottal.playing) R.drawable.ic_pause else R.drawable.ic_play),
            stringResource(if (Murottal.playing) R.string.murottal_pause else R.string.murottal_play), Modifier.size(size))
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
        Modifier.fillMaxWidth().pointerInput(Unit) {
            detectVerticalDragGestures(onDragEnd = { if (drag > 80f && !Murottal.playing) Murottal.close(c); drag = 0f }) { _, dy -> drag += dy }
        },
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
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

/**
 * The full player: the surah's names with room around them, the verse being recited (small, optional), a slider over
 * its verses, shuffle · previous · play/pause · next · repeat, the sleep timer and "download queue", and the audio
 * credit. Swipe sideways over the names to change surah.
 */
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
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth()) {
            IconButton(onClose) { Icon(painterResource(R.drawable.ic_expand_more), stringResource(R.string.murottal_collapse), Modifier.size(24.dp)) }
            Spacer(Modifier.weight(1f))
            IconButton(onQueue) { Icon(painterResource(R.drawable.ic_queue), stringResource(R.string.murottal_queue), Modifier.size(24.dp)) }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().pointerInput(s) {
                var dx = 0f
                detectHorizontalDragGestures(onDragEnd = { if (dx < -120f) Murottal.nextSurah(c) else if (dx > 120f) Murottal.prevSurah(c); dx = 0f }) { _, d -> dx += d }
            },
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(info.ar, style = MaterialTheme.typography.headlineMedium)
            Text(info.latin, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleMedium)
            Text("${info.meaning} · " + stringResource(R.string.hafalan_verses, count), Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            val ayah = Murottal.pos.ayah
            val text = if (ayah == 0) BISMILLAH else verses?.optJSONArray("ayat")?.optJSONObject(ayah - 1)?.optJSONArray("w")?.let { w ->
                List(w.length()) { w.getJSONArray(it).getString(0) }.joinToString(" ")
            }
            if (Murottal.showText && text != null) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(text, Modifier.fillMaxWidth().padding(top = 28.dp, start = 12.dp, end = 12.dp), fontSize = 20.sp, lineHeight = 34.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, color = cs.onSurfaceVariant)
                }
            }
            Text(where(ayah), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelLarge, color = cs.primary)
        }
        // Over the verses of the surah (one file per verse), not seconds: slide to a verse.
        Slider(drag ?: Murottal.pos.ayah.toFloat(), { drag = it }, Modifier.fillMaxWidth(), enabled = count > first,
            valueRange = first.toFloat()..count.toFloat(), steps = (count - first - 1).coerceAtLeast(0),
            onValueChangeFinished = { drag?.let { Murottal.seekAyah(c, it.roundToInt()) }; drag = null })
        Row(Modifier.fillMaxWidth()) {
            Text("${drag?.roundToInt() ?: Murottal.pos.ayah} / $count", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.murottal_queue_of, Murottal.name), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Murottal.message?.let { Text(it, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = cs.error, textAlign = TextAlign.Center) }
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton({ Murottal.toggleShuffle(c) }) {
                Icon(painterResource(R.drawable.ic_shuffle), stringResource(R.string.murottal_shuffle), Modifier.size(24.dp),
                    tint = if (Murottal.shuffle) cs.primary else cs.onSurfaceVariant)
            }
            Skip(R.drawable.ic_skip_previous, R.string.murottal_prev, 48.dp, 24.dp, { Murottal.prev(c) }, { Murottal.prevSurah(c) })
            PlayPause(48.dp, 24.dp)
            Skip(R.drawable.ic_skip_next, R.string.murottal_next, 48.dp, 24.dp, { Murottal.next(c) }, { Murottal.nextSurah(c) })
            IconButton({ Murottal.cycleRepeat(c) }) {
                val r = Murottal.repeat
                Icon(painterResource(if (r == Repeat.SURAH) R.drawable.ic_repeat_one else R.drawable.ic_repeat),
                    stringResource(when (r) { Repeat.OFF -> R.string.murottal_repeat_off; Repeat.QUEUE -> R.string.murottal_repeat_queue; Repeat.SURAH -> R.string.murottal_repeat_surah }),
                    Modifier.size(24.dp), tint = if (r == Repeat.OFF) cs.onSurfaceVariant else cs.primary)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton({ timerDialog = true }) {
                Icon(painterResource(R.drawable.ic_timer), null, Modifier.size(18.dp))
                Text(timerLabel(), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium)
            }
            val dl = Murottal.queueDownload
            TextButton({ Murottal.downloadQueue(c) }, enabled = dl == null) {
                Icon(painterResource(R.drawable.ic_download), null, Modifier.size(18.dp))
                Text(if (dl != null) stringResource(R.string.murottal_downloading, dl.first * 100 / dl.second.coerceAtLeast(1)) else stringResource(R.string.murottal_download_queue),
                    Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium)
            }
        }
        Text(Audio.CREDIT, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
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

/** The player's settings, and the downloaded recitations (shared with the reader and Juz Amma) with their sizes. */
@Composable
fun MurottalSettingsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val c = LocalContext.current
    val surahs = remember { Surahs.all(c) }
    var tick by remember { mutableIntStateOf(0) }
    val saved by produceState<List<Saved>?>(null, tick) {
        value = withContext(Dispatchers.IO) {
            File(c.filesDir, "audio/${Audio.RECITER}").listFiles().orEmpty().mapNotNull { d ->
                val n = d.name.toIntOrNull()?.takeIf { it in 1..114 } ?: return@mapNotNull null
                val files = d.listFiles { f -> f.name.endsWith(".mp3") && f.length() > 0 }.orEmpty()
                if (files.isEmpty()) null else Saved(n, files.size, files.sumOf { it.length() })
            }.sortedBy { it.surah }
        }
    }
    var forget by remember { mutableStateOf<Int?>(null) }  // a surah, or 0 for all
    val cs = MaterialTheme.colorScheme
    @Composable fun Toggle(title: Int, hint: Int?, on: Boolean, set: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth().clickable { set(!on) }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
                hint?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
            }
            Switch(on, set)
        }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.hafalan_back), Modifier.size(24.dp)) }
                Text(stringResource(R.string.murottal_settings), style = MaterialTheme.typography.titleLarge)
            }
            Toggle(R.string.murottal_set_basmala, R.string.murottal_set_basmala_hint, Murottal.basmala) { Murottal.setBasmala(c, it); MurottalService.instance?.queueChanged() }
            Toggle(R.string.murottal_set_wifi, null, Murottal.wifiOnly) { Murottal.setWifiOnly(c, it) }
            Toggle(R.string.murottal_set_only, R.string.murottal_set_only_hint, Murottal.onlyDownloaded) { Murottal.setOnlyDownloaded(c, it); MurottalService.instance?.queueChanged() }
            Toggle(R.string.murottal_set_text, null, Murottal.showText) { Murottal.setShowText(c, it) }
            HorizontalDivider(Modifier.padding(top = 8.dp))
            val list = saved
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.murottal_downloads), style = MaterialTheme.typography.titleMedium)
                    Text(if (list == null) "…" else stringResource(R.string.murottal_downloads_total, Formatter.formatShortFileSize(c, list.sumOf { it.bytes })),
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                if (!list.isNullOrEmpty()) TextButton({ forget = 0 }) { Text(stringResource(R.string.murottal_delete_all)) }
            }
        }
        items(saved.orEmpty(), key = { it.surah }) { d ->
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${d.surah}. ${surahs[d.surah - 1].latin}", style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.murottal_downloaded_verses, d.files, Quran.COUNTS[d.surah - 1], Formatter.formatShortFileSize(c, d.bytes)),
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                IconButton({ forget = d.surah }) { Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.audio_delete), Modifier.size(20.dp), tint = cs.onSurfaceVariant) }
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
}

/** A playlist the murottal can start from: its name and the surahs in it; [range] lets the user pick the first and last surah. */
private class Playlist(val name: String, val surahs: List<Int>, val range: Boolean = false)

/**
 * "Play murottal" from the Quran tab, as a screen: first the playlists (the whole Quran, Juz Amma, the memorisation
 * packs, a range of surahs), then, inside one, its surahs; tap a surah to play the playlist from it, or the button to
 * play it from the start.
 */
@Composable
fun MurottalLibrary(onBack: () -> Unit, onPlaying: () -> Unit) {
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
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    var from by rememberSaveable { mutableStateOf("1") }
    var to by rememberSaveable { mutableStateOf("114") }
    BackHandler { if (open != null) open = null else onBack() }
    val cs = MaterialTheme.colorScheme
    val chosen = open?.let { lists[it] }
    if (chosen == null) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onBack) { Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.hafalan_back), Modifier.size(24.dp)) }
                    Text(stringResource(R.string.murottal_play_button), style = MaterialTheme.typography.titleLarge)
                }
            }
            itemsIndexed(lists) { i, l ->
                Row(Modifier.fillMaxWidth().clickable { open = i }.padding(horizontal = 8.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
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
                    IconButton({ open = null }) { Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.hafalan_back), Modifier.size(24.dp)) }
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
