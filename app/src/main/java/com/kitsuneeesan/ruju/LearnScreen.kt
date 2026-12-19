package com.kitsuneeesan.ruju

import androidx.activity.compose.BackHandler
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Hub: how to pray, learn to read (Iqro 1–6), memorise Juz Amma, or view the hijaiyah chart. */
@Composable
fun LearnScreen(onDeep: (Boolean) -> Unit = {}) {
    var section by remember { mutableIntStateOf(0) }  // 0 = hub, 1 = Iqro, 2 = how to pray, 3 = Juz Amma
    var directSurah by remember { mutableIntStateOf(0) }
    // Only the hub has the dock, as in the mockups; lessons, quizzes and guides get the whole screen.
    LaunchedEffect(section) { onDeep(section != 0) }
    DisposableEffect(Unit) { onDispose { onDeep(false) } }
    Box(Modifier.fillMaxSize().padding(bottom = if (section == 0) 0.dp else LocalDockPadding.current)) {
        when (section) {
            1 -> Iqro(onBack = { section = 0 })
            2 -> PrayerGuideScreen(onBack = { section = 0 })
            3 -> HafalanScreen(onBack = { if (directSurah > 0) section = 4 else section = 0; directSurah = 0 }, initialSurah = directSurah)
            4 -> JuzAmmaRoadmap(onBack = { section = 0 }, onList = { section = 3 }, onSurah = { directSurah = it; section = 3 })
            // -2 opens Hafalan straight into today's review.
            else -> Hub(onOpen = { section = it }, onReview = { directSurah = -2; section = 3 }, onSurah = { directSurah = it; section = 3 })
        }
    }
}

/**
 * The Learn tab as in the Belajar mockup: three progress rings (Iqro, Juz Amma, the prayer guide) that open each part,
 * today's review, and the Juz Amma pack being learnt drawn as a constellation, with a link on to the next pack.
 */
@Composable
private fun Hub(onOpen: (Int) -> Unit, onReview: () -> Unit, onSurah: (Int) -> Unit) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val lessons = Iqro.BOOKS.withIndex().sumOf { (b, book) -> book.lessons.indices.count { Hijaiyah.lessonDone(context, b + 1, it + 1) } }
    val allLessons = Iqro.BOOKS.sumOf { it.lessons.size }
    val book = (1..Iqro.BOOKS.size).firstOrNull { b -> Iqro.BOOKS[b - 1].lessons.indices.any { !Hijaiyah.lessonDone(context, b, it + 1) } } ?: Iqro.BOOKS.size
    val surahs = Hafalan.SURAHS.count { Hafalan.done(context, it) }
    val allSurahs = Hafalan.SURAHS.count()
    val guides = GuideProgress.done(context)
    val due = remember { Murajaah.due(context) }
    val names = remember { Surahs.all(context).associateBy({ it.n }, { it.latin }) }
    val packs = (1 until Hafalan.PACKS.size).toList()
    val active = packs.firstOrNull { p -> Hafalan.PACKS[p].any { !Hafalan.done(context, it) } } ?: packs.last()
    val packNames = stringArrayResource(R.array.hafalan_packs)
    val pack = Hafalan.PACKS[active]
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 24.dp, top = 26.dp, end = 24.dp, bottom = 24.dp + LocalDockPadding.current)) {
        Column(Modifier.rise(0)) {
            Text(stringResource(R.string.nav_learn), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.learn_hub_cosmic_intro), Modifier.padding(top = 2.dp), fontSize = 13.sp, color = c.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth().padding(top = 20.dp).rise(100), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ProgressTile(stringResource(R.string.learn_ring_iqro), lessons.toFloat() / allLessons, stringResource(R.string.learn_ring_book, book, Iqro.BOOKS.size),
                c.primary, false, { onOpen(1) }, Modifier.weight(1f))
            ProgressTile(stringResource(R.string.hafalan_title), surahs.toFloat() / allSurahs, stringResource(R.string.learn_ring_surahs, surahs, allSurahs),
                c.secondary, true, { onOpen(4) }, Modifier.weight(1f))
            ProgressTile(stringResource(R.string.learn_ring_pray), guides.toFloat() / GuideProgress.COUNT, stringResource(R.string.learn_ring_guides, guides, GuideProgress.COUNT),
                c.tertiary, false, { onOpen(2) }, Modifier.weight(1f))
        }
        // Today's review: what is due and a button straight into it.
        val card = RoundedCornerShape(20.dp)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp).rise(200).clip(card).background(c.surfaceVariant.copy(alpha = .72f)).border(1.dp, c.outline, card)
            .clickable(enabled = due.isNotEmpty(), onClick = onReview).padding(start = 18.dp, top = 14.dp, end = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.hafalan_review), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(if (due.isEmpty()) stringResource(R.string.hafalan_review_none)
                    else stringResource(R.string.learn_review_due, due.size, due.map { it.surah }.distinct().take(3).joinToString(", ") { names[it].orEmpty() }),
                    fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant)
            }
            if (due.isNotEmpty()) Button(onReview, Modifier.padding(start = 12.dp).height(40.dp), contentPadding = PaddingValues(horizontal = 18.dp)) {
                Text(stringResource(R.string.learn_review_start), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.hafalan_pack, active, packNames[active]), Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text("${pack.count { Hafalan.done(context, it) }} / ${pack.size}", fontSize = 12.sp, color = c.onSurfaceVariant)
        }
        Constellation(pack, onSurah, Modifier.fillMaxWidth().padding(top = 6.dp))
        if (active < packs.last()) {
            val next = Hafalan.PACKS[active + 1]
            val link = RoundedCornerShape(16.dp)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(48.dp).clip(link).border(1.dp, c.outline, link).clickable { onOpen(4) }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.hafalan_pack, active + 1, packNames[active + 1]), fontSize = 13.sp)
                Text(" · ${next.count { Hafalan.done(context, it) }} / ${next.size}", Modifier.weight(1f), fontSize = 13.sp, color = c.onSurfaceVariant)
                Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(16.dp), tint = c.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun JuzAmmaRoadmap(onBack: () -> Unit, onList: () -> Unit, onSurah: (Int) -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val roadmapPacks = (1 until Hafalan.PACKS.size).toList()
    val activePack = roadmapPacks.firstOrNull { pack -> Hafalan.PACKS[pack].any { !Hafalan.done(context, it) } } ?: roadmapPacks.last()
    val reviewDue = remember { Murajaah.due(context).size }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.hafalan_back), Modifier.size(22.dp)) }
                Text(stringResource(R.string.hafalan_title), Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
                TextButton(onClick = onList) { Text(stringResource(R.string.hafalan_all_surahs)) }
            }
            Text(stringResource(R.string.hafalan_roadmap_title), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surfaceVariant.copy(alpha = .72f))
                .border(1.dp, c.outline, RoundedCornerShape(20.dp)).clickable(onClick = onList).padding(horizontal = 16.dp, vertical = 13.dp)) {
                Text(stringResource(R.string.hafalan_review), style = MaterialTheme.typography.titleMedium)
                Text(if (reviewDue > 0) stringResource(R.string.hafalan_review_due, reviewDue) else stringResource(R.string.hafalan_review_none),
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp), maxLines = 2)
            }
        }
        items(roadmapPacks, key = { "roadmap-$it" }) { packIndex ->
            ConstellationCard(packIndex, Hafalan.PACKS[packIndex], initiallyExpanded = packIndex == activePack, onSurah = onSurah)
        }
    }
}

/** A small ring tile: a thin track with an arc in [color] that fills over 1.4 s as the screen opens; [highlight] tints the tile. */
@Composable
private fun ProgressTile(title: String, progress: Float, subtitle: String, color: Color, highlight: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val still = reduceMotion()
    val fill = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) { kotlinx.coroutines.delay(300); fill.animateTo(1f, tween(1400, easing = RiseEasing)) } }
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.clip(shape).background(if (highlight) c.secondary.copy(alpha = .06f) else c.surfaceVariant.copy(alpha = .72f))
        .border(1.dp, if (highlight) c.secondary.copy(alpha = .2f) else c.outline, shape).clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(44.dp).clearAndSetSemantics {}) {
            val sw = 2.dp.toPx()
            val inset = sw / 2f + 1.dp.toPx()
            val arc = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2)
            drawCircle(c.onSurface.copy(alpha = .08f), radius = arc.width / 2f, style = Stroke(sw))
            val sweep = 360f * progress.coerceIn(0f, 1f) * fill.value
            if (sweep > 0f) drawArc(color, -90f, sweep, false, Offset(inset, inset), arc, style = Stroke(sw, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        Text(subtitle, fontSize = 11.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

internal val CONSTELLATION_POINTS = listOf(
    40f to 312f, 110f to 272f, 70f to 215f, 150f to 180f, 236f to 210f,
    290f to 150f, 215f to 104f, 130f to 80f, 60f to 38f, 180f to 22f,
)
/** Where each star's name starts (top-left, dp): the mockup's text baselines less 11. */
private val CONSTELLATION_LABELS = listOf(
    52f to 319f, 122f to 279f, 18f to 227f, 132f to 193f, 248f to 221f,
    300f to 143f, 228f to 89f, 146f to 63f, 14f to 51f, 192f to 9f,
)

/** The constellation's timeline in ms: lines draw from 0.5 s for 2.2 s; stars pop from 0.5 s, 0.3 s apart. */
private const val SKY_END = 2800f
private val EaseInOut = androidx.compose.animation.core.CubicBezierEasing(.42f, 0f, .58f, 1f)
private val Pop = androidx.compose.animation.core.CubicBezierEasing(.3f, 1.6f, .5f, 1f)

/**
 * A Juz Amma pack as a constellation (Belajar mockup): one star per surah at fixed spots in a 342×340 box. Memorised
 * surahs glow and are joined by solid lines that draw themselves as it appears; the surah being learnt is a ring with a
 * pulse; the rest are dim twinkling points joined by dashes. Tap a star or its name to open the surah.
 */
@Composable
private fun Constellation(pack: List<Int>, onSurah: (Int) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val info = remember { Surahs.all(context).associateBy { it.n } }
    val done = remember(pack) { pack.map { Hafalan.done(context, it) } }
    val active = done.indexOfFirst { !it }
    val still = reduceMotion()
    val clock = remember(pack) { Animatable(if (still) SKY_END else 0f) }
    LaunchedEffect(pack) { if (!still) clock.animateTo(SKY_END, tween(SKY_END.toInt(), easing = androidx.compose.animation.core.LinearEasing)) }
    val loop = if (still) null else androidx.compose.animation.core.rememberInfiniteTransition(label = "constellation")
    val pulse = loop?.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(2400, easing = androidx.compose.animation.core.LinearOutSlowInEasing)), label = "pulse")
    val twinkle = loop?.animateFloat(1f, .35f, androidx.compose.animation.core.infiniteRepeatable(tween(1750), androidx.compose.animation.core.RepeatMode.Reverse), label = "twinkle")
    val accent = c.primary
    val dashed = c.onSurface.copy(alpha = .16f)
    val dim = c.onSurfaceVariant.copy(alpha = .4f)
    BoxWithConstraints(modifier.aspectRatio(342f / 340f)) {
        val sx = maxWidth / 342f
        val sy = maxHeight / 340f
        Canvas(Modifier.fillMaxSize().clearAndSetSemantics {}) {
            val pts = CONSTELLATION_POINTS.take(pack.size).map { Offset(it.first * sx.toPx(), it.second * sy.toPx()) }
            val t = clock.value
            val line = 1.dp.toPx()
            for (i in 0 until pts.lastIndex) if (!done[i]) drawLine(dashed, pts[i], pts[i + 1], line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx())))
            // The memorised path draws along its length.
            val solid = (0 until pts.lastIndex).filter { done[it] }
            var left = solid.sumOf { (pts[it + 1] - pts[it]).getDistance().toDouble() }.toFloat() * EaseInOut.transform(((t - 500f) / 2200f).coerceIn(0f, 1f))
            for (i in solid) {
                if (left <= 0f) break
                val a = pts[i]; val b = pts[i + 1]; val len = (b - a).getDistance()
                drawLine(accent.copy(alpha = .55f), a, a + (b - a) * (left / len).coerceAtMost(1f), line)
                left -= len
            }
            pts.forEachIndexed { i, p ->
                when {
                    done[i] -> {
                        val x = ((t - 500f - 300f * minOf(i, 6)) / 500f).coerceIn(0f, 1f)
                        if (x > 0f) {
                            val e = Pop.transform(x); val a = e.coerceIn(0f, 1f); val k = .2f + .8f * e
                            drawCircle(accent.copy(alpha = .1f * a), 10.dp.toPx() * k, p)
                            drawCircle(accent.copy(alpha = a), 4.dp.toPx() * k, p)
                        }
                    }
                    i == active -> {
                        pulse?.value?.let { f -> drawCircle(accent.copy(alpha = .5f * (1f - f)), (9f + 6f * f).dp.toPx(), p, style = Stroke(line)) }
                        drawCircle(accent, 6.dp.toPx(), p, style = Stroke(1.5.dp.toPx()))
                    }
                    else -> {
                        val tw = twinkle?.value ?: 1f
                        drawCircle(dim.copy(alpha = dim.alpha * if (i % 2 == 0) tw else 1.35f - tw), 3.dp.toPx(), p)
                    }
                }
            }
        }
        pack.forEachIndexed { i, surah ->
            val (lx, ly) = CONSTELLATION_LABELS[i]
            val name = info[surah]?.latin.orEmpty()
            val description = name + ", " + stringResource(R.string.hafalan_verses, info[surah]?.verses ?: 0)
            Text(if (i == active) stringResource(R.string.learn_star_active, name) else name,
                Modifier.offset(x = sx * lx, y = sy * ly).widthIn(max = sx * (342f - lx) + 24.dp).clickable(role = Role.Button) { onSurah(surah) }
                    .semantics { contentDescription = description },
                fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = if (i == active) FontWeight.SemiBold else FontWeight.Normal,
                color = when { done[i] -> c.onSurface.copy(alpha = .85f); i == active -> accent; else -> c.onSurfaceVariant.copy(alpha = .6f) })
            Box(Modifier.offset(x = sx * CONSTELLATION_POINTS[i].first - 24.dp, y = sy * CONSTELLATION_POINTS[i].second - 24.dp)
                .size(48.dp).clickable { onSurah(surah) }.clearAndSetSemantics {}) {}
        }
    }
}

/** A Juz Amma pack in the roadmap: its title and count, opening to its constellation. */
@Composable
private fun ConstellationCard(packIndex: Int, pack: List<Int>, initiallyExpanded: Boolean, onSurah: (Int) -> Unit) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val packNames = stringArrayResource(R.array.hafalan_packs)
    val memorised = pack.count { Hafalan.done(context, it) }
    var expanded by remember(packIndex) { mutableStateOf(initiallyExpanded) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surfaceVariant.copy(alpha = .58f))
        .border(1.dp, c.outline, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.hafalan_pack, packIndex, packNames[packIndex]), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.hafalan_pack_progress, memorised, pack.size), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            Text(if (expanded) "⌃" else "⌄", Modifier.padding(start = 12.dp), fontSize = 18.sp, color = c.onSurfaceVariant)
        }
        if (expanded) Constellation(pack, onSurah, Modifier.fillMaxWidth().padding(top = 6.dp))
    }
}

/** Iqro 1–6: pick a book, then its lessons one after another; finishing every lesson opens the next book. */
@Composable
private fun Iqro(onBack: () -> Unit) {
    var book by remember { mutableIntStateOf(0) }    // 0 = book list
    var lesson by remember { mutableIntStateOf(0) }  // 0 = lesson list, n = playing lesson n
    var chart by remember { mutableStateOf(false) }
    when {
        chart -> { BackHandler { chart = false }; HijaiyahChartScreen(onBack = { chart = false }) }
        book == 0 -> { BackHandler(onBack = onBack); Books(onBack, onPick = { book = it; lesson = 0 }, onChart = { chart = true }) }
        lesson == 0 -> { BackHandler { book = 0 }; Lessons(book, onBack = { book = 0 }, onLesson = { lesson = it }) }
        else -> { BackHandler { lesson = 0 }; LessonScreen(book, lesson, onNext = { lesson++ }, onExit = { lesson = 0 }) }
    }
}

/** A flat list card; dimmed and not clickable when not [open]. A leading ✓ in [end] is drawn as an accent check mark. */
@Composable
internal fun ListCard(title: String, subtitle: String, end: String, open: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val done = end.startsWith("✓")
    val rest = end.removePrefix("✓").trim()
    Row(Modifier.fillMaxWidth().alpha(if (open) 1f else 0.5f).flat(c.surfaceVariant.copy(alpha = .72f), c.outline, 20.dp)
        .clickable(enabled = open, onClick = onClick).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        if (done) Icon(painterResource(R.drawable.ic_check), stringResource(R.string.done), Modifier.padding(start = 12.dp).size(20.dp), tint = c.primary)
        if (rest.isNotEmpty()) Text(rest, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = if (done) 8.dp else 12.dp))
    }
}

@Composable
private fun Books(onBack: () -> Unit, onPick: (Int) -> Unit, onChart: () -> Unit) {
    val context = LocalContext.current
    val hints = stringArrayResource(R.array.iqro_hints)
    val c = MaterialTheme.colorScheme
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            IconButton(onBack, Modifier.offset(x = (-12).dp)) { Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.hafalan_back), Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            Text(stringResource(R.string.learn_title), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.learn_intro), color = c.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            Text(stringResource(R.string.learn_teacher), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))
        }
        item {
            // Hijaiyah chart card — sits above the Iqro books as a reference table
            Row(Modifier.fillMaxWidth().flat(c.surfaceVariant.copy(alpha = .72f), c.outline, 20.dp).clickable(onClick = onChart).padding(18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).background(c.primary.copy(alpha = .08f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    Text("ح", fontSize = 26.sp, color = c.primary)
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(stringResource(R.string.hijaiyah_chart_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.hijaiyah_chart_subtitle), style = MaterialTheme.typography.bodySmall,
                        color = c.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                }
                Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(18.dp), tint = c.onSurfaceVariant)
            }
        }
        items(Iqro.BOOKS.indices.toList()) { i ->
            val n = i + 1
            val done = Iqro.BOOKS[i].lessons.indices.all { Hijaiyah.lessonDone(context, n, it + 1) }
            val open = Hijaiyah.bookOpen(context, n)
            ListCard(stringResource(R.string.learn_book, n), hints[i], if (!open) stringResource(R.string.learn_locked) else if (done) "✓" else "", open) { onPick(n) }
        }
    }
}

@Composable
private fun Lessons(book: Int, onBack: () -> Unit, onLesson: (Int) -> Unit) {
    val context = LocalContext.current
    val lessons = Iqro.BOOKS[book - 1].lessons
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            IconButton(onBack, Modifier.offset(x = (-12).dp)) { Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.hafalan_back), Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            Text(stringResource(R.string.learn_book, book), style = MaterialTheme.typography.headlineLarge)
            Text(stringArrayResource(R.array.iqro_hints)[book - 1], color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
        }
        items(lessons.indices.toList()) { i ->
            val n = i + 1
            val open = Hijaiyah.lessonOpen(context, book, n)
            ListCard(stringResource(R.string.learn_lesson, n), lessons[i].items.take(4).joinToString("  •  ") { it.ar },
                if (Hijaiyah.lessonDone(context, book, n)) "✓" else if (!open) stringResource(R.string.learn_locked) else "", open) { onLesson(n) }
        }
    }
}

// ---------------------------------------------------------------------------
// Hijaiyah chart
// ---------------------------------------------------------------------------

/**
 * Table of all 28 hijaiyah letters. Columns: letter glyph | name | with fathah (a) | with kasrah (i) | with dhammah (u).
 * Each harakat cell shows the Arabic form above and the Latin reading below.
 * Alif (ا) and Hamzah (ء) are shown with fathah only since they don't combine with kasrah/dhammah the same way as other
 * letters at this introductory level; their i/u cells are left blank.
 */
@Composable
fun HijaiyahChartScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val c = MaterialTheme.colorScheme

    // Build row data from Hijaiyah.LETTERS, skipping Hamzah (shown as variant of Alif in the txt).
    // For letters without a consonant (alif, hamzah), only show the fathah form.
    data class HarRow(val letter: Letter, val cells: List<Pair<String, String>?>)  // (arabic, latin) or null = blank

    val rows = remember {
        Hijaiyah.LETTERS.map { l ->
            val noVowel = l.c.isEmpty()   // alif / hamzah
            HarRow(
                l,
                listOf(
                    l.ar + Mark.A.sign to l.c + Mark.A.vowel,
                    if (noVowel) null else l.ar + Mark.I.sign to l.c + Mark.I.vowel,
                    if (noVowel) null else l.ar + Mark.U.sign to l.c + Mark.U.vowel,
                )
            )
        }
    }

    // Column weights: letter | name | a | i | u
    val colWeights = listOf(0.13f, 0.22f, 0.22f, 0.22f, 0.21f)

    val headerBg  = c.surfaceVariant
    val headerFg  = c.onSurfaceVariant
    val rowEven   = c.surfaceContainerLow
    val rowOdd    = c.surfaceContainerHigh
    val divider   = c.outlineVariant
    val arabicColor = c.onSurface
    val latinColor  = c.onSurfaceVariant

    Column(Modifier.fillMaxSize()) {
        // ---- Title bar ----
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text(stringResource(R.string.hijaiyah_chart_title), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.hijaiyah_chart_subtitle), color = c.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium)
        }

        // ---- Table ----
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, divider, RoundedCornerShape(16.dp))
                .verticalScroll(rememberScrollState())
        ) {
            // Header row
            ChartRow(
                weights = colWeights,
                bg = headerBg,
                dividerColor = headerFg.copy(alpha = 0.2f),
                isHeader = true,
            ) {
                ChartHeaderCell(stringResource(R.string.hijaiyah_col_letter), headerFg, colWeights[0])
                ChartHeaderCell(stringResource(R.string.hijaiyah_col_name),   headerFg, colWeights[1])
                ChartHeaderCell(stringResource(R.string.hijaiyah_col_a),      headerFg, colWeights[2])
                ChartHeaderCell(stringResource(R.string.hijaiyah_col_i),      headerFg, colWeights[3])
                ChartHeaderCell(stringResource(R.string.hijaiyah_col_u),      headerFg, colWeights[4])
            }

            HorizontalDivider(color = divider, thickness = 1.dp)

            rows.forEachIndexed { idx, row ->
                if (idx > 0) HorizontalDivider(color = divider, thickness = 0.5.dp)
                val bg = if (idx % 2 == 0) rowEven else rowOdd
                ChartRow(
                    weights = colWeights,
                    bg = bg,
                    dividerColor = divider,
                    isHeader = false,
                ) {
                    // Letter glyph (RTL)
                    Box(Modifier.weight(colWeights[0]).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(row.letter.ar, fontSize = 24.sp, color = arabicColor,
                                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    VerticalDivider(color = divider, thickness = 0.5.dp)
                    // Name
                    Box(Modifier.weight(colWeights[1]).fillMaxHeight().padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                        Text(row.letter.name, fontSize = 12.sp, color = arabicColor, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(), lineHeight = 16.sp)
                    }
                    VerticalDivider(color = divider, thickness = 0.5.dp)
                    // Harakat cells
                    row.cells.forEachIndexed { ci, cell ->
                        if (ci > 0) VerticalDivider(color = divider, thickness = 0.5.dp)
                        Box(Modifier.weight(colWeights[ci + 2]).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            if (cell != null) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(vertical = 6.dp)) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Text(cell.first, fontSize = 20.sp, color = arabicColor, textAlign = TextAlign.Center)
                                    }
                                    Text(cell.second, fontSize = 11.sp, color = latinColor,
                                        fontStyle = FontStyle.Italic, textAlign = TextAlign.Center,
                                        lineHeight = 14.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartRow(
    weights: List<Float>,
    bg: Color,
    dividerColor: Color,
    isHeader: Boolean,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(bg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

@Composable
private fun RowScope.ChartHeaderCell(label: String, color: Color, weight: Float) {
    Box(Modifier.weight(weight).padding(vertical = 10.dp, horizontal = 4.dp), contentAlignment = Alignment.Center) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), lineHeight = 14.sp)
    }
}
