package com.kitsuneeesan.ruju

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.delay

internal fun arabic(s: String) = s.any { it.code in 0x0600..0x06FF }

/** [size] in sp, shrunk for longer text so words and verses still fit. */
internal fun fit(text: String, size: Int): Int {
    val n = text.lines().maxOf { it.length }
    return when {
        n <= 4 -> size
        n <= 10 -> size * 2 / 3
        n <= 20 -> size / 2
        else -> size * 2 / 5
    }
}

private sealed interface Step {
    class Card(val item: Item) : Step
    /** Shows [prompt] with "?" under it; picking [answer] among [options] replaces the "?" with [reveal]. */
    class Choose(val prompt: String, val reveal: String, val options: List<String>, val answer: String) : Step
    class YesNo(val shown: Item, val asked: Item) : Step
    class Match(val items: List<Item>) : Step
    data object Quiz : Step
}

/** Every card, then up to five picks, rule picks (in lessons that teach rules) and yes/no questions, then drag & drop, then the quiz. */
private fun steps(lesson: Lesson, rnd: Random, pool: List<Item>): List<Step> {
    val items = lesson.items
    // A wrong option that looks or sounds alike, with the same letter count, from what has been taught so far.
    fun other(i: Item) = Hijaiyah.alike(i, pool, rnd, 1).firstOrNull() ?: items.first { it.ar != i.ar }
    fun some() = items.shuffled(rnd).take(5)
    val rules = if (lesson.rules.isEmpty()) emptyList() else some().map { i ->
        Step.Choose(i.ar, i.note, listOf(i.note, lesson.rules.filter { it != i.note }.random(rnd)).shuffled(rnd), i.note)
    }
    return items.map { Step.Card(it) } +
        some().map { i -> Step.Choose(i.read, i.ar, listOf(i.ar, other(i).ar).shuffled(rnd), i.ar) } +
        rules +
        some().map { i -> Step.YesNo(if (rnd.nextBoolean()) i else other(i), i) } +
        Step.Match(items.shuffled(rnd).take(4)) + Step.Quiz
}

/** Lesson [n] of Iqro [book]: its steps in order, then the completion screen. */
@Composable
fun LessonScreen(book: Int, n: Int, onNext: () -> Unit, onExit: () -> Unit) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val lessons = Iqro.BOOKS[book - 1].lessons
    // As shown: English notes, rules and waqaf meanings in Indonesian when the app is (Iqro.note).
    val lesson = remember(book, n) { Iqro.shown(lessons[n - 1]) }
    val pool = remember(book, n) { lessons.take(n).flatMap { it.items }.map(Iqro::shown) }
    val steps = remember(book, n) { steps(lesson, Random.Default, pool) }
    var index by remember(book, n) { mutableIntStateOf(0) }
    var score by remember(book, n) { mutableStateOf(0 to 0) }
    val title = stringResource(R.string.learn_book_lesson, book, n)
    val page = Modifier.fillMaxSize().padding(start = 24.dp, top = 16.dp, end = 24.dp, bottom = 24.dp)
    when (val s = steps.getOrNull(index)) {
        null -> Column(page) {
            LaunchedEffect(book, n) { Hijaiyah.lessonFinish(context, book, n) }
            Done(stringResource(R.string.learn_score, score.first, score.second) + "\n" + stringResource(R.string.learn_well_done_hint),
                onExit, R.string.learn_lessons, overline = title,
                next = if (n < lessons.size) stringResource(R.string.learn_next_lesson) else null, onNext = onNext)
        }
        // Taken again (Try again, or a lesson already done): other syllables of the same kind, not the ones just seen.
        Step.Quiz -> QuizStep({ attempt ->
            if (attempt == 0 && !Hijaiyah.lessonDone(context, book, n)) Hijaiyah.questions(lesson, pool = pool)
            else Iqro.shown(Iqro.fresh(book, n, Random.nextInt())).let { Hijaiyah.questions(it, pool = pool + it.items) }
        }, { score = it; index++ }, onExit, overline = title)
        else -> Column(page) {
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeaderIcon(R.drawable.ic_chevron_left, stringResource(R.string.hafalan_back), onExit, Modifier.offset(x = (-10).dp))
                Column(Modifier.weight(1f).offset(x = (-10).dp)) {
                    Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text(stringArrayResource(R.array.iqro_hints)[book - 1], fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                // Syllables read while reading; practice steps done (before the quiz) after.
                val rows = lesson.items.size
                val (done, of) = if (s is Step.Card) index to rows else index - rows to steps.size - 1 - rows
                Text(stringResource(R.string.pray_step_count, done, of), fontSize = 12.sp, color = c.onSurfaceVariant)
            }
            val next = { index++; Unit }
            when (s) {
                is Step.Card -> Rows(lesson.items, index, next) { index = lesson.items.size }
                is Step.Choose -> ChooseStep(s, next)
                is Step.YesNo -> YesNoStep(s, next)
                is Step.Match -> MatchStep(s, next)
                else -> {}
            }
        }
    }
}

/**
 * The lesson's syllables as rows (Iqro mockup): read ones ticked, the one to read now lit. Tapping it moves on; the
 * pill goes straight to practice.
 */
@Composable
private fun Rows(items: List<Item>, active: Int, onRead: () -> Unit, onPractice: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.forEachIndexed { i, item ->
                val now = i == active
                Row(Modifier.fillMaxWidth().rise(150 + 70 * i).heightIn(min = 66.dp)
                    .flat(if (now) c.primary.copy(alpha = .07f) else c.onSurface.copy(alpha = .02f), if (now) c.primary else c.onSurface.copy(alpha = .07f),
                        width = if (now) 1.5.dp else 1.dp)
                    .clickable(enabled = now, onClick = onRead).padding(horizontal = 18.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(18.dp), Alignment.Center) {
                        if (i < active) Icon(painterResource(R.drawable.ic_check), stringResource(R.string.done), Modifier.size(16.dp), tint = c.primary)
                    }
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(item.read, fontSize = 13.sp, color = if (now) c.onSurface else c.onSurfaceVariant)
                        if (item.note.isNotEmpty()) Text(item.note, fontSize = 11.sp, lineHeight = 14.sp, color = c.onSurfaceVariant)
                    }
                    Text(item.ar, Modifier.padding(start = 12.dp).widthIn(max = 220.dp), fontSize = 34.sp, lineHeight = 50.sp, letterSpacing = 1.sp)
                }
            }
        }
        PillButton(stringResource(R.string.learn_practice), onPractice, Modifier.padding(top = 18.dp), filled = false)
    }
}

/** A tile showing [text] (shrunk to fit unless [shrink] is false), outlined mint/rose once [state] is true/false. */
@Composable
private fun Tile(text: String, size: Int, state: Boolean?, modifier: Modifier = Modifier, shrink: Boolean = true, onClick: (() -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    val tint = when (state) { true -> c.tertiary; false -> c.error; null -> null }
    val sp = if (shrink) fit(text, size) else size
    Box(modifier.flat(tint?.copy(alpha = .08f) ?: c.onSurface.copy(alpha = .03f), tint ?: c.onSurface.copy(alpha = .08f), 20.dp, if (tint != null) 1.5.dp else 1.dp)
        .let { if (onClick != null) it.clickable { onClick() } else it }.padding(12.dp), Alignment.Center) {
        Text(text, fontSize = sp.sp, lineHeight = (sp * 1.5f).sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ChooseStep(s: Step.Choose, onDone: () -> Unit) {
    var wrong by remember(s) { mutableStateOf<String?>(null) }
    var right by remember(s) { mutableStateOf(false) }
    if (right) LaunchedEffect(s) { delay(600); onDone() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Tile(s.prompt + "\n" + if (right) s.reveal else "?", 72, null, Modifier.fillMaxWidth().heightIn(min = 280.dp))
        Row(Modifier.padding(top = 28.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            s.options.forEach { o ->
                // Rule names wrap at words instead of shrinking letter by letter.
                Tile(o, if (arabic(o)) 56 else 22, if (right && o == s.answer) true else if (wrong == o) false else null,
                    Modifier.weight(1f).heightIn(min = 120.dp), shrink = arabic(o)) {
                    if (!right) { if (o == s.answer) right = true else wrong = o }
                }
            }
        }
    }
}

@Composable
private fun YesNoStep(s: Step.YesNo, onDone: () -> Unit) {
    var wrong by remember(s) { mutableStateOf<Boolean?>(null) }
    var right by remember(s) { mutableStateOf<Boolean?>(null) }
    if (right != null) LaunchedEffect(s) { delay(600); onDone() }
    val truth = s.shown.ar == s.asked.ar
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Tile(s.asked.read + "\n=\n" + s.shown.ar, 44, null, Modifier.fillMaxWidth().heightIn(min = 240.dp))
        Row(Modifier.padding(top = 28.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            listOf(true to R.string.learn_yes, false to R.string.learn_no).forEach { (answer, label) ->
                Tile(stringResource(label), 24, if (right == answer) true else if (wrong == answer) false else null, Modifier.weight(1f).height(80.dp)) {
                    if (right == null) { if (answer == truth) right = answer else wrong = answer }
                }
            }
        }
    }
}

/** Drag each Arabic chip onto the slot carrying its reading; a wrong drop snaps back. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatchStep(s: Step.Match, onDone: () -> Unit) {
    val slots = remember(s) { mutableStateMapOf<Item, Rect>() }
    val filled = remember(s) { mutableStateListOf<Item>() }
    val chips = remember(s) { s.items.shuffled() }
    if (filled.size == s.items.size) LaunchedEffect(s) { delay(600); onDone() }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        s.items.chunked(2).forEach { row ->
            Row(Modifier.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { item ->
                    Tile(item.read + "\n" + if (item in filled) item.ar else "?", 40, if (item in filled) true else null,
                        Modifier.weight(1f).heightIn(min = 140.dp).onGloballyPositioned { slots[item] = it.boundsInRoot() })
                }
            }
        }
        FlowRow(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // A placed chip stays as an invisible placeholder so the others don't shift.
            chips.forEach { item ->
                key(item.ar) { Chip(item, placed = item in filled) { center -> if (slots[item]?.contains(center) == true) filled += item } }
            }
        }
    }
}

@Composable
private fun Chip(item: Item, placed: Boolean, onDrop: (Offset) -> Unit) {
    val c = MaterialTheme.colorScheme
    var off by remember { mutableStateOf(Offset.Zero) }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    var dragging by remember { mutableStateOf(false) }
    val size = fit(item.ar, 36)
    Box(
        Modifier.widthIn(min = 72.dp).heightIn(min = 72.dp).zIndex(if (dragging) 1f else 0f).alpha(if (placed) 0f else 1f)
            .offset { IntOffset(off.x.roundToInt(), off.y.roundToInt()) }
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .pointerInput(item, placed) {
                if (placed) return@pointerInput
                detectDragGestures(onDragStart = { dragging = true },
                    onDragEnd = { dragging = false; onDrop(bounds.center); off = Offset.Zero },
                    onDragCancel = { dragging = false; off = Offset.Zero }) { ch, d -> ch.consume(); off += d }
            }
            // Opaque, so a chip dragged over the slots stays readable.
            .flat(c.surfaceVariant, if (dragging) c.primary else c.onSurface.copy(alpha = .12f), 16.dp, if (dragging) 1.5.dp else 1.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        Alignment.Center,
    ) { Text(item.ar, fontSize = size.sp, lineHeight = (size * 1.5f).sp) }
}

/**
 * The lesson's quiz (Kuis mockup): [Hijaiyah.QUIZ] questions with four options; getting [Hijaiyah.needed] right finishes
 * it with (right, asked), otherwise it starts over. ✕ calls [onExit]; [overline] names the quiz; [verses] numbers the
 * verses a prompt shows; [onLatin], when given, lets the transliteration level be changed from here.
 */
@Composable
internal fun QuizStep(
    makeQuestions: (attempt: Int) -> List<Question>, onDone: (score: Pair<Int, Int>) -> Unit, onExit: () -> Unit,
    overline: String = "",
    onShow: (Question) -> Unit = {}, onPick: (Question, Boolean) -> Unit = { _, _ -> },
    autoNext: Boolean = false,
    aside: @Composable (q: Question, option: String?, answered: Boolean) -> Unit = { _, _, _ -> },
    holdOutro: suspend () -> Unit = {},
    outro: (@Composable (finish: () -> Unit) -> Unit)? = null,
    latin: Latin = Latin.ALWAYS,
    onLatin: ((Latin) -> Unit)? = null,
    verses: (Question) -> IntRange? = { null },
) {
    var attempt by remember { mutableIntStateOf(0) }
    val questions = remember(attempt) { makeQuestions(attempt) }
    var index by remember(attempt) { mutableIntStateOf(0) }
    var score by remember(attempt) { mutableIntStateOf(0) }
    var chosen by remember(attempt, index) { mutableStateOf<String?>(null) }
    val needed = Hijaiyah.needed(questions.size)
    LaunchedEffect(attempt, index) { if (index < questions.size) onShow(questions[index]) }
    // After the last question is answered right (and [holdOutro] lets go), [outro] takes the screen; its finish = Finish.
    var outroOn by remember(attempt) { mutableStateOf(false) }
    if (outroOn && outro != null) {
        Box(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
            outro { if (score >= needed) onDone(score to questions.size) else { outroOn = false; index++ } }
        }
        return
    }
    val c = MaterialTheme.colorScheme
    val q = questions.getOrNull(index)
    val last = index + 1 == questions.size
    // A right pick moves on by itself (never on the last question, which waits for Finish).
    val auto = autoNext && q != null && chosen == q.answer && !last
    val segments = minOf(questions.size, 10)
    Column(Modifier.fillMaxSize().padding(top = 16.dp, bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HeaderIcon(R.drawable.ic_close, stringResource(R.string.learn_quiz_exit), onExit, Modifier.offset(x = (-10).dp))
            SegmentBar(segments, if (q == null) segments else index * segments / questions.size, c.primary.copy(alpha = .55f),
                Modifier.weight(1f).offset(x = (-10).dp), fill = true)
            Text(stringResource(R.string.pray_step_count, minOf(index + 1, questions.size), questions.size), fontSize = 12.sp, color = c.onSurfaceVariant)
        }
        if (overline.isNotEmpty() || onLatin != null) Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Overline(overline, Modifier.weight(1f))
            if (onLatin != null) LatinChip(latin, onLatin)
        }
        val scroll = key(attempt, index) { rememberScrollState() }
        // Padded inside the scroll, so the right answer's glow isn't cut at the sides.
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 24.dp)) {
            if (q == null) Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$score / ${questions.size}", fontSize = 56.sp, fontWeight = FontWeight.Light)
                Text(stringResource(R.string.learn_quiz_retry, needed, questions.size), Modifier.padding(vertical = 12.dp), fontSize = 14.sp,
                    color = c.onSurfaceVariant, textAlign = TextAlign.Center)
            } else key(attempt, index) {
                fun latinOf(text: String) = if (latin == Latin.ALWAYS || latin == Latin.AFTER && chosen != null) q.latin[text] else null
                val promptSp = if (arabic(q.prompt)) fit(q.prompt, 76) else 30
                Column(Modifier.padding(top = 18.dp).rise(100).fillMaxWidth().flat(c.onSurface.copy(alpha = .03f), c.onSurface.copy(alpha = .07f), 22.dp)
                    .padding(start = 18.dp, top = 22.dp, end = 18.dp, bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    verses(q)?.let {
                        Text(if (it.first == it.last) stringResource(R.string.murottal_ayah, it.first) else stringResource(R.string.hafalan_part, it.first, it.last),
                            fontSize = 11.sp, color = c.onSurfaceVariant)
                    }
                    Text(q.prompt, fontSize = promptSp.sp, lineHeight = (promptSp * 1.7f).sp, textAlign = TextAlign.Center)
                    latinOf(q.prompt)?.let { Text(it, fontSize = 13.sp, fontStyle = FontStyle.Italic, color = c.onSurfaceVariant, textAlign = TextAlign.Center) }
                    // The recitation, if the caller has one: a thin ring around it; nothing when it draws nothing.
                    val ring = c.onSurface.copy(alpha = .1f)
                    Box(Modifier.drawBehind { if (size.minDimension > 0f) drawCircle(ring, 20.dp.toPx(), style = Stroke(1.dp.toPx())) }, Alignment.Center) {
                        aside(q, null, chosen != null)
                    }
                }
                Column(Modifier.padding(top = 20.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    q.options.forEachIndexed { i, option ->
                        val state = when {
                            chosen == null -> null
                            option == q.answer -> true
                            option == chosen -> false
                            else -> null
                        }
                        Option(option, latinOf(option), state, 250 + 80 * i,
                            { if (chosen == null) { chosen = option; if (option == q.answer) score++; onPick(q, option == q.answer) } }) {
                            if (chosen != null && !auto) aside(q, option, true)
                        }
                    }
                }
                // A right pick moves on by itself after a moment, so the mint flash is seen.
                if (auto) LaunchedEffect(chosen) { delay(350); index++ }
                if (outro != null && last && chosen == q.answer) LaunchedEffect(chosen) { delay(700); holdOutro(); outroOn = true }
            }
        }
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            when {
                q == null -> PillButton(stringResource(R.string.learn_again), { attempt++ })
                chosen == null -> Box(Modifier.height(52.dp), Alignment.Center) {
                    Text(stringResource(R.string.learn_pick), fontSize = 12.sp, color = c.onSurfaceVariant)
                }
                else -> {
                    val right = chosen == q.answer
                    Text(stringResource(if (right) R.string.learn_right else R.string.learn_wrong), Modifier.padding(bottom = 10.dp),
                        fontSize = 13.sp, color = if (right) c.tertiary else c.error)
                    if (auto) Spacer(Modifier.height(52.dp))
                    else PillButton(stringResource(if (last) R.string.learn_finish else R.string.learn_next),
                        { if (last && score >= needed) onDone(score to questions.size) else index++ })
                }
            }
        }
    }
}

/**
 * An answer card: Arabic to the right, other text and the transliteration to the left. Once answered, the right one
 * turns mint with a glow spreading out and the wrong pick rose with a shake; [end] sits at its far side.
 */
@Composable
private fun Option(text: String, latin: String?, state: Boolean?, delayMs: Int, onClick: () -> Unit, end: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val still = reduceMotion()
    val shake = remember { Animatable(0f) }
    val glow = remember { Animatable(1f) }  // 1 = spread out and gone
    LaunchedEffect(state) {
        if (still) return@LaunchedEffect
        if (state == true) { glow.snapTo(0f); glow.animateTo(1f, tween(900, easing = EaseOut)) }
        if (state == false) shake.animateTo(0f, keyframes { durationMillis = 450; -6f at 90; 5f at 180; -3f at 270; 2f at 360 })
    }
    val tint = when (state) { true -> c.tertiary; false -> c.error; null -> null }
    val isArabic = arabic(text)
    Row(Modifier.fillMaxWidth().rise(delayMs)
        .graphicsLayer { translationX = shake.value.dp.toPx() }
        .drawBehind {
            val g = glow.value
            if (g < 1f) {
                val s = 14.dp.toPx() * g
                drawRoundRect(c.tertiary.copy(alpha = .45f * (1f - g)), Offset(-s / 2, -s / 2), Size(size.width + s, size.height + s),
                    CornerRadius(18.dp.toPx() + s / 2), style = Stroke(s))
            }
        }
        .heightIn(min = 64.dp)
        .flat(tint?.copy(alpha = if (state == true) .08f else .07f) ?: c.onSurface.copy(alpha = .02f), tint ?: c.onSurface.copy(alpha = .08f),
            width = if (tint != null) 1.5.dp else 1.dp)
        .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(22.dp), Alignment.Center) {
            if (tint != null) Icon(painterResource(if (state == true) R.drawable.ic_check_circle else R.drawable.ic_x_circle),
                stringResource(if (state == true) R.string.learn_right else R.string.learn_wrong), Modifier.size(20.dp), tint = tint)
        }
        // Start alignment follows the text: Arabic to the right, Latin to the left.
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text, Modifier.fillMaxWidth(), fontSize = if (isArabic) 21.sp else 16.sp, lineHeight = if (isArabic) 34.sp else 22.sp)
            latin?.let { Text(it, Modifier.fillMaxWidth(), fontSize = 12.sp, fontStyle = FontStyle.Italic, color = c.onSurfaceVariant) }
        }
        end()
    }
}

/** "Latin: Always": tapping steps through always → after answering → never. */
@Composable
private fun LatinChip(latin: Latin, onLatin: (Latin) -> Unit) {
    val c = MaterialTheme.colorScheme
    val level = stringResource(listOf(R.string.hafalan_latin_always, R.string.hafalan_latin_after, R.string.hafalan_latin_never)[latin.ordinal])
    val shape = RoundedCornerShape(16.dp)
    Text(stringResource(R.string.learn_latin_chip, level),
        Modifier.minimumInteractiveComponentSize().clip(shape).border(1.dp, c.onSurface.copy(alpha = .1f), shape)
            .clickable(role = Role.Button) { onLatin(Latin.entries[(latin.ordinal + 1) % Latin.entries.size]) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        fontSize = 11.sp, color = c.onSurfaceVariant)
}

/**
 * The end of a lesson or quiz (KuisSelesai mockup). With [starSurah] its star lights up in its pack's constellation,
 * over the surah's names and its review schedule; otherwise a lone star over [overline] and [title]. [line] says how it
 * went. [next] (with [onNext]) is the main action when given; otherwise leaving ([exitLabel]) is.
 */
@Composable
internal fun Done(line: String, onExit: () -> Unit, exitLabel: Int, starSurah: Int? = null, overline: String = "",
                  title: String = stringResource(R.string.learn_well_done), next: String? = null, onNext: () -> Unit = {}) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val surah = remember(starSurah) { starSurah?.let { s -> Surahs.all(context).firstOrNull { it.n == s } } }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        HeaderIcon(R.drawable.ic_close, stringResource(R.string.murottal_close), onExit, Modifier.align(Alignment.Start).offset(x = (-10).dp))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            CompletionConstellation(starSurah, Modifier.padding(top = 8.dp).fillMaxWidth().height(230.dp))
            val top = if (surah != null) stringResource(R.string.learn_new_star) else overline
            if (top.isNotEmpty()) Overline(top, Modifier.padding(top = 4.dp).rise(1100), spacing = .18f)
            surah?.let { Text(it.ar, Modifier.padding(top = 8.dp).rise(1200), fontSize = 34.sp, lineHeight = 48.sp) }
            Text(surah?.let { stringResource(R.string.learn_memorised, it.latin) } ?: title, Modifier.padding(top = if (surah == null) 8.dp else 0.dp).rise(1300),
                fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            Text(line, Modifier.padding(top = 6.dp).rise(1300), fontSize = 14.sp, lineHeight = 20.sp, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
            if (surah != null) Row(Modifier.padding(top = 24.dp).rise(1450).fillMaxWidth().border(1.dp, c.onSurface.copy(alpha = .06f), RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(R.drawable.ic_calendar), null, Modifier.size(20.dp), tint = c.primary)
                Text(stringResource(R.string.learn_murajaah_plan), fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
        if (next == null) PillButton(stringResource(exitLabel), onExit, Modifier.padding(top = 12.dp))
        else {
            PillButton(next, onNext, Modifier.padding(top = 12.dp))
            TextButton(onExit, Modifier.fillMaxWidth().padding(top = 8.dp).height(48.dp)) { Text(stringResource(exitLabel), fontSize = 14.sp, color = c.onSurface) }
        }
    }
}

/** Done's timeline (ms): the star spins in from 0.5 s for 0.9 s, sparks fly from 0.9 s for 1.1 s, its line draws from 1.2 s for 0.7 s. */
private const val DONE_END = 2000f
private val Overshoot = CubicBezierEasing(.3f, 1.5f, .5f, 1f)
private val SparkEase = CubicBezierEasing(.1f, .7f, .3f, 1f)
/** Where the six sparks land, in dp from the star. */
private val SPARKS = listOf(0f to -48f, 44f to -26f, 50f to 22f, -44f to 28f, -48f to -28f, 0f to 52f)

/**
 * The newly learnt surah lights up at its fixed place in its pack's constellation (or a lone star without one): a
 * four-pointed star spins in with a spark burst, and the line from a memorised neighbour draws to it. Memorised stars
 * (by [Hafalan.done]) are joined by solid lines, the rest are dim and dashed.
 */
@Composable
private fun CompletionConstellation(surah: Int?, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val pack = remember(surah) { surah?.let { s -> Hafalan.PACKS.firstOrNull { s in it } }.orEmpty() }
    val lit = remember(surah) { pack.map { it != surah && Hafalan.done(context, it) } }
    val active = pack.indexOf(surah)
    val still = reduceMotion()
    val clock = remember { Animatable(if (still) DONE_END else 0f) }
    LaunchedEffect(Unit) { if (!still) clock.animateTo(DONE_END, tween(DONE_END.toInt(), easing = LinearEasing)) }
    val glow = if (still) null else rememberInfiniteTransition(label = "done-glow")
        .animateFloat(.04f, .1f, infiniteRepeatable(tween(3000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
    val dim = c.onSurfaceVariant.copy(alpha = .4f)
    Canvas(modifier.clearAndSetSemantics {}) {
        val scale = minOf(size.width / 342f, size.height / 340f)
        val left = (size.width - 342f * scale) / 2f
        val top = (size.height - 340f * scale) / 2f
        val pts = CONSTELLATION_POINTS.take(pack.size).map { (x, y) -> Offset(left + x * scale, top + y * scale) }
        val star = pts.getOrNull(active) ?: center
        val t = clock.value
        for (i in 0 until pts.lastIndex) {
            val a = pts[i]; val b = pts[i + 1]
            when {
                lit[i] && lit[i + 1] -> drawLine(c.primary.copy(alpha = .35f), a, b, 1.dp.toPx())
                i == active && lit[i + 1] || i + 1 == active && lit[i] -> {
                    // From the memorised neighbour toward the new star, stopping at its halo.
                    val from = if (i == active) b else a
                    val dir = star - from
                    val len = dir.getDistance()
                    val reach = (len - 22.dp.toPx()).coerceAtLeast(0f) * EaseOut.transform(((t - 1200f) / 700f).coerceIn(0f, 1f))
                    if (reach > 0f) drawLine(c.primary, from, from + dir * (reach / len), 1.5.dp.toPx())
                }
                else -> drawLine(c.onSurface.copy(alpha = .14f), a, b, 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx())))
            }
        }
        pts.forEachIndexed { i, p ->
            if (i != active) { if (lit[i]) drawCircle(c.primary.copy(alpha = .6f), 3.dp.toPx(), p) else drawCircle(dim, 2.5.dp.toPx(), p) }
        }
        drawCircle(c.primary.copy(alpha = glow?.value ?: .07f), 40.dp.toPx(), star)
        drawCircle(c.primary.copy(alpha = .08f), 22.dp.toPx(), star)
        val burst = (t - 900f) / 1100f
        if (burst in 0f..1f) {
            val e = SparkEase.transform(burst)
            SPARKS.forEach { (dx, dy) -> drawCircle(c.primary.copy(alpha = 1f - e), 1.5.dp.toPx(), star + Offset(dx.dp.toPx(), dy.dp.toPx()) * e) }
        }
        val s = ((t - 500f) / 900f).coerceIn(0f, 1f)
        if (s > 0f) {
            val k = Overshoot.transform(s)
            withTransform({ rotate(-120f * (1f - k), star); scale(.1f + .9f * k, .1f + .9f * k, star) }) {
                drawPath(fourPointStar(star, 20.dp.toPx()), c.primary.copy(alpha = k.coerceIn(0f, 1f)))
            }
        }
    }
}

/** The mockup's star: four long points of [radius] with a narrow waist. */
private fun fourPointStar(center: Offset, radius: Float) = Path().apply {
    listOf(0f to -1f, .225f to -.225f, 1f to 0f, .225f to .225f, 0f to 1f, -.225f to .225f, -1f to 0f, -.225f to -.225f).forEachIndexed { i, (x, y) ->
        val px = center.x + x * radius; val py = center.y + y * radius
        if (i == 0) moveTo(px, py) else lineTo(px, py)
    }
    close()
}
