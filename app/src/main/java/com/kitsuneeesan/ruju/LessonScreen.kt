package com.kitsuneeesan.ruju

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.delay

internal val RIGHT = Color(0xFF2E7D32)
internal val WRONG = Color(0xFFC62828)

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

/** Lesson [n] of Iqro [book]: its steps in order, then the "Well done" screen with the fox. */
@Composable
fun LessonScreen(book: Int, n: Int, onNext: () -> Unit, onExit: () -> Unit) {
    val context = LocalContext.current
    val lessons = Iqro.BOOKS[book - 1].lessons
    // As shown: English notes, rules and waqaf meanings in Indonesian when the app is (Iqro.note).
    val lesson = remember(book, n) { Iqro.shown(lessons[n - 1]) }
    val pool = remember(book, n) { lessons.take(n).flatMap { it.items }.map(Iqro::shown) }
    val steps = remember(book, n) { steps(lesson, Random.Default, pool) }
    var index by remember(book, n) { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.learn_book_lesson, book, n), Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium)
        LinearProgressIndicator(progress = { index / steps.size.toFloat() }, Modifier.fillMaxWidth().padding(vertical = 12.dp))
        if (index >= steps.size) {
            LaunchedEffect(book, n) { Hijaiyah.lessonFinish(context, book, n) }
            Done(last = n == lessons.size, onNext = onNext, onExit = onExit)
        } else {
            val next = { index++; Unit }
            when (val s = steps[index]) {
                is Step.Card -> CardStep(s.item, next)
                is Step.Choose -> ChooseStep(s, next)
                is Step.YesNo -> YesNoStep(s, next)
                is Step.Match -> MatchStep(s, next)
                // Taken again (Try again, or a lesson already done): other syllables of the same kind, not the ones just seen.
                Step.Quiz -> QuizStep({ attempt ->
                    if (attempt == 0 && !Hijaiyah.lessonDone(context, book, n)) Hijaiyah.questions(lesson, pool = pool)
                    else Iqro.shown(Iqro.fresh(book, n, Random.nextInt())).let { Hijaiyah.questions(it, pool = pool + it.items) }
                }, next)
            }
        }
    }
}

@Composable
private fun CardStep(item: Item, onDone: () -> Unit) {
    var drag by remember(item) { mutableFloatStateOf(0f) }
    val size = fit(item.ar, 150)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            Modifier.fillMaxWidth().height(400.dp)
                .offset { IntOffset(drag.roundToInt(), 0) }.rotate(drag / 40f)
                .pointerInput(item) { detectHorizontalDragGestures(onDragEnd = { if (abs(drag) > 160f) onDone() else drag = 0f }) { _, d -> drag += d } }
                .clickable { onDone() },
            shape = RoundedCornerShape(24.dp), tonalElevation = 4.dp, shadowElevation = 4.dp,
        ) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                if (item.note.isNotEmpty()) Text(item.note, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Text(item.ar, fontSize = size.sp, lineHeight = (size * 1.45f).sp, textAlign = TextAlign.Center)
                Text(item.read, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            }
        }
        Text(stringResource(R.string.learn_swipe), Modifier.padding(top = 20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A tile showing [text] (shrunk to fit unless [shrink] is false), outlined green/red once [state] is true/false. */
@Composable
private fun Tile(text: String, size: Int, state: Boolean?, modifier: Modifier = Modifier, shrink: Boolean = true, onClick: (() -> Unit)? = null) {
    val border by animateColorAsState(when (state) { true -> RIGHT; false -> WRONG; null -> MaterialTheme.colorScheme.outlineVariant }, label = "tile")
    val sp = if (shrink) fit(text, size) else size
    Surface(
        modifier.border(if (state == null) 1.dp else 3.dp, border, RoundedCornerShape(20.dp)).let { if (onClick != null) it.clickable { onClick() } else it },
        shape = RoundedCornerShape(20.dp), tonalElevation = 2.dp,
    ) { Box(Modifier.padding(12.dp), Alignment.Center) { Text(text, fontSize = sp.sp, lineHeight = (sp * 1.5f).sp, textAlign = TextAlign.Center) } }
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
    var off by remember { mutableStateOf(Offset.Zero) }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    var dragging by remember { mutableStateOf(false) }
    val size = fit(item.ar, 36)
    Surface(
        Modifier.widthIn(min = 72.dp).heightIn(min = 72.dp).zIndex(if (dragging) 1f else 0f).alpha(if (placed) 0f else 1f)
            .offset { IntOffset(off.x.roundToInt(), off.y.roundToInt()) }
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .pointerInput(item, placed) {
                if (placed) return@pointerInput
                detectDragGestures(onDragStart = { dragging = true },
                    onDragEnd = { dragging = false; onDrop(bounds.center); off = Offset.Zero },
                    onDragCancel = { dragging = false; off = Offset.Zero }) { c, d -> c.consume(); off += d }
            },
        shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp, shadowElevation = if (dragging) 10.dp else 2.dp,
    ) { Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), Alignment.Center) { Text(item.ar, fontSize = size.sp, lineHeight = (size * 1.5f).sp) } }
}

/** The lesson's quiz: [Hijaiyah.QUIZ] questions with four options; getting [Hijaiyah.needed] right finishes it, otherwise it starts over. */
@Composable
internal fun QuizStep(
    makeQuestions: (attempt: Int) -> List<Question>, onDone: () -> Unit,
    onShow: (Question) -> Unit = {}, onPick: (Question, Boolean) -> Unit = { _, _ -> },
    autoNext: Boolean = false,
    aside: @Composable (q: Question, option: String?, answered: Boolean) -> Unit = { _, _, _ -> },
    holdOutro: suspend () -> Unit = {},
    outro: (@Composable (finish: () -> Unit) -> Unit)? = null,
    latin: Latin = Latin.ALWAYS,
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
    if (outroOn && outro != null) { outro { if (score >= needed) onDone() else { outroOn = false; index++ } }; return }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        if (index >= questions.size) {
            Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$score / ${questions.size}", fontSize = 64.sp)
                Text(stringResource(R.string.learn_quiz_retry, needed, questions.size), Modifier.padding(vertical = 12.dp), textAlign = TextAlign.Center)
                Button({ attempt++ }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.learn_again)) }
            }
        } else {
            val q = questions[index]
            val last = index + 1 == questions.size
            // A right pick moves on by itself (never on the last question, which waits for Finish).
            val auto = autoNext && chosen == q.answer && !last
            val size = if (arabic(q.prompt)) fit(q.prompt, 84) else 44
            fun latinOf(text: String) = if (latin == Latin.ALWAYS || latin == Latin.AFTER && chosen != null) q.latin[text] else null
            Text(stringResource(R.string.learn_quiz, index + 1, questions.size), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.padding(top = 28.dp, bottom = if (latinOf(q.prompt) != null) 8.dp else 28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Text(q.prompt, Modifier.weight(1f, fill = false), textAlign = TextAlign.Center, fontSize = size.sp, lineHeight = (size * 1.5f).sp)
                aside(q, null, chosen != null)
            }
            latinOf(q.prompt)?.let { Text(it, Modifier.padding(bottom = 20.dp), textAlign = TextAlign.Center, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            q.options.forEach { option ->
                val color = when {
                    chosen == null -> null
                    option == q.answer -> RIGHT
                    option == chosen -> WRONG
                    else -> null
                }
                OutlinedButton(
                    onClick = { if (chosen == null) { chosen = option; if (option == q.answer) score++; onPick(q, option == q.answer) } },
                    Modifier.fillMaxWidth().padding(vertical = 5.dp).heightIn(min = 56.dp),
                    border = BorderStroke(if (color != null) 3.dp else 1.dp, color ?: MaterialTheme.colorScheme.outline),
                ) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(option, fontSize = if (arabic(option)) 24.sp else 22.sp, lineHeight = if (arabic(option)) 38.sp else 28.sp, textAlign = TextAlign.Center, color = color ?: MaterialTheme.colorScheme.onSurface)
                        latinOf(option)?.let { Text(it, fontSize = 14.sp, fontStyle = FontStyle.Italic, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    if (chosen != null && !auto) aside(q, option, true)
                }
            }
            // A right pick moves on by itself after a moment, so the green flash is seen.
            if (auto) LaunchedEffect(chosen) { delay(350); index++ }
            if (outro != null && last && chosen == q.answer) LaunchedEffect(chosen) { delay(700); holdOutro(); outroOn = true }
            if (chosen != null && !auto) {
                Button(
                    onClick = { if (last && score >= needed) onDone() else index++ },
                    Modifier.fillMaxWidth().padding(top = 16.dp),
                ) { Text(stringResource(if (last) R.string.learn_finish else R.string.learn_next)) }
            }
        }
    }
}

@Composable
internal fun Done(last: Boolean, onNext: () -> Unit, onExit: () -> Unit, exitLabel: Int = R.string.learn_lessons, hint: Int = R.string.learn_well_done_hint) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.fox), null, Modifier.height(240.dp))
        Text(stringResource(R.string.learn_well_done), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(hint), Modifier.padding(vertical = 8.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!last) Button(onNext, Modifier.fillMaxWidth().padding(top = 16.dp)) { Text(stringResource(R.string.learn_next_lesson)) }
        OutlinedButton(onExit, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(stringResource(exitLabel)) }
    }
}
