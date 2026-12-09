package com.kitsuneeesan.ruju

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun names(c: android.content.Context) = Surahs.all(c).filter { it.n in Hafalan.SURAHS }.associate { it.n to it.latin }

/** Juz Amma: all 37 surahs open; each has study mode, practice rounds and a final quiz that earns a ✓. */
@Composable
fun HafalanScreen(onBack: () -> Unit) {
    var surah by remember { mutableIntStateOf(0) }  // 0 = list, -1 = guess the surah, n = surah n
    val context = LocalContext.current
    when (surah) {
        0 -> { BackHandler(onBack = onBack); SurahList(onPick = { surah = it }) }
        -1 -> { BackHandler { surah = 0 }; Frame(stringResource(R.string.hafalan_guess), { surah = 0 }) {
            QuizStep({ Hafalan.tebakSurah(Hafalan.all(context), names(context)) }, { surah = 0 })
        } }
        else -> SurahPage(surah, onBack = { surah = 0 })
    }
}

@Composable
private fun Frame(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onBack) { Text(stringResource(R.string.hafalan_back)) }
            Text(title, Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.titleMedium)
        }
        content()
    }
}

@Composable
private fun SurahList(onPick: (Int) -> Unit) {
    val context = LocalContext.current
    val info = remember { Surahs.all(context).filter { it.n in Hafalan.SURAHS } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(stringResource(R.string.hafalan_title), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.hafalan_hub), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
        }
        item { ListCard(stringResource(R.string.hafalan_guess), stringResource(R.string.hafalan_guess_hint), "", true) { onPick(-1) } }
        item { Text(stringResource(R.string.hafalan_surahs), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp)) }
        itemsIndexed(info) { _, s ->
            ListCard("${s.n}. ${s.latin}", stringResource(R.string.hafalan_verses, s.verses), if (Hafalan.done(context, s.n)) "✓ ${s.ar}" else s.ar, true) { onPick(s.n) }
        }
    }
}

@Composable
private fun SurahPage(n: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    var mode by remember(n) { mutableIntStateOf(0) }  // 0 page, 1 study, 2 sambung, 3 fill, 4 order, 5 final
    var won by remember(n) { mutableStateOf(false) }
    val all = remember { Hafalan.all(context) }
    val a = all.getValue(n)
    val info = remember { Surahs.all(context).first { it.n == n } }
    val parts = remember(n) { Hafalan.parts(a.size) }
    var part by remember(n) { mutableIntStateOf(0) }
    var target by remember(n) { mutableIntStateOf(2) }
    val ap = remember(n, part) { a.slice(parts[part]) }  // the verses being practised
    fun others() = all.filterKeys { it != n }.values.flatten() + a.filterNot { it in ap }
    fun leave() { mode = if (mode in 2..4 && parts.size > 1) 6 else 0 }
    fun open(m: Int) { target = m; if (parts.size > 1) mode = 6 else { part = 0; mode = m } }
    BackHandler { if (mode == 0) onBack() else leave() }
    fun title(name: String) = if (parts.size > 1) "$name · ${parts[part].first + 1}–${parts[part].last + 1}" else name
    when (mode) {
        0 -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("${info.n}. ${info.latin}  ${info.ar}", style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.hafalan_verses, info.verses), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
            }
            item { ListCard(stringResource(R.string.hafalan_study), stringResource(R.string.hafalan_study_hint), "", true) { mode = 1 } }
            item { ListCard(stringResource(R.string.hafalan_sambung), stringResource(R.string.hafalan_sambung_hint), "", true) { open(2) } }
            item { ListCard(stringResource(R.string.hafalan_fill), stringResource(R.string.hafalan_fill_hint), "", true) { open(3) } }
            item { ListCard(stringResource(R.string.hafalan_order), stringResource(R.string.hafalan_order_hint), "", true) { open(4) } }
            item { ListCard(stringResource(R.string.hafalan_exam), stringResource(R.string.hafalan_exam_hint), if (Hafalan.done(context, n)) "✓" else "", true) { won = false; mode = 5 } }
            item { OutlinedButton(onBack, Modifier.fillMaxWidth()) { Text(stringResource(R.string.hafalan_back)) } }
        }
        1 -> Frame(info.latin, { mode = 0 }) { Study(n, a) }
        2 -> Frame(title(info.latin), { leave() }) { QuizStep({ Hafalan.sambung(ap, others(), n = ap.size, ordered = true) }, { leave() }) }
        3 -> Frame(title(info.latin), { leave() }) { QuizStep({ Hafalan.lengkapi(ap, others(), n = ap.size, ordered = true) }, { leave() }) }
        4 -> Frame(title(info.latin), { leave() }) { OrderRound(ap) { leave() } }
        6 -> Frame(info.latin, { mode = 0 }) {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(parts) { i, r ->
                    ListCard(stringResource(R.string.hafalan_part, r.first + 1, r.last + 1), stringResource(when (target) { 2 -> R.string.hafalan_sambung; 3 -> R.string.hafalan_fill; else -> R.string.hafalan_order }), "", true) { part = i; mode = target }
                }
            }
        }
        else -> if (won) Column(Modifier.fillMaxSize().padding(20.dp)) { Done(last = true, onNext = {}, onExit = { mode = 0 }, exitLabel = R.string.hafalan_back) }
        else Frame(info.latin, { mode = 0 }) { QuizStep({ Hafalan.exam(n, all, names(context)) }, { Hafalan.finish(context, n); won = true }) }
    }
}

/** Verse by verse, with downloadable recitation; with "Hide text" on, the Arabic and its transliteration are covered until tapped. */
@Composable
private fun Study(n: Int, a: List<Ayah>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var hide by remember { mutableStateOf(false) }
    val shown = remember { mutableStateListOf<Int>() }
    var ready by remember(n) { mutableStateOf(Audio.ready(context, n, a.size)) }
    var progress by remember(n) { mutableIntStateOf(-1) }  // -1 idle, else verses downloaded
    var failed by remember(n) { mutableStateOf(false) }
    var playing by remember(n) { mutableIntStateOf(-1) }
    DisposableEffect(n) { onDispose { Audio.stop() } }
    fun playFrom(i: Int, chain: Boolean) {
        playing = i
        Audio.play(Audio.file(context, n, i + 1)) { if (chain && i + 1 < a.size) playFrom(i + 1, true) else playing = -1 }
    }
    fun stop() { Audio.stop(); playing = -1 }
    val list = rememberLazyListState()
    // Follow the verse being recited (two header items sit above the verses).
    LaunchedEffect(playing) { if (playing >= 0) list.animateScrollToItem(playing + 2) }
    LazyColumn(Modifier.fillMaxSize(), state = list, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.hafalan_hide), Modifier.weight(1f))
                Switch(hide, { hide = it; shown.clear() })
            }
        }
        item {
            Column(Modifier.fillMaxWidth()) {
                if (!ready) {
                    Button({
                        failed = false; progress = 0
                        scope.launch { if (Audio.download(context, n, a.size) { progress = it }) ready = true else failed = true; progress = -1 }
                    }, Modifier.height(36.dp), enabled = progress < 0, contentPadding = PaddingValues(horizontal = 16.dp)) {
                        Text(if (progress < 0) stringResource(R.string.hafalan_audio_download) else stringResource(R.string.hafalan_audio_downloading, progress, a.size))
                    }
                    if (failed) Text(stringResource(R.string.hafalan_audio_failed), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp))
                } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ if (playing >= 0) stop() else playFrom(0, true) }, Modifier.height(36.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
                        Text(stringResource(if (playing >= 0) R.string.hafalan_audio_stop else R.string.hafalan_audio_play_all))
                    }
                    OutlinedButton({ stop(); Audio.delete(context, n); ready = false }, Modifier.height(36.dp), contentPadding = PaddingValues(horizontal = 16.dp)) { Text(stringResource(R.string.hafalan_audio_delete)) }
                }
                Text(Audio.CREDIT, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            }
        }
        itemsIndexed(a) { i, v ->
            val visible = !hide || i in shown
            Card(Modifier.fillMaxWidth().clickable(enabled = hide) { if (i in shown) shown.remove(i) else shown.add(i) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
                        if (ready) TextButton({ if (playing == i) stop() else playFrom(i, false) }) { Text(if (playing == i) "■" else "▶", fontSize = 20.sp) }
                    }
                    if (visible) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(v.text, fontSize = 28.sp, lineHeight = 50.sp, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                        }
                        Text(v.latin, fontStyle = FontStyle.Italic, modifier = Modifier.padding(top = 8.dp))
                    } else Text(stringResource(R.string.hafalan_tap), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
                    Text(v.meaning, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

/** The verses in order, each cut into pieces; tap the pieces in the right order. The translation is the clue. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrderRound(a: List<Ayah>, onDone: () -> Unit) {
    val rounds = remember(a) { a.filter { it.words.size >= 2 } }
    var index by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        if (index >= rounds.size) {
            Text("✓", fontSize = 64.sp, modifier = Modifier.padding(top = 60.dp))
            Button(onDone, Modifier.fillMaxWidth().padding(top = 16.dp)) { Text(stringResource(R.string.learn_finish)) }
            return@Column
        }
        val v = rounds[index]
        val correct = remember(index) { Hafalan.chunks(v) }
        val latin = remember(index) { Hafalan.latinChunks(v) }
        val order = remember(index) { correct.indices.shuffled() }  // chip -> index in correct
        var placed by remember(index) { mutableStateOf(listOf<Int>()) }  // positions in order
        var wrong by remember(index) { mutableStateOf<Int?>(null) }
        Text(stringResource(R.string.learn_quiz, index + 1, rounds.size), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.hafalan_order_prompt), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
        Text(v.meaning, Modifier.padding(vertical = 12.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            FlowRow(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                placed.forEach { pos ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(correct[order[pos]], fontSize = 26.sp, color = RIGHT)
                        if (latin[order[pos]].isNotEmpty()) Text(latin[order[pos]], fontSize = 13.sp, fontStyle = FontStyle.Italic, color = RIGHT)
                    }
                }
            }
            FlowRow(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                order.forEachIndexed { pos, ci ->
                    if (pos !in placed) OutlinedButton(
                        onClick = { if (ci == placed.size) { placed = placed + pos; wrong = null } else wrong = pos },
                        border = BorderStroke(if (wrong == pos) 3.dp else 1.dp, if (wrong == pos) WRONG else MaterialTheme.colorScheme.outline),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(correct[ci], fontSize = 24.sp)
                            if (latin[ci].isNotEmpty()) Text(latin[ci], fontSize = 13.sp, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        if (placed.size == order.size) Button({ index++ }, Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Text(stringResource(if (index + 1 == rounds.size) R.string.learn_finish else R.string.learn_next))
        }
    }
}
