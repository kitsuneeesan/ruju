package com.kitsuneeesan.ruju

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Which guides were followed to their last step, for the ring on the Learn tab. */
internal object GuideProgress {
    /** Wudhu, dzikir and the five prayers. */
    const val COUNT = 7
    private fun prefs(c: android.content.Context) = c.getSharedPreferences("pray_guide", android.content.Context.MODE_PRIVATE)
    fun done(c: android.content.Context) = prefs(c).getStringSet("read", emptySet())!!.size
    fun markRead(c: android.content.Context, guide: Int) {
        val read = prefs(c).getStringSet("read", emptySet())!!
        if ("$guide" !in read) prefs(c).edit().putStringSet("read", read + "$guide").apply()
    }
}

/** Wudhu, the dzikir and the five daily prayers (the order of [Prayer.guide]). */
@Composable
fun PrayerGuideScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var pick by remember { mutableIntStateOf(-1) }
    if (pick < 0) { BackHandler(onBack = onBack); GuideList(onBack, onPick = { pick = it }) }
    else { BackHandler { pick = -1 }; GuideDetail(Prayer.guide(pick), onEnd = { GuideProgress.markRead(context, pick) }) { pick = -1 } }
}

@Composable
private fun GuideList(onBack: () -> Unit, onPick: (Int) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            IconButton(onBack, Modifier.offset(x = (-12).dp)) { Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.hafalan_back), Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            Text(stringResource(R.string.pray_title), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.pray_intro), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
        }
        items(7) { i ->
            PrayerGuideCard(Prayer.guide(i), when (i) {
                0 -> stringResource(R.string.pray_wudhu_hint)
                1 -> stringResource(R.string.pray_dzikir_hint)
                else -> stringResource(R.string.pray_rakahs, Prayer.RAKAHS[i - 2])
            }) { onPick(i) }
        }
    }
}

@Composable
private fun PrayerGuideCard(guide: Guide, hint: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surfaceVariant.copy(alpha = .72f))
        .border(1.dp, c.outline, RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(c.primary.copy(alpha = .08f)), Alignment.Center) {
            PoseIcon(guide.sections.firstOrNull()?.steps?.firstOrNull()?.pose ?: Pose.STAND, Modifier.size(40.dp), c.primary)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(guide.title.text, style = MaterialTheme.typography.titleMedium)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
        }
        Text("›", fontSize = 26.sp, color = c.onSurfaceVariant)
    }
}

private fun quranPassages(titleEn: String): Triple<Int, Int, Int>? = when {
    titleEn == "Al-Fatihah" -> Triple(1, 0, 7)
    titleEn == "Al-Ikhlas" -> Triple(112, 0, 4)
    titleEn == "Al-Falaq" -> Triple(113, 0, 5)
    titleEn == "An-Nas" -> Triple(114, 0, 6)
    titleEn.startsWith("Ayat Kursi") -> Triple(2, 254, 1)
    titleEn.contains("Al-Baqarah 201") -> Triple(2, 200, 1)
    else -> null
}

/**
 * One step at a time (Sholat mockup): the pose in its orbit, the movement, and the reading card. Tap the left or right
 * half, or the ‹ › buttons, to move between steps.
 */
@Composable
private fun GuideDetail(guide: Guide, onEnd: () -> Unit, onBack: () -> Unit) {
    val steps = remember(guide) { guide.sections.flatMap { section -> section.steps.map { section.title.text to it } } }
    var index by remember(guide) { mutableIntStateOf(0) }
    var shortSurah by remember(guide) { mutableIntStateOf(Hafalan.PACKS[1].random()) }
    LaunchedEffect(index) { if (index == steps.lastIndex) onEnd() }
    DisposableEffect(guide, index) { onDispose { Audio.stop() } }
    val (sectionName, step) = steps[index]
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val isShortSurah = step.title.en == "A short surah"
    val shortAyahs = remember(isShortSurah, shortSurah) { if (isShortSurah) Hafalan.all(context).getValue(shortSurah) else null }
    val shortName = remember(isShortSurah, shortSurah) {
        if (isShortSurah) Surahs.all(context).firstOrNull { it.n == shortSurah }?.latin.orEmpty() else ""
    }
    val still = reduceMotion()
    val denominator = steps.size.coerceAtLeast(1)
    val activeSegment = ((index + 1) * 10f / denominator).toInt().coerceIn(0, 9)
    val previous = stringResource(R.string.pray_previous_step)
    val next = stringResource(R.string.pray_next_step)
    Column(Modifier.fillMaxSize()
        .pointerInput(denominator) {
            detectTapGestures { tap ->
                if (tap.x < size.width / 2f) index = (index - 1).coerceAtLeast(0)
                else index = (index + 1).coerceAtMost(denominator - 1)
            }
        }
        .semantics {
            customActions = listOf(
                CustomAccessibilityAction(previous) { if (index > 0) { index--; true } else false },
                CustomAccessibilityAction(next) { if (index < denominator - 1) { index++; true } else false },
            )
        }
        .padding(start = 24.dp, top = 16.dp, end = 24.dp, bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeaderIcon(R.drawable.ic_chevron_left, stringResource(R.string.hafalan_back), onBack, Modifier.offset(x = (-10).dp))
            Column(Modifier.weight(1f).offset(x = (-10).dp)) {
                Text(guide.title.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(sectionName, fontSize = 12.sp, color = c.onSurfaceVariant)
            }
            Text(stringResource(R.string.pray_step_count, index + 1, denominator), fontSize = 12.sp, color = c.onSurfaceVariant)
        }
        SegmentBar(10, activeSegment, c.onSurface, Modifier.fillMaxWidth().padding(top = 14.dp), gap = 4.dp)
        val readingScroll = key(index) { rememberScrollState() }
        Column(Modifier.weight(1f).verticalScroll(readingScroll), horizontalAlignment = Alignment.CenterHorizontally) {
            val poseSize = if (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 740) 174.dp else 218.dp
            val orbit = if (still) null else rememberInfiniteTransition(label = "prayer-orbit").animateFloat(
                0f, 360f, infiniteRepeatable(tween(24_000, easing = LinearEasing)), label = "prayer-orbit-angle",
            )
            Box(Modifier.padding(top = 24.dp).size(poseSize), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().clearAndSetSemantics {}) {
                    val r = size.minDimension / 2f
                    drawCircle(c.onSurface.copy(alpha = .05f), r * .945f, style = Stroke(1.dp.toPx()))
                    drawCircle(c.primary.copy(alpha = .03f), r * .727f)
                    drawCircle(c.onSurface.copy(alpha = .07f), r * .727f, style = Stroke(1.dp.toPx()))
                    rotate(orbit?.value ?: 0f, center) {
                        val dot = Offset(center.x, center.y - r * .945f)
                        drawCircle(c.primary.copy(alpha = .15f), 8.dp.toPx(), dot)
                        drawCircle(c.primary, 3.dp.toPx(), dot)
                    }
                }
                AnimatedContent(
                    targetState = step.pose,
                    transitionSpec = {
                        if (still) EnterTransition.None togetherWith ExitTransition.None
                        else (fadeIn(tween(500, easing = RiseEasing)) + scaleIn(tween(500, easing = RiseEasing), initialScale = .85f)) togetherWith fadeOut(tween(150))
                    },
                    label = "prayer-pose",
                ) { pose ->
                    PoseIcon(pose, Modifier.size(poseSize * (120f / 220f)).offset(y = poseSize * (-4f / 220f)), c.primary)
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Overline(stringResource(R.string.pray_movement), spacing = .18f)
                Text(step.title.text, Modifier.padding(top = 4.dp), fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                val rawNote = step.note?.text.orEmpty()
                val instruction = if (isShortSurah && shortName.isNotEmpty()) rawNote.replace("Al-Ikhlas", shortName) else rawNote
                if (instruction.isNotBlank()) Text(instruction, Modifier.padding(top = 4.dp).widthIn(max = 300.dp), fontSize = 13.sp, lineHeight = 20.sp,
                    color = c.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            val displayArabic = shortAyahs?.joinToString("\n") { it.text } ?: step.arabic
            val displayRead = shortAyahs?.joinToString("\n") { it.latin } ?: step.read
            val displayMeaning = shortAyahs?.joinToString("\n") { it.meaning } ?: step.meaning?.tr(context)
            // No repeat count in the data, so the card names the step's section instead.
            if (displayArabic.isNotEmpty() || displayRead.isNotEmpty() || displayMeaning != null) Column(
                Modifier.padding(top = 18.dp).fillMaxWidth().flat(c.onSurface.copy(alpha = .03f), c.onSurface.copy(alpha = .07f), 20.dp).padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Overline(stringResource(R.string.pray_reading), Modifier.weight(1f), fontSize = 11.sp)
                    Text(if (isShortSurah && shortName.isNotEmpty()) "$sectionName · $shortName" else sectionName, fontSize = 11.sp, color = c.primary)
                    if (isShortSurah) IconButton({
                        Audio.stop()
                        shortSurah = (Hafalan.PACKS[1] - shortSurah).random()
                    }, Modifier.size(36.dp)) {
                        Icon(painterResource(R.drawable.ic_shuffle), stringResource(R.string.murottal_shuffle), Modifier.size(18.dp), tint = c.primary)
                    }
                    val quran = if (isShortSurah && shortAyahs != null) Triple(shortSurah, 0, shortAyahs.size) else quranPassages(step.title.en)
                    if (quran != null) VerseRunSound(quran.first, quran.second, quran.third, autoPlay = false)
                    else PraySound(displayArabic)
                }
                if (displayArabic.isNotEmpty()) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(displayArabic, Modifier.fillMaxWidth().padding(top = 4.dp), fontSize = 26.sp, lineHeight = 44.sp, textAlign = TextAlign.Center)
                }
                if (displayRead.isNotEmpty()) Text(displayRead, fontSize = 13.sp, lineHeight = 19.sp, fontStyle = FontStyle.Italic,
                    color = c.onSurface.copy(alpha = .8f), textAlign = TextAlign.Center)
                displayMeaning?.let { Text(it, fontSize = 12.sp, lineHeight = 18.sp, color = c.onSurfaceVariant, textAlign = TextAlign.Center) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(Triple(R.drawable.ic_chevron_left, previous, -1), Triple(R.drawable.ic_chevron_right, next, 1)).forEach { (icon, label, dir) ->
                val target = index + dir
                OutlinedIconButton({ index = target }, Modifier.size(52.dp), enabled = target in 0 until denominator,
                    border = BorderStroke(1.dp, c.onSurface.copy(alpha = .1f))) {
                    Icon(painterResource(icon), label, Modifier.size(20.dp))
                }
            }
        }
    }
}

/** Pictograms use the 120×112 drawing area from the prayer guide mockup. */
private class Fig(val head: Pair<Float, Float>, vararg val lines: FloatArray)

private fun l(vararg v: Float) = v

private val FIGS = mapOf(
    Pose.STAND to Fig(60f to 18f, l(60f, 34f, 60f, 68f), l(60f, 68f, 55f, 106f), l(60f, 68f, 65f, 106f), l(60f, 38f, 53f, 66f), l(60f, 38f, 67f, 66f)),
    Pose.RAISE to Fig(60f to 18f, l(60f, 34f, 60f, 68f), l(60f, 68f, 55f, 106f), l(60f, 68f, 65f, 106f), l(60f, 38f, 48f, 42f, 46f, 26f), l(60f, 38f, 72f, 42f, 74f, 26f)),
    Pose.HEART to Fig(60f to 18f, l(60f, 34f, 60f, 68f), l(60f, 68f, 55f, 106f), l(60f, 68f, 65f, 106f), l(60f, 38f, 48f, 53f, 64f, 47f), l(60f, 38f, 72f, 53f, 55f, 46f)),
    Pose.DROP to Fig(60f to 18f, l(60f, 34f, 60f, 68f), l(60f, 68f, 55f, 106f), l(60f, 68f, 65f, 106f), l(60f, 38f, 72f, 50f, 86f, 43f), l(60f, 38f, 53f, 66f)),
    Pose.RUKU to Fig(92f to 46f, l(80f, 52f, 42f, 54f), l(42f, 54f, 44f, 106f), l(42f, 54f, 49f, 106f), l(76f, 57f, 52f, 82f)),
    Pose.ITIDAL to Fig(60f to 18f, l(60f, 34f, 60f, 68f), l(60f, 68f, 55f, 106f), l(60f, 68f, 65f, 106f), l(60f, 38f, 53f, 66f), l(60f, 38f, 67f, 66f)),
    Pose.DUA to Fig(60f to 18f, l(60f, 34f, 60f, 68f), l(60f, 68f, 55f, 106f), l(60f, 68f, 65f, 106f),
        l(57f, 38f, 46f, 57f, 40f, 43f, 35f, 39f), l(63f, 38f, 74f, 57f, 80f, 43f, 85f, 39f)),
    Pose.SUJUD to Fig(96f to 102f, l(42f, 70f, 84f, 92f), l(42f, 70f, 52f, 106f), l(52f, 106f, 22f, 106f), l(82f, 94f, 88f, 106f, 98f, 106f)),
    Pose.SIT to Fig(62f to 46f, l(61f, 58f, 55f, 85f, 80f, 105f), l(80f, 105f, 31f, 106f), l(60f, 63f, 72f, 83f, 77f, 99f)),
    Pose.SIT_FINGER to Fig(62f to 46f, l(61f, 58f, 55f, 85f, 80f, 105f), l(80f, 105f, 31f, 106f), l(60f, 63f, 72f, 83f, 79f, 98f, 85f, 92f)),
    Pose.SALAM to Fig(70f to 46f, l(61f, 58f, 55f, 85f, 80f, 105f), l(80f, 105f, 31f, 106f), l(60f, 63f, 72f, 83f, 77f, 99f)),
)

@Composable
fun PoseIcon(pose: Pose, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    if (pose in WUDHU_ILLUSTRATED_POSES) {
        WudhuIllustration(pose, modifier, color)
        return
    }
    val fig = FIGS.getValue(pose)
    val ground = MaterialTheme.colorScheme.onSurface.copy(alpha = .15f)
    Canvas(modifier) {
        val s = size.minDimension / 120f
        val left = (size.width - 120f * s) / 2f
        val top = (size.height - 120f * s) / 2f
        fun p(x: Float, y: Float) = Offset(left + x * s, top + y * s)
        drawLine(ground, p(4f, 112f), p(116f, 112f), s, StrokeCap.Round)
        for (v in fig.lines) {
            val path = Path().apply {
                moveTo(p(v[0], v[1]).x, p(v[0], v[1]).y)
                for (i in 1 until v.size / 2) {
                    val point = p(v[2 * i], v[2 * i + 1])
                    lineTo(point.x, point.y)
                }
            }
            drawPath(path, color, style = Stroke(7f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        drawCircle(color, 8f * s, p(fig.head.first, fig.head.second))
    }
}
