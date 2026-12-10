package com.kitsuneeesan.ruju

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.concurrent.thread

private const val BISMILLAH = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"

/** Surah list: search, last-read shortcut, offline badges and "save all". */
@Composable
fun QuranScreen(onOpen: (Int, Int) -> Unit) {
    val context = LocalContext.current
    val surahs = remember { Surahs.all(context) }
    var query by remember { mutableStateOf("") }
    var savedTick by remember { mutableIntStateOf(0) }
    val saved = remember(savedTick) { surahs.filter { Quran.isSaved(context, it.n) }.map { it.n }.toSet() }
    var progress by remember { mutableIntStateOf(-1) } // -1 idle, else surahs saved so far
    val last = remember { Surahs.lastRead(context) }
    val shown = surahs.filter {
        query.isBlank() || it.latin.contains(query, true) || it.meaning.contains(query, true) || it.ar.contains(query) || it.n.toString() == query.trim()
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            Text(stringResource(R.string.nav_quran), style = MaterialTheme.typography.headlineLarge)
            if (last != null) {
                Card(Modifier.fillMaxWidth().padding(top = 12.dp).clickable { onOpen(last.first, last.second) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.quran_continue), color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("${surahs[last.first - 1].latin} · " + stringResource(R.string.quran_ayah, last.second),
                            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(top = 12.dp), singleLine = true, label = { Text(stringResource(R.string.quran_search)) })
            OutlinedButton(
                onClick = {
                    if (progress >= 0) return@OutlinedButton
                    progress = saved.size
                    thread {
                        var done = 0
                        for (n in 1..114) {
                            if (!Quran.isSaved(context, n)) runCatching { Quran.surah(context, n) }
                            done++
                        }
                        progress = -1
                        savedTick++
                    }
                },
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
            ) { Text(if (progress >= 0) stringResource(R.string.quran_downloading) else stringResource(R.string.quran_download_all, saved.size)) }
        }
        items(shown, key = { it.n }) { s ->
            Row(Modifier.fillMaxWidth().clickable { onOpen(s.n, 1) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${s.n}", Modifier.padding(end = 14.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                Column(Modifier.weight(1f)) {
                    Text(s.latin + if (s.n in saved) "  ✓" else "", style = MaterialTheme.typography.titleMedium)
                    Text(s.meaning + " · " + stringResource(R.string.quran_surah_info, s.verses, stringResource(if (s.meccan) R.string.quran_meccan else R.string.quran_medinan)),
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(s.ar, fontSize = 22.sp)
            }
            HorizontalDivider()
        }
    }
}

/** A surah, verse by verse; remembers where you stopped. */
@Composable
fun ReaderScreen(surah: Int, startAyah: Int, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val info = remember(surah) { Surahs.all(context)[surah - 1] }
    var size by remember { mutableIntStateOf(Surahs.arabicSize(context)) }
    var attempt by remember { mutableIntStateOf(0) }
    val data by produceState<Result<JSONObject>?>(null, surah, attempt) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { Quran.surah(context, surah) } }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onBack) { Text("‹") }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(info.latin, style = MaterialTheme.typography.titleMedium)
                Text(info.meaning, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = { size = (size - 3).coerceAtLeast(20); Surahs.setArabicSize(context, size) }) { Text("A−") }
            OutlinedButton(onClick = { size = (size + 3).coerceAtMost(44); Surahs.setArabicSize(context, size) }, Modifier.padding(start = 6.dp)) { Text("A+") }
        }
        HorizontalDivider()
        val result = data
        when {
            result == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { Text("…") }
            result.isFailure -> Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Text(stringResource(R.string.quran_load_failed), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { attempt++ }, Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.retry)) }
            }
            else -> Verses(surah, result.getOrThrow(), startAyah, size)
        }
    }
}

@Composable
private fun Verses(surah: Int, data: JSONObject, startAyah: Int, arabicSize: Int) {
    val context = LocalContext.current
    val ayat = data.getJSONArray("ayat")
    val bismillah = surah != 1 && surah != 9 // Al-Fatihah counts it as verse 1; At-Tawbah has none
    val offset = if (bismillah) 1 else 0
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (offset + startAyah - 1).coerceIn(0, offset + ayat.length() - 1))
    LaunchedEffect(list) {
        snapshotFlow { list.firstVisibleItemIndex }.collect { Surahs.setLastRead(context, surah, (it - offset + 1).coerceIn(1, ayat.length())) }
    }
    val audio = rememberSurahAudio(surah, ayat.length())
    LaunchedEffect(surah) { Streak.record(context) }
    // Follow the verse being recited.
    LaunchedEffect(audio.playing) { if (audio.playing >= 0) list.animateScrollToItem(offset + audio.playing) }
    // Above the list: hidden while the user scrolls down, back on scrolling up. Auto-scroll during playback doesn't hide it.
    var showAudio by remember { mutableStateOf(true) }
    val hideOnScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -1f) showAudio = false else if (available.y > 1f) showAudio = true
                return Offset.Zero
            }
        }
    }
    AnimatedVisibility(showAudio, enter = expandVertically(), exit = shrinkVertically()) {
        Column {
            AudioControls(audio, Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp))
        }
    }
    // No top padding: it would show the previous verse's last line under the audio card when a verse scrolls to the top.
    LazyColumn(Modifier.fillMaxSize().nestedScroll(hideOnScroll), list, contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
        if (bismillah) item { Text(BISMILLAH, Modifier.fillMaxWidth().padding(bottom = 16.dp), fontSize = (arabicSize + 2).sp, textAlign = TextAlign.Center, lineHeight = (arabicSize * 2).sp) }
        items(ayat.length()) { i ->
            val v = ayat.getJSONObject(i)
            val words = v.getJSONArray("w")
            val arabic = List(words.length()) { words.getJSONArray(it).getString(0) }.joinToString(" ")
            val latin = List(words.length()) { words.getJSONArray(it).getString(1) }.joinToString(" ")
            Column(Modifier.padding(vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    PlayButton(audio, i, chain = true)
                }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(arabic, Modifier.fillMaxWidth().padding(top = 4.dp), fontSize = arabicSize.sp, lineHeight = (arabicSize * 1.8f).sp, textAlign = TextAlign.Start)
                }
                Text(latin, Modifier.padding(top = 6.dp), fontSize = 13.sp, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(v.getString("id"), Modifier.padding(top = 4.dp), fontSize = 15.sp)
            }
            HorizontalDivider()
        }
    }
}
