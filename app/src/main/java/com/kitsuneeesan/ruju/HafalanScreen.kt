package com.kitsuneeesan.ruju

import org.json.JSONObject
import org.json.JSONArray
import androidx.compose.foundation.layout.Spacer
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.core.content.ContextCompat
import androidx.compose.runtime.collectAsState
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.content.pm.PackageManager
import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.toMutableStateList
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
fun HafalanScreen(onBack: () -> Unit, initialSurah: Int = 0) {
    var surah by remember(initialSurah) { mutableIntStateOf(initialSurah) }  // 0 = list, -1 = guess the surah, -2 = today's review, n = surah n
    val context = LocalContext.current
    when (surah) {
        0 -> { BackHandler(onBack = onBack); SurahList(onPick = { surah = it }) }
        -1 -> { BackHandler { surah = 0 }
            var latin by remember { mutableStateOf(Hafalan.latin(context)) }
            QuizStep({ Hafalan.tebakSurah(Hafalan.all(context), names(context)) }, { surah = 0 }, { surah = 0 }, stringResource(R.string.hafalan_guess),
                latin = latin, onLatin = { latin = it; Hafalan.setLatin(context, it) },
                aside = { q, option, _ -> if (option == null && q.surah > 0) VerseRunSound(q.surah, q.verse, q.prompt.lines().size) })
        }
        // Today's review: the due verses, recited from memory; each rating moves that verse's next review.
        -2 -> { BackHandler { surah = 0 }; Frame(stringResource(R.string.hafalan_review)) {
            val due = remember { Murajaah.due(context).map { it.surah to it.verse } }
            Recite(due, Hafalan.all(context), names(context), remember { Hafalan.latin(context) },
                onRate = { s, v, r -> Murajaah.rate(context, s, v, r); Streak.record(context) },
                onEnd = { R.string.hafalan_review_done }, onExit = { surah = 0 })
        } }
        else -> SurahPage(surah, onBack = { if (initialSurah > 0 && surah == initialSurah) onBack() else surah = 0 })
    }
}

@Composable
private fun Frame(title: String?, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(start = 24.dp, top = 16.dp, end = 24.dp, bottom = 24.dp)) {
        title?.let { Text(it, Modifier.fillMaxWidth().padding(bottom = 12.dp), style = MaterialTheme.typography.titleMedium) }
        content()
    }
}

@Composable
private fun SurahList(onPick: (Int) -> Unit) {
    val context = LocalContext.current
    val info = remember { Surahs.all(context).associateBy { it.n } }
    val packs = stringArrayResource(R.array.hafalan_packs)
    val notes = stringArrayResource(R.array.hafalan_pack_notes)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(stringResource(R.string.hafalan_title), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.hafalan_hub), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
        }
        // Today's review, once some surah has its ✓.
        if (Hafalan.SURAHS.any { Hafalan.done(context, it) }) item {
            val due = remember { Murajaah.due(context).size }
            ListCard(stringResource(R.string.hafalan_review), if (due > 0) stringResource(R.string.hafalan_review_due, due) else stringResource(R.string.hafalan_review_none), "", due > 0) { onPick(-2) }
        }
        item { ListCard(stringResource(R.string.hafalan_guess), stringResource(R.string.hafalan_guess_hint), "", true) { onPick(-1) } }
        Hafalan.PACKS.forEachIndexed { p, pack ->
            item(key = "pack$p") {
                val done = pack.count { Hafalan.done(context, it) }
                Column(Modifier.padding(top = 12.dp)) {
                    val title = if (p == 0) packs[p] else stringResource(R.string.hafalan_pack, p, packs[p])
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        // The whole pack as a murottal queue.
                        IconButton({ Murottal.play(context, pack, title) }, Modifier.size(40.dp)) {
                            Icon(painterResource(R.drawable.ic_play), stringResource(R.string.murottal_play_pack), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (notes[p].isNotEmpty()) Text(notes[p], style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                    LinearProgressIndicator({ done.toFloat() / pack.size }, Modifier.fillMaxWidth().padding(top = 10.dp).height(4.dp).clip(RoundedCornerShape(2.dp)), drawStopIndicator = {})
                    Text(stringResource(R.string.hafalan_pack_progress, done, pack.size), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
            }
            items(pack, key = { it }) { n ->
                val s = info.getValue(n)
                ListCard("${s.n}. ${s.latin}", stringResource(R.string.hafalan_verses, s.verses), if (Hafalan.done(context, s.n)) "✓ ${s.ar}" else s.ar, true) { onPick(s.n) }
            }
        }
    }
}

@Composable
private fun SurahPage(n: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    var mode by remember(n) { mutableIntStateOf(0) }  // 0 page, 1 study, 2 sambung, 3 fill, 4 order, 5 final, 6 parts, 7 whole-surah sambung, 8 recite
    var won by remember(n) { mutableStateOf(false) }
    var examScore by remember(n) { mutableStateOf(0 to 0) }
    val all = remember { Hafalan.all(context) }
    val a = all.getValue(n)
    val info = remember { Surahs.all(context).first { it.n == n } }
    val parts = remember(n) { Hafalan.parts(a.size) }
    var part by remember(n) { mutableIntStateOf(0) }
    val audio = rememberSurahAudio(n, a.size)
    var target by remember(n) { mutableIntStateOf(2) }
    var latin by remember { mutableStateOf(Hafalan.latin(context)) }
    fun setLatin(l: Latin) { latin = l; Hafalan.setLatin(context, l) }
    val ap = remember(n, part) { a.slice(parts[part]) }  // the verses being practised
    val otherSurahs = remember(n) { all.filterKeys { it != n }.values.flatten() }
    fun others() = otherSurahs + a.filterNot { it in ap }
    fun leave() { mode = if ((mode in 2..4 || mode == 7) && parts.size > 1) 6 else 0 }
    fun open(m: Int) { target = m; if (parts.size > 1) mode = 6 else { part = 0; mode = m } }
    BackHandler { if (mode == 0) onBack() else leave() }
    // Whatever was playing belongs to the screen being left (back, Finish, or out of Study).
    DisposableEffect(mode, part) { onDispose { audio.stop() } }
    fun title(name: String) = if (parts.size > 1) "$name · ${parts[part].first + 1}–${parts[part].last + 1}" else name
    when (mode) {
        0 -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("${info.n}. ${info.latin}  ${info.ar}", style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.hafalan_verses, info.verses), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
            }
            item { LatinPicker(latin, ::setLatin) }
            item { ListCard(stringResource(R.string.hafalan_study), stringResource(R.string.hafalan_study_hint), "", true) { mode = 1 } }
            item { ListCard(stringResource(R.string.hafalan_sambung), stringResource(R.string.hafalan_sambung_hint), "", true) { open(2) } }
            item { ListCard(stringResource(R.string.hafalan_fill), stringResource(R.string.hafalan_fill_hint), "", true) { open(3) } }
            item { ListCard(stringResource(R.string.hafalan_order), stringResource(R.string.hafalan_order_hint), "", true) { open(4) } }
            item { ListCard(stringResource(R.string.hafalan_setor), stringResource(R.string.hafalan_setor_hint), if (Hafalan.recited(context, n) || Hafalan.done(context, n)) "✓" else "", true) { mode = 8 } }
            item { ListCard(stringResource(R.string.hafalan_exam), stringResource(R.string.hafalan_exam_hint), if (Hafalan.examPassed(context, n) || Hafalan.done(context, n)) "✓" else "", true) { won = false; mode = 5 } }
        }
        1 -> Frame(info.latin) { Study(n, a, audio) }
        // Continue the verse: the verse shown plays as the question opens; once picked, the correct next verse plays (replay icon on the green option).
        // Questions are asked over the whole surah, so a verse that recurs elsewhere in it is told apart; q.verse is the answer's index.
        // A part after the first starts from the previous part's last verse; 7 is every verse of the surah in order, without the ending.
        2, 7 -> {
            val whole = mode == 7
            val end = if (whole) a.size - 1 else parts[part].last
            QuizStep({ if (whole) Hafalan.sambung(a, otherSurahs, n = a.size, ordered = true) else Hafalan.sambungAt(a, otherSurahs, Hafalan.partVerses(a.size, part)) },
                { if (!whole) Hafalan.finishPart(context, n, part); Streak.record(context); leave() }, { leave() },
                stringResource(R.string.hafalan_sambung) + " · " + if (whole) info.latin else title(info.latin),
            // A prompt of two lines (a recurring verse with the one before it) plays both.
            onShow = { q -> val lines = q.prompt.lines().size; if (audio.ready) audio.play(q.verse - lines, lines > 1, q.verse - 1) },
            // A right pick moves on by itself: the next question opens with this very verse. Only the last one has no next.
            onPick = { q, right ->
                if (!right) Murajaah.mistake(context, n, q.verse)
                if (audio.ready && (!right || q.verse == end)) audio.play(q.verse, false)
            },
            autoNext = true,
            holdOutro = { snapshotFlow { audio.playing }.first { it < 0 } },
            outro = if (whole) null else { finish -> WholePassage(ap, parts[part].first, audio, latin != Latin.NEVER, finish) },
            latin = latin, onLatin = ::setLatin,
            // The prompt is the verse before the answer (q.verse), with the one before that when it recurs.
            verses = { q -> q.verse - q.prompt.lines().size + 1..q.verse },
            aside = { q, option, _ -> when {
                option == null -> VerseSound(audio, q.verse - 1)
                option == q.answer -> VerseSound(audio, q.verse)
            } }) }
        // Complete the word: silent while open (it would give the word away); the whole verse plays once picked.
        3 -> QuizStep({ Hafalan.lengkapi(ap, others(), n = ap.size, ordered = true) }, { Streak.record(context); leave() }, { leave() },
            stringResource(R.string.hafalan_fill) + " · " + title(info.latin),
            onShow = { audio.stop() },
            onPick = { q, right ->
                if (!right) Murajaah.mistake(context, n, parts[part].first + q.verse)
                if (audio.ready && q.verse >= 0) audio.play(parts[part].first + q.verse, false)
            },
            holdOutro = { snapshotFlow { audio.playing }.first { it < 0 } },
            outro = { finish -> WholePassage(ap, parts[part].first, audio, latin != Latin.NEVER, finish) },
            latin = latin, onLatin = ::setLatin,
            verses = { q -> if (q.verse >= 0) (parts[part].first + q.verse + 1).let { it..it } else null },
            aside = { q, option, answered -> if (option == null && answered && q.verse >= 0) VerseSound(audio, parts[part].first + q.verse) })
        4 -> Frame(title(info.latin)) { OrderRound(ap, parts[part].first, audio, latin, onWrong = { Murajaah.mistake(context, n, it) }) { Streak.record(context); leave() } }
        6 -> Frame(info.latin) {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(parts) { i, r ->
                    ListCard(stringResource(R.string.hafalan_part, r.first + 1, r.last + 1), stringResource(when (target) { 2 -> R.string.hafalan_sambung; 3 -> R.string.hafalan_fill; else -> R.string.hafalan_order }),
                        if (target == 2 && Hafalan.partDone(context, n, i)) "✓" else "", true) { part = i; mode = target }
                }
                // Every verse in order, once each part has been through continue-the-verse.
                if (target == 2) item {
                    val open = parts.indices.all { Hafalan.partDone(context, n, it) }
                    ListCard(stringResource(R.string.hafalan_full), stringResource(if (open) R.string.hafalan_full_hint else R.string.hafalan_full_locked), "", open) { mode = 7 }
                }
            }
        }
        // Recite every verse from memory; passing it and the final quiz gives the ✓.
        8 -> Frame(info.latin) { Recite(a.indices.map { n to it }, all, names(context), latin, onRate = { s, v, r -> Murajaah.rate(context, s, v, r) },
            onEnd = { first -> if (!Hafalan.recitePassed(first)) null else { Hafalan.pass(context, n, exam = false); if (Hafalan.done(context, n)) R.string.learn_well_done_hint else R.string.hafalan_need_exam } },
            onExit = { mode = 0 }) }
        else -> if (won) Frame(null) {
            val done = Hafalan.done(context, n)
            Done(stringResource(R.string.learn_score, examScore.first, examScore.second) + if (done) "" else "\n" + stringResource(R.string.hafalan_need_setor),
                { mode = 0 }, R.string.hafalan_back, starSurah = n.takeIf { done })
        }
        else QuizStep({ Hafalan.exam(n, all, names(context), Hafalan.SURAHS.filter { Hafalan.done(context, it) }.toSet()) },
            { examScore = it; Hafalan.pass(context, n, exam = true); won = true }, { leave() }, stringResource(R.string.hafalan_exam) + " · " + info.latin,
            latin = Latin.NEVER, onPick = { q, right -> if (!right && q.surah == 0) Murajaah.mistake(context, n, q.verse) })
    }
}

/**
 * Setor hafalan: for each of [items] (surah, verse index) the verse before it is shown (or the start of the surah) and the
 * verse itself is covered. Recite it from memory, reveal it (its recitation plays), and rate how it went; a forgotten verse
 * comes again at the end. [onRate] hears every rating; at the end [onEnd] gets the first rating of each item and answers
 * with the closing line to show, or null for a try-again screen.
 */
@Composable
private fun Recite(items: List<Pair<Int, Int>>, all: Map<Int, List<Ayah>>, names: Map<Int, String>, latin: Latin,
                   onRate: (surah: Int, verse: Int, Rating) -> Unit, onEnd: (List<Rating>) -> Int?, onExit: () -> Unit) {
    var round by remember { mutableIntStateOf(0) }
    val queue = remember(round) { items.toMutableStateList() }
    var pos by remember(round) { mutableIntStateOf(0) }
    val first = remember(round) { mutableListOf<Rating>() }
    var mic by remember { mutableIntStateOf(0) }  // 0 = off; stays on from verse to verse, a new number restarts it
    var open by remember(round, pos) { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    if (pos >= queue.size) {
        val hint = remember(round) { onEnd(first.toList()) }
        if (hint != null) {
            val star = items.firstOrNull()?.first?.takeIf { hint == R.string.learn_well_done_hint }
            Done(if (star == null) stringResource(hint) else stringResource(R.string.hafalan_setor_result, first.count { it == Rating.FLUENT },
                first.count { it == Rating.UNSURE }, first.count { it == Rating.FORGOT }), onExit, R.string.hafalan_back, starSurah = star)
            return
        }
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.hafalan_setor_result, first.count { it == Rating.FLUENT }, first.count { it == Rating.UNSURE }, first.count { it == Rating.FORGOT }),
                style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text(stringResource(R.string.hafalan_setor_failed), Modifier.padding(vertical = 12.dp), textAlign = TextAlign.Center, color = c.onSurfaceVariant)
            Button({ round++ }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.learn_again)) }
            OutlinedButton(onExit, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(stringResource(R.string.hafalan_back)) }
        }
        return
    }
    val (s, v) = queue[pos]
    val a = all.getValue(s)
    val audio = rememberSurahAudio(s, a.size)
    LaunchedEffect(open) { if (open && audio.ready) audio.play(v, false) }
    fun rate(r: Rating) {
        if (pos < items.size) first += r
        if (r == Rating.FORGOT) queue += queue[pos]
        onRate(s, v, r); audio.stop(); pos++
    }
    // Reciting into the microphone: the covered verse opens word by word as it is heard, and a verse heard to its end
    // counts as fluent and moves on by itself. Only where the model is built in.
    val context = LocalContext.current
    val follow by RecitationFollow.state.collectAsState()
    var passed by remember(round, pos) { mutableStateOf(false) }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) mic++ }
    DisposableEffect(round, pos) { onDispose { RecitationFollow.stop() } }
    LifecycleResumeEffect(Unit) { onPauseOrDispose { mic = 0; RecitationFollow.stop() } }
    LaunchedEffect(open) { if (open) RecitationFollow.stop() }  // or the microphone would hear the verse's recitation
    LaunchedEffect(round, pos, mic) {
        if (mic == 0 || open) return@LaunchedEffect
        audio.stop()
        RecitationFollow.start(context, s, v + 1, v + 1)  // resets the state, so the last verse's words don't count
        RecitationFollow.state.first { it.heard >= a[v].words.size }
        passed = true
        RecitationFollow.stop()
        delay(1200)  // long enough to see the whole verse
        rate(Rating.FLUENT)
    }
    val page = remember(s) { JSONArray(a.map { verse -> JSONObject().put("w", JSONArray(verse.words.map { JSONArray().put(it) })) }) }
    // Still to recite, so covered on the page; the verse just before the current one stays open as its cue.
    val covered = queue.drop(pos).filter { it.first == s }.map { it.second }.toSet() - (v - 1)
    // The verses scroll (a long one can fill the screen); Reveal and the ratings stay at the bottom, always in reach.
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(remember(round, s) { ScrollState(0) })) {
            Text("${names[s]} · ${v + 1}   (${pos + 1} / ${queue.size})", color = c.onSurfaceVariant)
            if (pos >= items.size) Text(stringResource(R.string.hafalan_setor_again), color = c.tertiary, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(16.dp))
            MushafRecite(page, v, 27, basmala = s != 1) { ayah, word ->
                ayah !in covered || (ayah == v && (open || passed || word < follow.heard))
            }
            if (open) {
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${v + 1}", Modifier.weight(1f), color = c.primary, style = MaterialTheme.typography.labelLarge)
                    VerseSound(audio, v)
                }
                if (latin != Latin.NEVER) Text(a[v].latin, Modifier.fillMaxWidth().padding(top = 6.dp), fontStyle = FontStyle.Italic, fontSize = 14.sp)
                Text(a[v].meaning, Modifier.fillMaxWidth().padding(top = 6.dp), color = c.onSurfaceVariant, fontSize = 14.sp)
            }
        }
        if (passed) Text("✓ " + stringResource(R.string.hafalan_setor_fluent), Modifier.fillMaxWidth().padding(top = 12.dp), textAlign = TextAlign.Center, color = c.primary, style = MaterialTheme.typography.titleMedium)
        else if (!open) {
            if (follow.stage == FollowStage.IDLE) Text(stringResource(R.string.hafalan_setor_cover, v + 1), Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.Center, color = c.onSurfaceVariant, fontSize = 13.sp)
            if (RecitationFollow.supported) {
                val status = when (follow.stage) {
                    FollowStage.PREPARING -> stringResource(R.string.hafalan_mic_preparing, (follow.progress * 100).toInt())
                    FollowStage.LISTENING -> stringResource(R.string.hafalan_mic_listening, follow.heard, a[v].words.size)
                    FollowStage.ERROR -> follow.detail
                    FollowStage.IDLE -> null
                }
                if (status != null) Text(status, Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.Center, color = c.onSurfaceVariant, fontSize = 13.sp)
                val stoppable = follow.stage == FollowStage.PREPARING || follow.stage == FollowStage.LISTENING
                OutlinedButton({
                    if (stoppable) { mic = 0; RecitationFollow.stop() }
                    else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) mic++
                    else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                }, Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Icon(painterResource(R.drawable.ic_mic), null, Modifier.padding(end = 8.dp).size(18.dp))
                    Text(stringResource(if (stoppable) R.string.hafalan_mic_stop else R.string.hafalan_mic))
                }
            }
            Button({ open = true }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(stringResource(R.string.hafalan_setor_reveal)) }
        } else {
            Text(stringResource(R.string.hafalan_setor_how), Modifier.padding(top = 12.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Rating.FLUENT to R.string.hafalan_setor_fluent, Rating.UNSURE to R.string.hafalan_setor_unsure, Rating.FORGOT to R.string.hafalan_setor_forgot).forEach { (r, label) ->
                    OutlinedButton({ rate(r) }, Modifier.weight(1f).heightIn(min = 56.dp), contentPadding = PaddingValues(4.dp)) { Text(stringResource(label), textAlign = TextAlign.Center) }
                }
            }
        }
    }
}

/** Transliteration in the quizzes: always, after answering, or never; a reminder to learn to read first if Iqro 1–3 aren't done. */
@Composable
private fun LatinPicker(level: Latin, onPick: (Latin) -> Unit) {
    val context = LocalContext.current
    val labels = listOf(R.string.hafalan_latin_always, R.string.hafalan_latin_after, R.string.hafalan_latin_never)
    Column(Modifier.padding(bottom = 4.dp)) {
        Text(stringResource(R.string.hafalan_latin), style = MaterialTheme.typography.titleSmall)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Latin.entries.forEachIndexed { i, l ->
                SegmentedButton(level == l, { onPick(l) }, SegmentedButtonDefaults.itemShape(i, Latin.entries.size)) { Text(stringResource(labels[i]), maxLines = 1) }
            }
        }
        val hint = listOf(R.string.hafalan_latin_always_hint, R.string.hafalan_latin_after_hint, R.string.hafalan_latin_never_hint)[level.ordinal]
        Text(stringResource(hint) + " " + stringResource(R.string.hafalan_latin_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        if (level != Latin.ALWAYS && !Hijaiyah.bookOpen(context, 4))
            Text(stringResource(R.string.hafalan_latin_iqro), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Verse by verse, with downloadable recitation; with "Hide text" on, the Arabic and its transliteration are covered until tapped. */
@Composable
private fun Study(n: Int, a: List<Ayah>, audio: SurahAudio) {
    var hide by remember { mutableStateOf(false) }
    val shown = remember { mutableStateListOf<Int>() }
    val context = LocalContext.current
    LaunchedEffect(n) { Streak.record(context) }
    val list = rememberLazyListState()
    // Follow the verse being recited (two header items sit above the verses).
    LaunchedEffect(audio.playing) { if (audio.playing >= 0) list.animateScrollToItem(audio.playing + 2) }
    LazyColumn(Modifier.fillMaxSize(), state = list, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.hafalan_hide), Modifier.weight(1f))
                Switch(hide, { hide = it; shown.clear() })
            }
        }
        item { AudioControls(audio) }
        itemsIndexed(a) { i, v ->
            val visible = !hide || i in shown
            Card(Modifier.fillMaxWidth().clickable(enabled = hide) { if (i in shown) shown.remove(i) else shown.add(i) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
                        PlayButton(audio, i, chain = false)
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

/**
 * The verses in order, each cut into pieces (about one per three words); tap the pieces in the right order, with the
 * translation as the clue. A last round puts the part's verses themselves in order; then the part comes together as one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrderRound(a: List<Ayah>, offset: Int, audio: SurahAudio, latin: Latin, onWrong: (verse: Int) -> Unit, onDone: () -> Unit) {
    val rounds = remember(a) { a.indices.filter { a[it].words.size >= 2 } }  // verse indices; one more round for the verses
    var index by remember { mutableIntStateOf(0) }
    var whole by remember { mutableStateOf(false) }
    if (whole) { WholePassage(a, offset, audio, latin != Latin.NEVER, onDone); return }
    val verses = index == rounds.size
    val vi = if (verses) -1 else rounds[index]
    val correct = remember(index) { if (verses) a.map { it.text } else Hafalan.chunks(a[vi], Hafalan.pieces(a[vi])) }
    val pieceLatin = remember(index) { if (verses) a.map { it.latin } else Hafalan.latinChunks(a[vi], Hafalan.pieces(a[vi])) }
    val order = remember(index) { correct.indices.shuffled() }  // chip -> index in correct
    var placed by remember(index) { mutableStateOf(listOf<Int>()) }  // positions in order
    var wrong by remember(index) { mutableStateOf<Int?>(null) }
    val done = placed.size == order.size
    // A verse put together plays by itself, and its sound stays beside it; the verses in order bring the whole part together.
    LaunchedEffect(index, done) {
        if (!done) return@LaunchedEffect
        if (verses) { delay(700); whole = true } else if (audio.ready) audio.play(offset + vi, false)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.learn_quiz, index + 1, rounds.size + 1), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(if (verses) R.string.hafalan_order_verses else R.string.hafalan_order_prompt), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
        if (!verses) Text(a[vi].meaning, Modifier.padding(vertical = 12.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            FlowRow(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                placed.forEach { pos ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(correct[order[pos]], fontSize = 26.sp, color = MaterialTheme.colorScheme.tertiary)
                        if (latin != Latin.NEVER && pieceLatin[order[pos]].isNotEmpty()) Text(pieceLatin[order[pos]], fontSize = 13.sp, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.tertiary)
                    }
                }
                if (done && !verses) VerseSound(audio, offset + vi)
            }
            FlowRow(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                order.forEachIndexed { pos, ci ->
                    // A wrong tap counts against the verse (or, in the verses round, the verse that should have come next).
                    if (pos !in placed) OutlinedButton(
                        onClick = { if (ci == placed.size) { placed = placed + pos; wrong = null } else { wrong = pos; onWrong(offset + if (verses) placed.size else vi) } },
                        border = BorderStroke(if (wrong == pos) 3.dp else 1.dp, if (wrong == pos) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(correct[ci], fontSize = 24.sp)
                            if (latin == Latin.ALWAYS && pieceLatin[ci].isNotEmpty()) Text(pieceLatin[ci], fontSize = 13.sp, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        if (done && !verses) Button({ index++ }, Modifier.fillMaxWidth().padding(top = 16.dp)) { Text(stringResource(R.string.learn_next)) }
    }
}

/**
 * The end of a practice round: the part's verses drop in one by one, close up into one passage and are recited through,
 * the verse being recited lit up; then Finish. Without downloaded audio it is the animation alone.
 */
@Composable
private fun WholePassage(a: List<Ayah>, offset: Int, audio: SurahAudio, latin: Boolean, onFinish: () -> Unit) {
    var shown by remember { mutableIntStateOf(0) }
    var joined by remember { mutableStateOf(false) }
    val end = offset + a.size - 1
    LaunchedEffect(Unit) {
        repeat(a.size) { delay(350); shown++ }
        delay(500); joined = true
        delay(700); if (audio.ready) audio.play(offset, true, end)
    }
    DisposableEffect(Unit) { onDispose { audio.stop() } }
    val gap by animateDpAsState(if (joined) 0.dp else 12.dp, tween(600), label = "gap")
    val inner by animateDpAsState(if (joined) 0.dp else 18.dp, tween(600), label = "corner")
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.hafalan_whole), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = c.primary)
            if (joined && audio.ready) {
                val on = audio.playing in offset..end
                IconButton({ if (on) audio.stop() else audio.play(offset, true, end) }) {
                    Icon(painterResource(if (on) R.drawable.ic_stop else R.drawable.ic_play),
                        stringResource(if (on) R.string.audio_stop else R.string.audio_play_all), tint = c.primary)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            a.forEachIndexed { i, v ->
                AnimatedVisibility(i < shown, enter = fadeIn(tween(450)) + slideInVertically(tween(450)) { it / 2 }) {
                    val top = if (i == 0) 18.dp else inner
                    val bottom = if (i == a.size - 1) 18.dp else inner
                    val ink by animateColorAsState(if (audio.playing == offset + i) c.primary else c.onSurface, label = "reciting")
                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(top, top, bottom, bottom), color = c.surfaceVariant) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(v.text, Modifier.weight(1f), fontSize = 26.sp, lineHeight = 46.sp, color = ink)
                                    Text("${offset + i + 1}", Modifier.padding(start = 12.dp), color = c.primary, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            if (latin) Text(v.latin, fontStyle = FontStyle.Italic, fontSize = 14.sp, color = c.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        AnimatedVisibility(joined, enter = fadeIn(tween(500))) {
            Button(onFinish, Modifier.fillMaxWidth().padding(top = 20.dp)) { Text(stringResource(R.string.learn_finish)) }
        }
    }
}
