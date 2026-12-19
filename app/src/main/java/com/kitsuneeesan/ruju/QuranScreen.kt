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
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.width
import kotlin.concurrent.thread

internal const val BISMILLAH = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"

/**
 * Surah list: search, last-read shortcut, offline badges and "save all". "Play murottal" starts the player on a
 * chosen set of surahs; holding a surah offers to play it, play it next or add it to the queue.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuranScreen(onOpen: (Int, Int) -> Unit, onPlayer: () -> Unit) {
    val context = LocalContext.current
    val surahs = remember { Surahs.all(context) }
    var query by remember { mutableStateOf("") }
    var savedTick by remember { mutableIntStateOf(0) }
    val saved = remember(savedTick) { surahs.filter { Quran.isSaved(context, it.n) }.map { it.n }.toSet() }
    var progress by remember { mutableIntStateOf(-1) } // -1 idle, else surahs saved so far
    val last = remember { Surahs.lastRead(context) }
    var sources by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<Int?>(null) }
    var jump by remember { mutableStateOf(false) }
    // "2:255" or "2 255" in the search box: that verse of that surah.
    val typed = remember(query) { Regex("""^\s*(\d{1,3})\s*[:\s.]\s*(\d{1,3})\s*$""").find(query)?.destructured?.let { (s, a) ->
        s.toInt().takeIf { it in 1..114 }?.let { n -> a.toInt().takeIf { it in 1..Quran.COUNTS[n - 1] }?.let { n to it } } } }
    val shown = surahs.filter {
        query.isBlank() || it.latin.contains(query, true) || it.meaning.contains(query, true) || it.ar.contains(query) || it.n.toString() == query.trim()
    }
    if (jump) JumpDialog(surahs, onOpen = { s, a -> jump = false; onOpen(s, a) }, onDismiss = { jump = false })
    if (sources) {
        Box(Modifier.fillMaxSize().padding(bottom = LocalDockPadding.current)) {
            MurottalLibrary(onBack = { sources = false }, onPlaying = { sources = false; onPlayer() })
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 20.dp + LocalDockPadding.current), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.nav_quran), Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
                TextButton({ jump = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)) { Text("#", style = MaterialTheme.typography.titleLarge) }
                androidx.compose.material3.IconButton({ sources = true }) {
                    Icon(painterResource(R.drawable.ic_play), stringResource(R.string.murottal_play_button), Modifier.size(22.dp))
                }
            }
            // Where you were, as one quiet line.
            if (last != null) Text(stringResource(R.string.quran_continue) + " · ${surahs[last.first - 1].latin} " + stringResource(R.string.quran_ayah, last.second) + " ›",
                Modifier.fillMaxWidth().clickable { onOpen(last.first, last.second) }.padding(vertical = 10.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.quran_search)) })
            typed?.let { (n, a) ->
                Text("${surahs[n - 1].latin} " + stringResource(R.string.quran_ayah, a) + " ›", Modifier.fillMaxWidth().clickable { onOpen(n, a) }.padding(vertical = 10.dp),
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            TextButton(
                onClick = {
                    if (progress >= 0) return@TextButton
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
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            ) { Text(if (progress >= 0) stringResource(R.string.quran_downloading) else stringResource(R.string.quran_download_all, saved.size), style = MaterialTheme.typography.labelMedium) }
        }
        items(shown, key = { it.n }) { s ->
            Box {
                Row(Modifier.fillMaxWidth().combinedClickable(onClick = { onOpen(s.n, 1) }, onLongClick = { menu = s.n }).padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("${s.n}", Modifier.width(40.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    Column(Modifier.weight(1f)) {
                        Text(s.latin + if (s.n in saved) "  ✓" else "", style = MaterialTheme.typography.bodyLarge,
                            color = if (Murottal.surah == s.n) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                        Text(s.meaning + " · ${s.verses}",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(s.ar, fontSize = 20.sp)
                }
                DropdownMenu(menu == s.n, { menu = null }) {
                    DropdownMenuItem({ Text(stringResource(R.string.murottal_menu_play)) }, { menu = null; Murottal.play(context, listOf(s.n), s.latin) })
                    DropdownMenuItem({ Text(stringResource(R.string.murottal_menu_next)) }, { menu = null; Murottal.playNext(context, s.n, s.latin) })
                    DropdownMenuItem({ Text(stringResource(R.string.murottal_menu_add)) }, { menu = null; Murottal.add(context, s.n, s.latin) })
                }
            }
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
    var jumpDialog by remember { mutableStateOf(false) }
    var jumpTo by remember { mutableStateOf<Int?>(null) }
    val data by produceState<Result<JSONObject>?>(null, surah, attempt) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { Quran.surah(context, surah) } }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.IconButton(onBack) { Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.hafalan_back), Modifier.size(24.dp)) }
            Column(Modifier.weight(1f)) {
                Text(info.latin, style = MaterialTheme.typography.titleMedium)
                Text(info.meaning, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val tight = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)
            TextButton({ jumpDialog = true }, contentPadding = tight) { Text("#") }
            TextButton({ size = (size - 3).coerceAtLeast(20); Surahs.setArabicSize(context, size) }, contentPadding = tight) { Text("A−") }
            TextButton({ size = (size + 3).coerceAtMost(44); Surahs.setArabicSize(context, size) }, contentPadding = tight) { Text("A+") }
        }
        val result = data
        when {
            result == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { Text("…") }
            result.isFailure -> Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Text(stringResource(R.string.quran_load_failed), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { attempt++ }, Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.retry)) }
            }
            else -> Verses(surah, result.getOrThrow(), startAyah, size, jumpTo) { jumpTo = null }
        }
    }
    if (jumpDialog) VerseJumpDialog(info.latin, Quran.COUNTS[surah - 1], onJump = { jumpDialog = false; jumpTo = it }, onDismiss = { jumpDialog = false })
}

@Composable
private fun Verses(surah: Int, data: JSONObject, startAyah: Int, arabicSize: Int, jumpTo: Int?, onJumped: () -> Unit) {
    val context = LocalContext.current
    val lang = remember { Quran.lang(context) }
    val ayat = data.getJSONArray("ayat")
    val bismillah = surah != 1 && surah != 9 // Al-Fatihah counts it as verse 1; At-Tawbah has none
    // The audio card is the first item, so it shows only at the very top; then the bismillah, then the verses.
    val offset = if (bismillah) 2 else 1
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (offset + startAyah - 1).coerceIn(0, offset + ayat.length() - 1))
    LaunchedEffect(list) {
        snapshotFlow { list.firstVisibleItemIndex }.collect { Surahs.setLastRead(context, surah, (it - offset + 1).coerceIn(1, ayat.length())) }
    }
    val audio = rememberSurahAudio(surah, ayat.length())
    LaunchedEffect(surah) { Streak.record(context) }
    // Follow the verse being recited.
    LaunchedEffect(audio.playing) { if (audio.playing >= 0) list.animateScrollToItem(offset + audio.playing) }
    LaunchedEffect(jumpTo) { jumpTo?.let { list.scrollToItem(offset + it - 1); onJumped() } }
    LazyColumn(Modifier.fillMaxSize(), list, contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
        item {
            AudioControls(audio, Modifier.padding(top = 10.dp, bottom = 10.dp)) {
                // On to the murottal from the verse playing, or the one at the top of the screen.
                val ayah = if (audio.playing >= 0) audio.playing + 1 else (list.firstVisibleItemIndex - offset + 1).coerceIn(1, ayat.length())
                Murottal.play(context, listOf(surah), Surahs.all(context)[surah - 1].latin, 0, ayah)
            }
        }
        if (bismillah) item { Text(BISMILLAH, Modifier.fillMaxWidth().padding(bottom = 16.dp), fontSize = (arabicSize + 2).sp, textAlign = TextAlign.Center, lineHeight = (arabicSize * 2).sp) }
        items(ayat.length()) { i ->
            val v = ayat.getJSONObject(i)
            val words = v.getJSONArray("w")
            val arabic = List(words.length()) { words.getJSONArray(it).getString(0) }.joinToString(" ")
            val latin = List(words.length()) { words.getJSONArray(it).getString(1) }.joinToString(" ")
            Column(Modifier.padding(vertical = 14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    PlayButton(audio, i, chain = true)
                }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(arabic, Modifier.fillMaxWidth().padding(top = 4.dp), fontSize = arabicSize.sp, lineHeight = (arabicSize * 1.8f).sp, textAlign = TextAlign.Start)
                }
                Text(latin, Modifier.padding(top = 8.dp), fontSize = 12.sp, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Quran.translation(v, lang), Modifier.padding(top = 6.dp), fontSize = 14.sp)
            }
        }
    }
}

/** Go straight to a verse: the surah (its number) and the verse, checked against the surah's length. */
@Composable
private fun JumpDialog(surahs: List<SurahInfo>, onOpen: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    var surah by remember { mutableStateOf("") }
    var ayah by remember { mutableStateOf("1") }
    val n = surah.toIntOrNull()?.takeIf { it in 1..114 }
    val a = ayah.toIntOrNull()
    val ok = n != null && a != null && a in 1..Quran.COUNTS[n - 1]
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.quran_jump)) },
        text = {
            Column {
                OutlinedTextField(surah, { surah = it.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.quran_jump_surah)) },
                    supportingText = { Text(n?.let { "${surahs[it - 1].latin} · " + stringResource(R.string.hafalan_verses, Quran.COUNTS[it - 1]) } ?: "1–114") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                OutlinedTextField(ayah, { ayah = it.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true,
                    label = { Text(stringResource(R.string.quran_jump_ayah)) }, isError = n != null && !ok,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
            }
        },
        confirmButton = { TextButton({ onOpen(n!!, a!!) }, enabled = ok) { Text(stringResource(R.string.quran_jump_go)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.audio_cancel)) } },
    )
}

/** Jump to a verse of the surah being read. */
@Composable
private fun VerseJumpDialog(name: String, count: Int, onJump: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val a = text.toIntOrNull()
    val ok = a != null && a in 1..count
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.quran_jump)) },
        text = {
            OutlinedTextField(text, { text = it.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth(), singleLine = true, isError = text.isNotEmpty() && !ok,
                label = { Text(stringResource(R.string.quran_jump_ayah)) },
                supportingText = { Text("$name · " + stringResource(R.string.hafalan_verses, count)) },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
        },
        confirmButton = { TextButton({ onJump(a!!) }, enabled = ok) { Text(stringResource(R.string.quran_jump_go)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.audio_cancel)) } },
    )
}
