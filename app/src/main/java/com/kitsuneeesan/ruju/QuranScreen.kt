package com.kitsuneeesan.ruju

import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.core.content.ContextCompat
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
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.layout.width
import kotlin.concurrent.thread

internal const val BISMILLAH = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"

/**
 * Surah list: search, last-read shortcut, offline badges and "save all". "Play murottal" starts the player on a
 * chosen set of surahs; holding a surah offers to play it, play it next or add it to the queue.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuranScreen(
    onOpen: (Int, Int) -> Unit,
    onPlayer: () -> Unit,
    onSettings: () -> Unit,
    library: Boolean = false,
    onLibrary: (Boolean) -> Unit = {},
    libraryPack: Int? = null,
    onLibraryPack: (Int?) -> Unit = {},
) {
    val context = LocalContext.current
    val surahs = remember { Surahs.all(context) }
    var query by remember { mutableStateOf("") }
    var savedTick by remember { mutableIntStateOf(0) }
    val saved = remember(savedTick) { surahs.filter { Quran.isSaved(context, it.n) }.map { it.n }.toSet() }
    var progress by remember { mutableIntStateOf(-1) } // -1 idle, else surahs saved so far
    var last by remember { mutableStateOf(Surahs.lastRead(context)) }
    var bookmarks by remember { mutableStateOf(Surahs.bookmarks(context)) }
    LifecycleResumeEffect(Unit) {
        last = Surahs.lastRead(context)
        bookmarks = Surahs.bookmarks(context)
        onPauseOrDispose {}
    }
    var menu by remember { mutableStateOf<Int?>(null) }
    var jump by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    // "2:255" or "2 255" in the search box: that verse of that surah.
    val typed = remember(query) { Regex("""^\s*(\d{1,3})\s*[:\s.]\s*(\d{1,3})\s*$""").find(query)?.destructured?.let { (s, a) ->
        s.toInt().takeIf { it in 1..114 }?.let { n -> a.toInt().takeIf { it in 1..Quran.COUNTS[n - 1] }?.let { n to it } } } }
    val trimmedQuery = query.trim()
    val verseQuery = trimmedQuery.takeIf { it.length >= 3 && typed == null && it.toIntOrNull() == null }
    var verseHits by remember { mutableStateOf<List<Quran.SearchHit>>(emptyList()) }
    var searchingVerses by remember { mutableStateOf(false) }
    LaunchedEffect(verseQuery, savedTick) {
        if (verseQuery == null) {
            verseHits = emptyList()
            searchingVerses = false
            return@LaunchedEffect
        }
        searchingVerses = true
        delay(180)
        verseHits = withContext(Dispatchers.IO) { Quran.searchVerses(context, verseQuery) }
        searchingVerses = false
    }
    val shown = surahs.filter {
        query.isBlank() || it.latin.contains(query, true) || it.meaning.contains(query, true) || it.ar.contains(query) || it.n.toString() == trimmedQuery
    }
    if (jump) JumpDialog(surahs, onOpen = { s, a -> jump = false; onOpen(s, a) }, onDismiss = { jump = false })
    if (showBookmarks) BookmarksDialog(
        surahs = surahs,
        bookmarks = bookmarks,
        onOpen = { s, a -> showBookmarks = false; onOpen(s, a) },
        onRemove = { s, a -> bookmarks = Surahs.toggleBookmark(context, s, a) },
        onDismiss = { showBookmarks = false },
    )
    if (library) {
        Box(Modifier.fillMaxSize().padding(bottom = LocalDockPadding.current)) {
            MurottalLibrary(open = libraryPack, onOpenPack = onLibraryPack, onBack = { onLibrary(false); onLibraryPack(null) }, onPlaying = onPlayer)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 20.dp + LocalDockPadding.current), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.nav_quran), Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
                TextButton({ jump = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)) { Text("#", style = MaterialTheme.typography.titleLarge) }
                IconButton({ showBookmarks = true }) {
                    Icon(
                        painterResource(if (bookmarks.isNotEmpty()) R.drawable.ic_bookmark else R.drawable.ic_bookmark_border),
                        stringResource(R.string.quran_bookmarks),
                        Modifier.size(22.dp),
                        tint = if (bookmarks.isNotEmpty()) MaterialTheme.colorScheme.primary else androidx.compose.material3.LocalContentColor.current,
                    )
                }
                IconButton({ onLibrary(true) }) {
                    Icon(painterResource(R.drawable.ic_play), stringResource(R.string.murottal_play_button), Modifier.size(22.dp))
                }
                IconButton(onSettings) {
                    Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.murottal_settings), Modifier.size(22.dp))
                }
            }
            // Where you were, as one quiet line.
            if (last != null) Text(stringResource(R.string.quran_continue) + " · ${surahs[last!!.first - 1].latin} " + stringResource(R.string.quran_ayah, last!!.second) + " ›",
                Modifier.fillMaxWidth().clickable { onOpen(last!!.first, last!!.second) }.padding(vertical = 10.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.quran_search)) })
            typed?.let { (n, a) ->
                Text("${surahs[n - 1].latin} " + stringResource(R.string.quran_ayah, a) + " ›", Modifier.fillMaxWidth().clickable { onOpen(n, a) }.padding(vertical = 10.dp),
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            val allSaved = saved.size == 114
            if (verseQuery != null) {
                Text(
                    when {
                        searchingVerses -> stringResource(R.string.quran_verse_searching)
                        !allSaved -> stringResource(R.string.quran_search_saved_note, saved.size)
                        else -> stringResource(R.string.quran_verse_results) + " (${verseHits.size})"
                    },
                    Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(
                enabled = !allSaved && progress < 0,
                onClick = {
                    if (progress >= 0 || allSaved) return@TextButton
                    progress = saved.size
                    thread {
                        var done = saved.size
                        for (n in 1..114) {
                            if (!Quran.isSaved(context, n) && runCatching { Quran.surah(context, n) }.isSuccess) {
                                done++
                                progress = done
                            }
                        }
                        progress = -1
                        savedTick++
                    }
                },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            ) {
                Text(
                    when {
                        progress >= 0 -> stringResource(R.string.quran_downloading, progress)
                        allSaved -> "✓ " + stringResource(R.string.quran_saved)
                        else -> stringResource(R.string.quran_download_all, saved.size)
                    },
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        if (verseHits.isNotEmpty()) {
            item(key = "verse_hits_header") {
                Text(stringResource(R.string.quran_verse_results), Modifier.padding(top = 6.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            items(verseHits, key = { "hit_${it.surah}_${it.ayah}" }) { hit ->
                Column(Modifier.fillMaxWidth().clickable { onOpen(hit.surah, hit.ayah) }.padding(vertical = 10.dp)) {
                    Text("${surahs[hit.surah - 1].latin} ${hit.surah}:${hit.ayah}",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(hit.snippet, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            }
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

/** A surah, verse by verse; remembers where you stopped, with horizontal swipe to switch surahs. */
@Composable
fun ReaderScreen(surah: Int, startAyah: Int, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val surahs = remember { Surahs.all(context) }
    val pagerState = rememberPagerState(initialPage = (surah - 1).coerceIn(0, 113)) { surahs.size }
    var lastRequestedSurah by rememberSaveable { mutableIntStateOf(surah) }
    LaunchedEffect(surah) {
        if (surah != lastRequestedSurah) {
            lastRequestedSurah = surah
            val target = (surah - 1).coerceIn(0, surahs.lastIndex)
            if (pagerState.currentPage != target) pagerState.scrollToPage(target)
        }
    }
    val currentSurah = pagerState.currentPage + 1
    val info = surahs[currentSurah - 1]
    var size by remember { mutableIntStateOf(Surahs.arabicSize(context)) }
    var mushaf by remember { mutableStateOf(Surahs.mushafMode(context)) }
    var bookmarks by remember { mutableStateOf(Surahs.bookmarks(context).toSet()) }
    var jumpDialog by remember { mutableStateOf(false) }
    var jumpTo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var showHeader by remember { mutableStateOf(true) }
    LaunchedEffect(currentSurah, mushaf) {
        jumpDialog = false
        showHeader = true
    }
    val cs = MaterialTheme.colorScheme
    val still = reduceMotion()
    val density = LocalDensity.current
    var scrollAccum by remember { mutableFloatStateOf(0f) }
    val headerScroll = remember(density) {
        val hidePx = with(density) { 26.dp.toPx() }
        val showPx = with(density) { 14.dp.toPx() }
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || kotlin.math.abs(available.y) < 0.5f) return Offset.Zero
                if (available.y < 0f) {
                    if (scrollAccum > 0f) scrollAccum = 0f
                    scrollAccum += available.y
                    if (scrollAccum <= -hidePx) showHeader = false
                } else {
                    if (scrollAccum < 0f) scrollAccum = 0f
                    scrollAccum += available.y
                    if (scrollAccum >= showPx) showHeader = true
                }
                return Offset.Zero
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = showHeader,
            enter = if (still) fadeIn(tween(0)) else expandVertically(tween(240, easing = FastOutSlowInEasing)) + fadeIn(tween(200)),
            exit = if (still) fadeOut(tween(0)) else shrinkVertically(tween(240, easing = FastOutSlowInEasing)) + fadeOut(tween(180)),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.hafalan_back), Modifier.size(24.dp)) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(info.latin, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(info.meaning, fontSize = 12.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconButton({ menu = true }) { Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.reader_options), Modifier.size(22.dp)) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text(stringResource(if (mushaf) R.string.reader_show_verses else R.string.reader_show_mushaf)) }, { menu = false; mushaf = !mushaf; Surahs.setMushafMode(context, mushaf) })
                        DropdownMenuItem({ Text(stringResource(R.string.reader_go_to_verse)) }, { menu = false; jumpDialog = true })
                        // These two keep the menu open so the size can be stepped.
                        DropdownMenuItem({ Text(stringResource(R.string.reader_text_bigger)) }, { size = (size + 3).coerceAtMost(44); Surahs.setArabicSize(context, size) })
                        DropdownMenuItem({ Text(stringResource(R.string.reader_text_smaller)) }, { size = (size - 3).coerceAtLeast(20); Surahs.setArabicSize(context, size) })
                    }
                }
            }
        }
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth().nestedScroll(headerScroll),
            key = { it },
            // The surahs either side are built before the swipe, not during it.
            beyondViewportPageCount = 1,
        ) { page ->
            val pageSurah = page + 1
            val pageStart = if (pageSurah == surah) startAyah else 1
            val pageJump = jumpTo?.takeIf { it.first == pageSurah }?.second
            SurahReaderPage(
                surah = pageSurah,
                startAyah = pageStart,
                arabicSize = size,
                mushaf = mushaf,
                isActive = pagerState.settledPage == page,
                bookmarks = bookmarks,
                onToggleBookmark = { s, a -> bookmarks = Surahs.toggleBookmark(context, s, a).toSet() },
                jumpTo = pageJump,
                onJumped = { jumpTo = null },
            )
        }
    }
    if (jumpDialog) VerseJumpDialog(info.latin, Quran.COUNTS[currentSurah - 1], onJump = { jumpDialog = false; jumpTo = currentSurah to it }, onDismiss = { jumpDialog = false })
}

private sealed interface SurahLoadState {
    data object Loading : SurahLoadState
    class Ready(val data: JSONObject, val complete: Boolean) : SurahLoadState
    data object Error : SurahLoadState
}

@Composable
private fun SurahReaderPage(
    surah: Int,
    startAyah: Int,
    arabicSize: Int,
    mushaf: Boolean,
    isActive: Boolean,
    bookmarks: Set<Pair<Int, Int>>,
    onToggleBookmark: (Int, Int) -> Unit,
    jumpTo: Int?,
    onJumped: () -> Unit,
) {
    val context = LocalContext.current
    var savedAyah by rememberSaveable(surah, startAyah) { mutableIntStateOf(startAyah) }
    var attempt by remember(surah) { mutableIntStateOf(0) }
    var state by remember(surah, attempt) { mutableStateOf<SurahLoadState>(SurahLoadState.Loading) }
    LaunchedEffect(surah, attempt) {
        state = SurahLoadState.Loading
        val job = coroutineContext[kotlinx.coroutines.Job]
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                Quran.surahProgressive(context, surah) { json, complete ->
                    if (job?.isActive != false) state = SurahLoadState.Ready(json, complete)
                }
            }.isSuccess
        }
        if (!ok && state !is SurahLoadState.Ready) state = SurahLoadState.Error
    }
    val cs = MaterialTheme.colorScheme
    when (val s = state) {
        SurahLoadState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { Text("…") }
        SurahLoadState.Error -> Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Text(stringResource(R.string.quran_load_failed), textAlign = TextAlign.Center, color = cs.onSurfaceVariant)
            Button(onClick = { attempt++ }, Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.retry)) }
        }
        is SurahLoadState.Ready -> {
            if (mushaf) MushafVerses(surah, s.data, s.complete, savedAyah, arabicSize, isActive, bookmarks, onToggleBookmark, jumpTo, onJumped) { savedAyah = it }
            else Verses(surah, s.data, s.complete, savedAyah, arabicSize, isActive, bookmarks, onToggleBookmark, jumpTo, onJumped) { savedAyah = it }
        }
    }
}

private data class MushafPlacedWord(
    val ayah: Int,
    val wordIdx: Int,
    val wordLayout: TextLayoutResult,
    val badgeLayout: TextLayoutResult?,
    val badgePath: Path?,
    val wordRect: Rect,
    val badgeRect: Rect,
    val hitRect: Rect,
)

private class MushafBlockLayout(
    val sourceLines: List<List<MushafWord>>,
    val words: List<MushafPlacedWord>,
    val totalHeight: Float,
)

private data class MushafRawToken(
    val ayah: Int,
    val wordIdx: Int,
    val wordLayout: TextLayoutResult,
    val badgeLayout: TextLayoutResult?,
    val badgeSize: Size,
    val totalWidth: Float,
)

/** A word of the Mushaf: verse index and word index. */
internal data class MushafWord(val ayah: Int, val wordIdx: Int)

/**
 * Incrementally breaks ayahs [fromAyah]..<[wordsPerAyah.size] onto [existingLines] (continuing its trailing line
 * with [trailingUsed] width), producing the exact same line breaks as breaking the full surah at once.
 */
internal fun breakMushafLinesIncremental(
    existingLines: List<List<MushafWord>>,
    trailingUsed: Float,
    fromAyah: Int,
    wordsPerAyah: List<Int>,
    maxWidth: Float,
    space: Float,
    width: (MushafWord) -> Float,
): Pair<List<List<MushafWord>>, Float> {
    val lines = ArrayList<List<MushafWord>>(existingLines.size + 16)
    val line: ArrayList<MushafWord>
    var used: Float
    if (existingLines.isEmpty()) {
        line = ArrayList()
        used = 0f
    } else {
        for (i in 0 until existingLines.lastIndex) lines.add(existingLines[i])
        line = ArrayList(existingLines.last())
        used = trailingUsed
    }
    var cur = line
    for (ayah in fromAyah until wordsPerAyah.size) {
        val count = wordsPerAyah[ayah]
        for (wIdx in 0 until count) {
            val word = MushafWord(ayah, wIdx)
            val w = width(word)
            if (cur.isNotEmpty() && used + space + w > maxWidth) {
                lines.add(cur)
                cur = ArrayList()
            }
            used = if (cur.isEmpty()) w else used + space + w
            cur.add(word)
        }
    }
    if (cur.isNotEmpty()) lines.add(cur)
    return lines to used
}

/**
 * Breaks a whole surah into lines, so a verse starts wherever the one before it ended. [width] is a word's width,
 * including the verse marker after a verse's last word.
 */
internal fun breakMushafLines(wordsPerAyah: List<Int>, maxWidth: Float, space: Float, width: (MushafWord) -> Float): List<List<MushafWord>> =
    breakMushafLinesIncremental(emptyList(), 0f, 0, wordsPerAyah, maxWidth, space, width).first

private fun rosetteSize(digitsWidth: Float, base: Float) = Size(kotlin.math.max(base, digitsWidth + base * 0.48f), base)

/** Places the words of some lines right to left, justified except for the surah's last line. */
private fun layoutMushafBlock(
    block: List<List<MushafWord>>,
    endsSurah: Boolean,
    ayat: org.json.JSONArray,
    maxWidthPx: Float,
    spacePx: Float,
    badgeGapPx: Float,
    rosetteBasePx: Float,
    lineHeightPx: Float,
    measureWord: (String) -> TextLayoutResult,
    measureBadge: (String, Float) -> TextLayoutResult,
): MushafBlockLayout {
    val lines = block.map { line ->
        line.map { (ayahIdx, wIdx) ->
            val wArr = ayat.getJSONObject(ayahIdx).getJSONArray("w")
            val wl = measureWord(wArr.getJSONArray(wIdx).getString(0))
            val bl = if (wIdx == wArr.length() - 1) {
                val digits = arabicDigits(ayahIdx + 1)
                measureBadge(digits, if (digits.length >= 3) 0.43f else 0.52f)
            } else {
                null
            }
            val bSize = if (bl != null) rosetteSize(bl.size.width.toFloat(), rosetteBasePx) else Size.Zero
            val tokW = wl.size.width.toFloat() + if (bl != null) (badgeGapPx + bSize.width) else 0f
            MushafRawToken(ayahIdx, wIdx, wl, bl, bSize, tokW)
        }
    }

    val placed = ArrayList<MushafPlacedWord>()
    lines.forEachIndexed { lineIdx, line ->
        val yTop = lineIdx * lineHeightPx
        val sumW = line.sumOf { it.totalWidth.toDouble() }.toFloat()
        val gap = if (!(endsSurah && lineIdx == lines.lastIndex) && line.size > 1) {
            ((maxWidthPx - sumW) / (line.size - 1)).coerceAtLeast(spacePx * 0.5f)
        } else {
            spacePx
        }
        var xCursor = maxWidthPx
        for (tok in line) {
            val wWidth = tok.wordLayout.size.width.toFloat()
            val wHeight = tok.wordLayout.size.height.toFloat()
            val wordLeft = xCursor - wWidth
            val wordTop = yTop + ((lineHeightPx - wHeight) / 2f).coerceAtLeast(0f)
            val wordRect = Rect(wordLeft, wordTop, xCursor, wordTop + wHeight)
            val badgeRect: Rect
            val badgePath: Path?
            val hitLeft: Float
            if (tok.badgeLayout != null) {
                val bLeft = wordLeft - badgeGapPx - tok.badgeSize.width
                val bTop = yTop + ((lineHeightPx - tok.badgeSize.height) / 2f).coerceAtLeast(0f)
                badgeRect = Rect(bLeft, bTop, bLeft + tok.badgeSize.width, bTop + tok.badgeSize.height)
                badgePath = buildRosettePath(badgeRect)
                hitLeft = bLeft
                xCursor = bLeft - gap
            } else {
                badgeRect = Rect.Zero
                badgePath = null
                hitLeft = wordLeft
                xCursor = wordLeft - gap
            }
            placed.add(
                MushafPlacedWord(
                    ayah = tok.ayah,
                    wordIdx = tok.wordIdx,
                    wordLayout = tok.wordLayout,
                    badgeLayout = tok.badgeLayout,
                    badgePath = badgePath,
                    wordRect = wordRect,
                    badgeRect = badgeRect,
                    hitRect = Rect(hitLeft, yTop, wordRect.right, yTop + lineHeightPx),
                ),
            )
        }
    }
    return MushafBlockLayout(block, placed, (lines.size * lineHeightPx).coerceAtLeast(lineHeightPx))
}

/** Builds the 8-petal scalloped rosette path centered inside [rect]. */
private fun buildRosettePath(rect: Rect): Path {
    val cx = rect.center.x
    val cy = rect.center.y
    val rx = rect.width * 0.45f
    val ry = rect.height * 0.45f
    val path = Path()
    val petals = 8
    val step = 2.0 * kotlin.math.PI / petals
    for (k in 0 until petals) {
        val startAngle = -kotlin.math.PI / 2.0 + (k - 0.5) * step
        val midAngle = -kotlin.math.PI / 2.0 + k * step
        val endAngle = -kotlin.math.PI / 2.0 + (k + 0.5) * step
        val sx = cx + (rx * 0.85f * kotlin.math.cos(startAngle)).toFloat()
        val sy = cy + (ry * 0.85f * kotlin.math.sin(startAngle)).toFloat()
        // Slightly elongate top and bottom petals like printed Madinah mushaf rosettes.
        val peakScale = if (k == 0 || k == 4) 1.24f else 1.15f
        val mx = cx + (rx * peakScale * kotlin.math.cos(midAngle)).toFloat()
        val my = cy + (ry * peakScale * kotlin.math.sin(midAngle)).toFloat()
        val ex = cx + (rx * 0.85f * kotlin.math.cos(endAngle)).toFloat()
        val ey = cy + (ry * 0.85f * kotlin.math.sin(endAngle)).toFloat()
        if (k == 0) path.moveTo(sx, sy)
        path.quadraticTo(mx, my, ex, ey)
    }
    path.close()
    return path
}

/** Draws an 8-petal Uthmani-style mushaf ayah rosette centered inside [rect] around [digitLayout]. */
private fun DrawScope.drawMushafRosette(
    rect: Rect,
    rosettePath: Path,
    digitLayout: TextLayoutResult,
    ornamentColor: Color,
    digitColor: Color,
    active: Boolean,
    alphaScale: Float,
) {
    val cx = rect.center.x
    val cy = rect.center.y
    val rx = rect.width * 0.45f
    val ry = rect.height * 0.45f
    val outerStroke = (ry * 0.085f).coerceAtLeast(1.1.dp.toPx())
    val innerStroke = (ry * 0.055f).coerceAtLeast(0.85.dp.toPx())
    val fillAlpha = (if (active) 0.24f else 0.12f) * alphaScale
    drawPath(rosettePath, ornamentColor.copy(alpha = fillAlpha))
    drawPath(rosettePath, ornamentColor.copy(alpha = 0.88f * alphaScale), style = Stroke(width = outerStroke))
    drawOval(
        color = ornamentColor.copy(alpha = 0.48f * alphaScale),
        topLeft = Offset(cx - rx * 0.70f, cy - ry * 0.70f),
        size = Size(rx * 1.40f, ry * 1.40f),
        style = Stroke(width = innerStroke),
    )
    drawText(
        digitLayout,
        color = digitColor.copy(alpha = digitColor.alpha * alphaScale),
        topLeft = Offset(cx - digitLayout.size.width / 2f, cy - digitLayout.size.height / 2f),
    )
}

internal fun arabicDigits(n: Int): String = n.toString().map { '\u0660' + (it - '0') }.joinToString("")

@Composable
private fun MushafVerses(
    surah: Int,
    data: JSONObject,
    surahComplete: Boolean,
    startAyah: Int,
    arabicSize: Int,
    isActive: Boolean,
    bookmarks: Set<Pair<Int, Int>>,
    onToggleBookmark: (Int, Int) -> Unit,
    jumpTo: Int?,
    onJumped: () -> Unit,
    onVisibleAyah: (Int) -> Unit = {},
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val width = with(density) { (maxWidth - 40.dp).toPx() }.coerceAtLeast(1f)
        var flow by remember(surah, arabicSize, width, density) { mutableStateOf<MushafFlow?>(null) }
        val widthCache = remember(surah, arabicSize, width, density) { HashMap<String, Float>(512) }

        // Progressive layout: render the first batch of verses immediately, then finish the rest in the background
        // (and keep off-screen neighbor pages in HorizontalPager light until the user swipes to them).
        LaunchedEffect(surah, arabicSize, width, density, data, surahComplete, isActive, jumpTo) {
            val ayat = data.getJSONArray("ayat")
            val total = ayat.length()
            if (total == 0) return@LaunchedEffect
            val initialEnd = maxOf(startAyah + 18, (jumpTo ?: 0) + 12, 24).coerceAtMost(total)

            var cur: MushafFlow = flow?.takeIf { it.ayahCount >= initialEnd } ?: withContext(Dispatchers.Default) {
                mushafFlowStep(flow, ayat, initialEnd, surahComplete && initialEnd >= total, arabicSize, width, density, widthCache)
            }.also { flow = it }
            if (!isActive) return@LaunchedEffect

            while (cur.ayahCount < total) {
                kotlinx.coroutines.yield()
                val nextEnd = (cur.ayahCount + 50).coerceAtMost(total)
                cur = withContext(Dispatchers.Default) {
                    mushafFlowStep(cur, ayat, nextEnd, surahComplete && nextEnd >= total, arabicSize, width, density, widthCache)
                }
                flow = cur
            }
            if (surahComplete && !cur.complete && cur.ayahCount >= total) {
                flow = cur.withComplete(true)
            }
        }
        flow?.let { f ->
            androidx.compose.runtime.key(f.widthPx) {
                MushafPage(f, surah, data, startAyah, arabicSize, isActive, bookmarks, onToggleBookmark, jumpTo, onJumped, onVisibleAyah)
            }
        }
    }
}

/** A surah broken into lines (either partial initial batch or complete) for one text size and width. */
private class MushafFlow(
    val lines: List<List<MushafWord>>,
    val trailingUsed: Float,
    val ayahCount: Int,
    val complete: Boolean,
    val widthPx: Float,
    val spacePx: Float,
    val badgeGapPx: Float,
    val rosetteBasePx: Float,
) {
    val blocks = lines.chunked(MUSHAF_BLOCK)
    /** The line each word sits on, and the item each verse starts in. */
    val lineOf = HashMap<MushafWord, Int>(lines.size * 6).apply { lines.forEachIndexed { i, l -> l.forEach { put(it, i) } } }
    val ayahToBlock = IntArray(ayahCount) { (lineOf[MushafWord(it, 0)] ?: 0) / MUSHAF_BLOCK }

    fun withComplete(done: Boolean) = MushafFlow(lines, trailingUsed, ayahCount, done, widthPx, spacePx, badgeGapPx, rosetteBasePx)
}

private fun mushafFlowStep(
    existing: MushafFlow?,
    ayat: org.json.JSONArray,
    toAyah: Int,
    complete: Boolean,
    arabicSize: Int,
    width: Float,
    density: androidx.compose.ui.unit.Density,
    widthCache: HashMap<String, Float>,
): MushafFlow = with(density) {
    val space = existing?.spacePx ?: (arabicSize * 0.28f).sp.toPx()
    val badgeGap = existing?.badgeGapPx ?: 5.dp.toPx()
    val rosette = existing?.rosetteBasePx ?: (arabicSize * 1.24f).sp.toPx()
    val fromAyah = existing?.ayahCount ?: 0
    val wordPaint = android.graphics.Paint().apply { textSize = arabicSize.sp.toPx() }
    val digitPaint = android.graphics.Paint()
    val words = List(toAyah) { ayat.getJSONObject(it).getJSONArray("w") }
    val (lines, used) = breakMushafLinesIncremental(
        existingLines = existing?.lines ?: emptyList(),
        trailingUsed = existing?.trailingUsed ?: 0f,
        fromAyah = fromAyah,
        wordsPerAyah = words.map { it.length() },
        maxWidth = width,
        space = space,
    ) { (a, i) ->
        val text = words[a].getJSONArray(i).getString(0)
        var w = widthCache.getOrPut(text) { wordPaint.measureText(text) }
        if (i == words[a].length() - 1) {
            val digits = arabicDigits(a + 1)
            digitPaint.textSize = wordPaint.textSize * (if (digits.length >= 3) 0.43f else 0.52f)
            w += badgeGap + rosetteSize(digitPaint.measureText(digits), rosette).width
        }
        w
    }
    MushafFlow(lines, used, toAyah, complete, width, space, badgeGap, rosette)
}

private fun mushafFlow(ayat: org.json.JSONArray, arabicSize: Int, width: Float, density: androidx.compose.ui.unit.Density): MushafFlow =
    mushafFlowStep(null, ayat, ayat.length(), true, arabicSize, width, density, HashMap(128))

/** Lines per scroll item: long surahs stay well under frame budgets. */
private const val MUSHAF_BLOCK = 8

/**
 * Moves the reading target on while the surah is open: by the verses on screen ([visible], counted from 1: the first in view
 * to the last shown to its end; null = unknown), or while the microphone follows the reciter, only by the verses heard.
 */
@Composable
private fun TrackReading(surah: Int, isActive: Boolean, key: Any, ayat: org.json.JSONArray, visible: () -> IntRange?) {
    val context = LocalContext.current
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val current by androidx.compose.runtime.rememberUpdatedState(visible)
    val verses by androidx.compose.runtime.rememberUpdatedState(ayat)
    LaunchedEffect(surah, isActive, key, owner) {
        if (!isActive) return@LaunchedEffect
        val words = { ayah: Int -> verses.optJSONObject(ayah - 1)?.getJSONArray("w")?.length() ?: 1 }
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            launch {
                var recited = RecitedVerses()
                RecitationFollow.state.collect { s ->
                    if (s.stage != FollowStage.LISTENING) recited = RecitedVerses()
                    else if (s.activeSurah == surah && s.activeAyah != null && s.activeWord != null)
                        recited.at(s.activeAyah, s.activeWord, words(s.activeAyah))?.let { BacaQuran.seen(context, surah, it.first, it.last) }
                }
            }
            val clock = ReadingClock(BacaQuran.load(context)?.at(surah), words)
            while (true) {
                delay(3000)
                if (RecitationFollow.state.value.stage == FollowStage.LISTENING) continue
                val at = BacaQuran.load(context)?.at(surah)
                val now = clock.tick(at, current() ?: continue, 3f)
                if (at != null && now != null && now > at) BacaQuran.seen(context, surah, at + 1, now)
            }
        }
    }
}

/** The reading target, kept up to date. */
@Composable
private fun rememberBacaTarget(): BacaTarget? {
    val context = LocalContext.current
    var target by remember { mutableStateOf(BacaQuran.load(context)) }
    DisposableEffect(Unit) {
        val stop = BacaQuran.watch(context) { target = BacaQuran.load(context) }
        onDispose { stop() }
    }
    return target
}

/** ✓ on a verse: "read up to here", for the reading target; lit on the last verse read. Nothing without a target for this surah. */
@Composable
private fun MarkReadButton(target: BacaTarget?, surah: Int, ayah: Int, size: androidx.compose.ui.unit.Dp) {
    if (target == null || surah !in target.fromSurah..target.toSurah) return
    val context = LocalContext.current
    var menu by remember(surah, ayah) { mutableStateOf(false) }
    val here = target.lastRead == surah to ayah
    Box {
        IconButton({ menu = true }, Modifier.size(size)) {
            Icon(painterResource(R.drawable.ic_check_circle), stringResource(if (here) R.string.baca_marked else R.string.baca_mark), Modifier.size(18.dp),
                tint = if (here) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text(stringResource(if (here) R.string.baca_marked else R.string.baca_mark)) }, enabled = !here,
                onClick = { menu = false; BacaQuran.save(context, target.upTo(surah, ayah)) })
        }
    }
}

/**
 * Following the reciter by microphone, for the island; null when the build has no tracker. Starts at the verse [from] gives,
 * asks for the microphone first if need be, and stops when the surah is left or the app goes to the background.
 */
@Composable
private fun rememberFollow(surah: Int, audio: SurahAudio, isActive: Boolean, from: () -> Int): IslandFollow? {
    if (!RecitationFollow.supported) return null
    val context = LocalContext.current
    val state by RecitationFollow.state.collectAsState()
    var denied by remember { mutableStateOf(false) }
    var explain by remember { mutableStateOf(false) }
    fun start() {
        denied = false
        audio.stop()
        RecitationFollow.start(context, surah, from())
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) start() else denied = true }
    LaunchedEffect(isActive) { if (!isActive) RecitationFollow.stop() }
    DisposableEffect(surah) { onDispose { RecitationFollow.stop() } }
    LifecycleResumeEffect(Unit) { onPauseOrDispose { RecitationFollow.stop() } }
    if (explain) androidx.compose.material3.AlertDialog(
        onDismissRequest = { explain = false },
        title = { Text(stringResource(R.string.mushaf_follow_perm_title)) },
        text = { Text(stringResource(R.string.mushaf_follow_perm_body)) },
        confirmButton = { TextButton({ explain = false; permission.launch(Manifest.permission.RECORD_AUDIO) }) { Text(stringResource(R.string.mushaf_follow_perm_ok)) } },
        dismissButton = { TextButton({ explain = false }) { Text(stringResource(R.string.audio_cancel)) } },
    )
    return IslandFollow(
        state = state,
        status = when {
            state.activeSurah == surah && state.activeAyah != null ->
                stringResource(R.string.mushaf_follow_tracking, Surahs.all(context)[surah - 1].latin, state.activeAyah!!)
            state.searching -> stringResource(R.string.mushaf_follow_searching)
            else -> stringResource(R.string.mushaf_follow_listening)
        },
        micDenied = denied,
        onStart = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start() else explain = true
        },
        onStop = RecitationFollow::stop,
    )
}

/** The verse at the top of the mushaf page, counted from 1. */
private fun visibleStartAyah(list: LazyListState, blocks: List<List<List<MushafWord>>>, offset: Int, count: Int): Int {
    val bIdx = (list.firstVisibleItemIndex - offset).coerceIn(0, blocks.lastIndex.coerceAtLeast(0))
    return (blocks.getOrNull(bIdx)?.first()?.first()?.ayah?.plus(1) ?: 1).coerceIn(1, count)
}

/** Index of the last item that is on screen down to its end, or null. */
private fun LazyListState.lastWhole() = layoutInfo.run { visibleItemsInfo.lastOrNull { it.offset + it.size <= viewportEndOffset }?.index }

@Composable
private fun MushafPage(
    flow: MushafFlow,
    surah: Int,
    data: JSONObject,
    startAyah: Int,
    arabicSize: Int,
    isActive: Boolean,
    bookmarks: Set<Pair<Int, Int>>,
    onToggleBookmark: (Int, Int) -> Unit,
    jumpTo: Int?,
    onJumped: () -> Unit,
    onVisibleAyah: (Int) -> Unit = {},
) {
    val context = LocalContext.current
    val lang = remember { Quran.lang(context) }
    val surahs = remember { Surahs.all(context) }
    val ayat = data.getJSONArray("ayat")
    val bismillah = surah != 1 && surah != 9
    val offset = if (bismillah) 1 else 0
    val density = LocalDensity.current
    val lines = flow.lines
    val blocks = flow.blocks
    val lineOf = flow.lineOf
    val ayahToBlock = flow.ayahToBlock
    val spacePx = flow.spacePx
    val badgeGapPx = flow.badgeGapPx
    val rosetteBasePx = flow.rosetteBasePx
    val lineHeightPx = with(density) { (arabicSize * 1.95f).sp.toPx() }
    val startIdx = (startAyah - 1).coerceIn(0, (ayahToBlock.size - 1).coerceAtLeast(0))
    val initialBlock = if (ayahToBlock.isNotEmpty()) ayahToBlock[startIdx] else 0
    val list = rememberLazyListState(
        initialFirstVisibleItemIndex = (offset + initialBlock).coerceIn(0, offset + blocks.lastIndex.coerceAtLeast(0))
    )
    TrackReading(surah, isActive, list, ayat) {
        val top = visibleStartAyah(list, blocks, offset, ayat.length())
        // The audio credit comes after the last block. A verse running on into the next block isn't read yet.
        val end = ((list.lastWhole() ?: -1) - offset).coerceAtMost(blocks.lastIndex)
        val last = blocks.getOrNull(end)?.last()?.last()?.ayah
        top..(if (last == null) top - 1 else if (blocks.getOrNull(end + 1)?.first()?.first()?.ayah == last) last else last + 1)
    }
    val target = rememberBacaTarget()
    var selectedAyah by remember(surah) { mutableStateOf<Int?>(null) }
    val audio = rememberSurahAudio(surah, Quran.COUNTS[surah - 1])
    val cs = MaterialTheme.colorScheme
    val still = reduceMotion()
    val followState by RecitationFollow.state.collectAsState()
    val follow = rememberFollow(surah, audio, isActive) { (selectedAyah?.plus(1) ?: visibleStartAyah(list, blocks, offset, ayat.length())).coerceIn(1, ayat.length()) }

    LaunchedEffect(list, isActive) {
        if (isActive) {
            snapshotFlow { list.firstVisibleItemIndex }.collect { idx ->
                val bIdx = idx - offset
                val approxAyah = when {
                    bIdx < 0 -> 1
                    bIdx in blocks.indices -> blocks[bIdx].first().first().ayah + 1
                    else -> ayat.length()
                }
                val clamped = approxAyah.coerceIn(1, ayat.length())
                onVisibleAyah(clamped)
                Surahs.setLastRead(context, surah, clamped)
            }
        }
    }
    LaunchedEffect(surah, isActive) { if (isActive) Streak.record(context) }
    LaunchedEffect(isActive) { if (!isActive) audio.stop() }
    LaunchedEffect(audio.playing) {
        if (audio.playing in ayahToBlock.indices) {
            list.animateScrollToItem(offset + ayahToBlock[audio.playing])
        }
    }
    val followedPos = if (
        RecitationFollow.supported &&
        followState.stage == FollowStage.LISTENING &&
        followState.activeSurah == surah &&
        followState.activeAyah != null &&
        followState.activeWord != null
    ) {
        val aIdx = (followState.activeAyah!! - 1).coerceIn(0, ayat.length() - 1)
        val wordCount = ayat.getJSONObject(aIdx).getJSONArray("w").length().coerceAtLeast(1)
        aIdx to (followState.activeWord!! - 1).coerceIn(0, wordCount - 1)
    } else null

    var prevFollowed by remember(surah) { mutableStateOf<Pair<Int, Int>?>(null) }
    var currFollowed by remember(surah) { mutableStateOf<Pair<Int, Int>?>(null) }
    val wordFade = remember(surah) { Animatable(1f) }

    LaunchedEffect(followedPos) {
        if (followedPos != currFollowed) {
            prevFollowed = currFollowed
            currFollowed = followedPos
            if (still || followedPos == null) {
                wordFade.snapTo(1f)
            } else {
                wordFade.snapTo(0f)
                wordFade.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
            }
        }
    }
    LaunchedEffect(followedPos) {
        val target = followedPos ?: return@LaunchedEffect
        val line = lineOf[MushafWord(target.first, target.second)] ?: return@LaunchedEffect
        val itemIdx = offset + line / MUSHAF_BLOCK
        val itemInfo = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIdx }
        val localTop = line % MUSHAF_BLOCK * lineHeightPx
        if (itemInfo != null) {
            val topY = itemInfo.offset + localTop
            val vpH = (list.layoutInfo.viewportEndOffset - list.layoutInfo.viewportStartOffset).toFloat()
            if (vpH > 0f && (topY < vpH * 0.16f || topY > vpH * 0.68f)) {
                val delta = topY - vpH * 0.34f
                list.animateScrollBy(delta, tween(if (still) 0 else 280, easing = FastOutSlowInEasing))
            }
        } else {
            list.animateScrollToItem(itemIdx)
        }
    }
    LaunchedEffect(jumpTo, flow.ayahCount) {
        jumpTo?.let {
            val target = (it - 1).coerceIn(0, Quran.COUNTS[surah - 1] - 1)
            if (target in ayahToBlock.indices) {
                list.scrollToItem(offset + ayahToBlock[target])
                selectedAyah = target
                onJumped()
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        val textMeasurer = rememberTextMeasurer(cacheSize = 0)
        val wordStyle = remember(arabicSize) { TextStyle(fontSize = arabicSize.sp) }
        val badgeStyleStd = remember(arabicSize) { TextStyle(fontSize = (arabicSize * 0.52f).sp, fontWeight = FontWeight.Medium) }
        val badgeStyleCompact = remember(arabicSize) { TextStyle(fontSize = (arabicSize * 0.43f).sp, fontWeight = FontWeight.Medium) }
        val wordCache = remember(surah, arabicSize, density) { HashMap<String, TextLayoutResult>(256) }
        val badgeCache = remember(surah, arabicSize, density) { HashMap<String, TextLayoutResult>(64) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            // Preserve laid-out blocks across incremental background appends; only the trailing boundary block updates.
            val blockCache = remember(surah, arabicSize, flow.widthPx, density) { HashMap<Int, MushafBlockLayout>(blocks.size) }
            LazyColumn(
                Modifier.fillMaxSize(),
                list,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, bottom = 100.dp),
            ) {
                if (bismillah) item {
                    Text(BISMILLAH, Modifier.fillMaxWidth().padding(bottom = 18.dp), fontSize = (arabicSize + 2).sp, textAlign = TextAlign.Center, lineHeight = (arabicSize * 2).sp)
                }
                items(blocks.size, key = { it }) { bIdx ->
                    val block = blocks[bIdx]
                    val activeAyah = if (audio.playing >= 0) audio.playing else selectedAyah
                    val ayahs = block.first().first().ayah..block.last().last().ayah
                    val currInBlock = currFollowed?.takeIf { it.first in ayahs }
                    val prevInBlock = prevFollowed?.takeIf { it.first in ayahs }
                    val cached = blockCache[bIdx]
                    val blockLayout = if (cached != null && cached.sourceLines == block) cached else {
                        layoutMushafBlock(
                            block = block,
                            endsSurah = flow.complete && bIdx == blocks.lastIndex,
                            ayat = ayat,
                            maxWidthPx = flow.widthPx,
                            spacePx = spacePx,
                            badgeGapPx = badgeGapPx,
                            rosetteBasePx = rosetteBasePx,
                            lineHeightPx = lineHeightPx,
                            measureWord = { text ->
                                wordCache.getOrPut(text) {
                                    textMeasurer.measure(text, wordStyle, softWrap = false, maxLines = 1)
                                }
                            },
                            measureBadge = { text, _ ->
                                badgeCache.getOrPut(text) {
                                    val style = if (text.length >= 3) badgeStyleCompact else badgeStyleStd
                                    textMeasurer.measure(text, style, softWrap = false, maxLines = 1)
                                }
                            },
                        ).also { blockCache[bIdx] = it }
                    }

                    val heightDp = with(density) { blockLayout.totalHeight.toDp() }
                    Canvas(
                        Modifier
                            .fillMaxWidth()
                            .height(heightDp)
                            .pointerInput(blockLayout) {
                                detectTapGestures { pos ->
                                    val pad = 6.dp.toPx()
                                    val hit = blockLayout.words.firstOrNull { w ->
                                        pos.x in (w.hitRect.left - pad)..(w.hitRect.right + pad) &&
                                            pos.y in (w.hitRect.top - pad)..(w.hitRect.bottom + pad)
                                    }
                                    if (hit != null) selectedAyah = if (selectedAyah == hit.ayah) null else hit.ayah
                                }
                            },
                    ) {
                        val fade = if (currInBlock != null || prevInBlock != null) wordFade.value else 1f
                        val highlightColor = cs.secondary
                        val readColor = cs.onSurface.copy(alpha = 0.50f)
                        for (w in blockLayout.words) {
                            val isCurr = currFollowed?.first == w.ayah && currFollowed?.second == w.wordIdx
                            val isPrev = !isCurr && currFollowed != null && prevFollowed?.first == w.ayah && prevFollowed?.second == w.wordIdx
                            val isRead = currFollowed != null && (w.ayah < currFollowed!!.first || (w.ayah == currFollowed!!.first && w.wordIdx < currFollowed!!.second))
                            val topLeft = Offset(w.wordRect.left, w.wordRect.top)
                            if (isCurr && !still && fade > 0.01f && fade < 0.99f && w.wordRect.width > 1f) {
                                val startColor = lerp(cs.onSurface, highlightColor, ((fade - 0.65f) / 0.35f).coerceIn(0f, 1f))
                                val midColor = lerp(cs.onSurface, highlightColor, 0.5f)
                                val endColor = lerp(cs.onSurface, highlightColor, (fade / 0.35f).coerceIn(0f, 1f))
                                drawText(
                                    w.wordLayout,
                                    brush = Brush.horizontalGradient(
                                        0.0f to startColor,
                                        (1f - fade).coerceIn(0.01f, 0.99f) to midColor,
                                        1.0f to endColor,
                                        startX = w.wordRect.left,
                                        endX = w.wordRect.right,
                                    ),
                                    topLeft = topLeft,
                                )
                            } else {
                                val fgColor = when {
                                    isCurr -> highlightColor
                                    isPrev -> lerp(highlightColor, readColor, fade)
                                    isRead -> readColor
                                    activeAyah == w.ayah -> cs.primary
                                    else -> cs.onSurface
                                }
                                drawText(w.wordLayout, color = fgColor, topLeft = topLeft)
                            }
                            w.badgeLayout?.let { badge ->
                                val rosettePath = w.badgePath ?: return@let
                                val isAyahRead = currFollowed != null && w.ayah < currFollowed!!.first
                                val isAyahActive = activeAyah == w.ayah
                                drawMushafRosette(
                                    rect = w.badgeRect,
                                    rosettePath = rosettePath,
                                    digitLayout = badge,
                                    ornamentColor = if (isAyahActive) cs.primary else cs.secondary,
                                    digitColor = if (isAyahActive) cs.primary else cs.onSurface,
                                    active = isAyahActive,
                                    alphaScale = if (isAyahRead) 0.58f else 1f,
                                )
                            }
                        }
                    }
                }
                if (flow.complete) item { AudioFooter(audio) }
                else item {
                    Text(
                        "…",
                        Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            ReaderIsland(audio, follow, Modifier.align(Alignment.BottomCenter))
        }
        selectedAyah?.let { i ->
            val v = ayat.getJSONObject(i)
            val words = v.getJSONArray("w")
            val latin = List(words.length()) { words.getJSONArray(it).getString(1) }.joinToString(" ")
            Surface(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                shape = RoundedCornerShape(20.dp),
                color = cs.surfaceContainerHigh,
                tonalElevation = 4.dp,
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${Surahs.all(context)[surah - 1].latin} · " + stringResource(R.string.quran_ayah, i + 1),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.primary,
                        )
                        var sharing by remember(i) { mutableStateOf(false) }
                        IconButton({ sharing = true }, Modifier.size(36.dp)) {
                            Icon(painterResource(R.drawable.ic_share), stringResource(R.string.share_verse), Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                        }
                        if (sharing) ShareVerseDialog(Surahs.all(context)[surah - 1].latin, surah, i + 1, ayat, lang, onDismiss = { sharing = false })
                        PlayButton(audio, i, chain = true)
                        MarkReadButton(target, surah, i + 1, 36.dp)
                        val bookmarked = (surah to i + 1) in bookmarks
                        IconButton({ onToggleBookmark(surah, i + 1) }, Modifier.size(36.dp)) {
                            Icon(
                                painterResource(if (bookmarked) R.drawable.ic_bookmark else R.drawable.ic_bookmark_border),
                                stringResource(if (bookmarked) R.string.quran_bookmark_remove else R.string.quran_bookmark_add),
                                Modifier.size(18.dp),
                                tint = if (bookmarked) cs.primary else cs.onSurfaceVariant,
                            )
                        }
                        IconButton({ selectedAyah = null }, Modifier.size(36.dp)) {
                            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.murottal_close), Modifier.size(18.dp))
                        }
                    }
                    Text(latin, fontSize = 12.sp, fontStyle = FontStyle.Italic, color = cs.onSurfaceVariant)
                    Text(Quran.translation(v, lang), fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
        }
    }
}

@Composable
private fun Verses(surah: Int, data: JSONObject, surahComplete: Boolean, startAyah: Int, arabicSize: Int, isActive: Boolean, bookmarks: Set<Pair<Int, Int>>, onToggleBookmark: (Int, Int) -> Unit, jumpTo: Int?, onJumped: () -> Unit, onVisibleAyah: (Int) -> Unit = {}) {
    val context = LocalContext.current
    val lang = remember { Quran.lang(context) }
    val ayat = data.getJSONArray("ayat")
    val bismillah = surah != 1 && surah != 9 // Al-Fatihah counts it as verse 1; At-Tawbah has none
    // The bismillah, if any, then the verses.
    val offset = if (bismillah) 1 else 0
    val initialCap = maxOf(startAyah + 18, (jumpTo ?: 0) + 12, 24).coerceAtMost(ayat.length())
    var visibleCount by remember(surah) { mutableIntStateOf(initialCap) }
    LaunchedEffect(surah, ayat.length(), isActive, jumpTo) {
        val minNeeded = maxOf(visibleCount, initialCap).coerceAtMost(ayat.length())
        if (visibleCount < minNeeded) visibleCount = minNeeded
        if (isActive && visibleCount < ayat.length()) {
            delay(40)
            visibleCount = ayat.length()
        }
    }
    val shown = visibleCount.coerceAtMost(ayat.length())
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (offset + startAyah - 1).coerceIn(0, offset + (shown - 1).coerceAtLeast(0)))
    LaunchedEffect(list, isActive) {
        if (isActive) {
            snapshotFlow { list.firstVisibleItemIndex }.collect {
                val a = (it - offset + 1).coerceIn(1, Quran.COUNTS[surah - 1])
                onVisibleAyah(a)
                Surahs.setLastRead(context, surah, a)
            }
        }
    }
    TrackReading(surah, isActive, list, ayat) {
        val top = (list.firstVisibleItemIndex - offset + 1).coerceAtLeast(1)
        top..(list.lastWhole()?.let { (it - offset + 1).coerceAtMost(shown) } ?: (top - 1))
    }
    val target = rememberBacaTarget()
    val audio = rememberSurahAudio(surah, Quran.COUNTS[surah - 1])
    LaunchedEffect(surah, isActive) { if (isActive) Streak.record(context) }
    LaunchedEffect(isActive) { if (!isActive) audio.stop() }
    // Follow the verse being recited, by the audio or by the user.
    LaunchedEffect(audio.playing, shown) {
        if (audio.playing in 0 until shown) list.animateScrollToItem(offset + audio.playing)
    }
    val follow = rememberFollow(surah, audio, isActive) { (list.firstVisibleItemIndex - offset + 1).coerceIn(1, ayat.length()) }
    val recited = follow?.state?.takeIf { it.stage == FollowStage.LISTENING && it.activeSurah == surah }?.activeAyah ?: 0
    LaunchedEffect(recited) { if (recited in 1..shown) list.animateScrollToItem(offset + recited - 1) }
    LaunchedEffect(jumpTo, shown) {
        jumpTo?.let {
            val target = (it - 1).coerceIn(0, Quran.COUNTS[surah - 1] - 1)
            if (target < shown) {
                list.scrollToItem(offset + target)
                onJumped()
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), list, contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, bottom = 100.dp)) {
        if (bismillah) item { Text(BISMILLAH, Modifier.fillMaxWidth().padding(bottom = 16.dp), fontSize = (arabicSize + 2).sp, textAlign = TextAlign.Center, lineHeight = (arabicSize * 2).sp) }
        items(shown, key = { it }) { i ->
            val v = ayat.getJSONObject(i)
            val words = v.getJSONArray("w")
            val arabic = List(words.length()) { words.getJSONArray(it).getString(0) }.joinToString(" ")
            val latin = List(words.length()) { words.getJSONArray(it).getString(1) }.joinToString(" ")
            Column(Modifier.padding(vertical = 14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", Modifier.weight(1f), color = if (recited == i + 1) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    var sharing by remember(surah, i) { mutableStateOf(false) }
                    IconButton({ sharing = true }, Modifier.size(34.dp)) {
                        Icon(painterResource(R.drawable.ic_share), stringResource(R.string.share_verse), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (sharing) ShareVerseDialog(Surahs.all(context)[surah - 1].latin, surah, i + 1, ayat, lang, onDismiss = { sharing = false })
                    MarkReadButton(target, surah, i + 1, 34.dp)
                    val bookmarked = (surah to i + 1) in bookmarks
                    IconButton({ onToggleBookmark(surah, i + 1) }, Modifier.size(34.dp)) {
                        Icon(
                            painterResource(if (bookmarked) R.drawable.ic_bookmark else R.drawable.ic_bookmark_border),
                            stringResource(if (bookmarked) R.string.quran_bookmark_remove else R.string.quran_bookmark_add),
                            Modifier.size(18.dp),
                            tint = if (bookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    PlayButton(audio, i, chain = true)
                }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(arabic, Modifier.fillMaxWidth().padding(top = 4.dp), fontSize = arabicSize.sp, lineHeight = (arabicSize * 1.8f).sp, textAlign = TextAlign.Start)
                }
                Text(latin, Modifier.padding(top = 8.dp), fontSize = 12.sp, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Quran.translation(v, lang), Modifier.padding(top = 6.dp), fontSize = 14.sp)
            }
        }
        if (surahComplete && shown >= ayat.length()) item { AudioFooter(audio) }
        else item {
            Text(
                "…",
                Modifier.fillMaxWidth().padding(vertical = 20.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
    ReaderIsland(audio, follow, Modifier.align(Alignment.BottomCenter))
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

/** Saved verse bookmarks dialog: tap any item to jump straight to that verse, or remove it. */
@Composable
private fun BookmarksDialog(
    surahs: List<SurahInfo>,
    bookmarks: List<Pair<Int, Int>>,
    onOpen: (Int, Int) -> Unit,
    onRemove: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.quran_bookmarks)) },
        text = {
            if (bookmarks.isEmpty()) {
                Text(stringResource(R.string.quran_bookmarks_empty), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            } else {
                LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(bookmarks, key = { "${it.first}:${it.second}" }) { (s, a) ->
                        val info = surahs[s - 1]
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpen(s, a) }
                                .padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(painterResource(R.drawable.ic_bookmark), null, Modifier.size(18.dp), tint = cs.primary)
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text("${info.latin} · $s:$a", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(info.meaning, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton({ onRemove(s, a) }) {
                                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.quran_bookmark_remove), Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.done)) } },
    )
}

/**
 * A surah as a Mushaf page to recite into: words [shown] says no to are a soft bar in their place, and the page keeps
 * verse [current] in view. The verses are [ayat]'s "w" words, like the reader's.
 */
@Composable
internal fun MushafRecite(ayat: org.json.JSONArray, current: Int, arabicSize: Int, basmala: Boolean, shown: (ayah: Int, word: Int) -> Boolean) {
    val c = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val inView = remember { BringIntoViewRequester() }
    Column(Modifier.fillMaxWidth()) {
        if (basmala) Text(BISMILLAH, Modifier.fillMaxWidth().padding(bottom = 18.dp), fontSize = (arabicSize + 2).sp, textAlign = TextAlign.Center, lineHeight = (arabicSize * 2).sp)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val width = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val lineHeight = with(density) { (arabicSize * 1.95f).sp.toPx() }
            // ponytail: laid out on the main thread; fine for Juz Amma's short surahs, move it like MushafVerses for longer ones.
            val page = remember(ayat, arabicSize, width, density) {
                val flow = mushafFlow(ayat, arabicSize, width, density)
                layoutMushafBlock(flow.lines, true, ayat, width, flow.spacePx, flow.badgeGapPx, flow.rosetteBasePx, lineHeight,
                    { measurer.measure(it, TextStyle(fontSize = arabicSize.sp), softWrap = false, maxLines = 1) },
                    { t, scale -> measurer.measure(t, TextStyle(fontSize = (arabicSize * scale).sp, fontWeight = FontWeight.Medium), softWrap = false, maxLines = 1) })
            }
            LaunchedEffect(page, current) {
                page.words.filter { it.ayah == current }.map { it.hitRect }.takeIf { it.isNotEmpty() }
                    ?.let { r -> inView.bringIntoView(Rect(0f, r.minOf { it.top }, width, r.maxOf { it.bottom })) }
            }
            Canvas(Modifier.fillMaxWidth().height(with(density) { page.totalHeight.toDp() }).bringIntoViewRequester(inView)) {
                page.words.forEach { w ->
                    val here = w.ayah == current
                    if (shown(w.ayah, w.wordIdx)) drawText(w.wordLayout, if (here) c.primary else c.onSurface, w.wordRect.topLeft)
                    else {
                        val h = 10.dp.toPx()
                        drawRoundRect((if (here) c.primary else c.onSurfaceVariant).copy(alpha = if (here) .35f else .16f),
                            Offset(w.wordRect.left, w.hitRect.center.y - h / 2), Size(w.wordRect.width, h), androidx.compose.ui.geometry.CornerRadius(h / 2))
                    }
                    if (w.badgeLayout != null && w.badgePath != null)
                        drawMushafRosette(w.badgeRect, w.badgePath, w.badgeLayout, if (here) c.primary else c.onSurfaceVariant, c.onSurface, here, 1f)
                }
            }
        }
    }
}
