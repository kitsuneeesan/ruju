package com.kitsuneeesan.ruju

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random
import kotlinx.coroutines.delay

/**
 * The level check: which Iqro book to start from, for someone who can already read some. The level is somewhere in a range
 * of books; each round asks about the middle one ([book]) and halves the range, so it takes at most three rounds.
 * Iqro 6 isn't asked about: passing Iqro 5 leads there, as its tajwid is worth learning anyway.
 */
internal object LevelCheck {
    val ALL = 1..6
    fun book(range: IntRange) = (range.first + range.last) / 2
    /** What is left of [range] after its [book] was [passed] or not; one book left is the level. */
    fun next(range: IntRange, passed: Boolean) = if (passed) book(range) + 1..range.last else range.first..book(range)

    /** A round's outcome once it is certain (the pass mark of a lesson quiz), or null while it goes on. */
    fun outcome(right: Int, wrong: Int): Boolean? {
        val needed = Hijaiyah.needed(Hijaiyah.QUIZ)
        return if (right >= needed) true else if (wrong > Hijaiyah.QUIZ - needed) false else null
    }

    /** Two questions to read (pick the recording) and three to hear (pick the writing) from the later half of Iqro [book]; never the name of a rule. */
    fun questions(book: Int, rnd: Random, hasClip: (Item) -> Boolean): List<Question> {
        val lessons = Iqro.BOOKS[book - 1].lessons
        val kinds = listOf(Ask.LISTEN, Ask.LISTEN, if (book == 1) Ask.LISTEN else if (book < 4) Ask.LENGTH else Ask.TRAP, Ask.PICK, Ask.PICK)
        return IqroQuiz.questions(lessons.drop(lessons.size / 2).map { Lesson(it.items) }, kinds, rnd, lessons.flatMap { it.items }, hasClip)
    }
}

/** The check itself, under the planet being asked about: [onFly] takes the camera to a book, [onStart] ends it with the book to start from. */
@Composable
internal fun LevelCheckPanel(roomy: Boolean, onFly: (Int) -> Unit, onStart: (Int) -> Unit) {
    var range by remember { mutableStateOf(LevelCheck.ALL) }
    val book = LevelCheck.book(range)
    val level = range.first == range.last
    LaunchedEffect(book) { onFly(book) }
    DisposableEffect(Unit) { onDispose { Audio.stop() } }
    if (level) Result(book, onStart) else key(range) { Round(book, roomy) { range = LevelCheck.next(range, it) } }
}

@Composable
private fun Round(book: Int, roomy: Boolean, onEnd: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme; val context: Context = LocalContext.current
    val questions = remember { LevelCheck.questions(book, Random.Default) { IqroAudio.has(context, it) } }
    var index by remember { mutableIntStateOf(0) }
    var right by remember { mutableIntStateOf(0) }
    var chosen by remember(index) { mutableStateOf<String?>(null) }
    var playing by remember(index) { mutableStateOf<String?>(null) }  // the recording being considered (Ask.PICK)
    val q = questions[index]
    val pick = q.ask == Ask.PICK
    fun answer(o: String) { chosen = o; if (q.answer == o) right++ }
    // Long enough to see the right answer, then on by itself.
    LaunchedEffect(chosen) {
        if (chosen == null) return@LaunchedEffect
        delay(if (chosen == q.answer) 700 else 1400)
        Audio.stop()
        LevelCheck.outcome(right, index + 1 - right)?.let(onEnd) ?: index++
    }
    Text(stringResource(R.string.level_progress, stringResource(R.string.learn_book, book), index + 1), fontSize = 13.sp, color = c.onSurfaceVariant)
    Box(Modifier.padding(top = 6.dp).height(if (roomy) 96.dp else 72.dp), Alignment.Center) {
        if (!pick && chosen == null) key(index) { IqroSounds(listOf(q.item!!), if (roomy) 72.dp else 60.dp) }
        else fit(q.prompt, if (roomy) 54 else 44).let { Text(q.prompt, fontSize = it.sp, lineHeight = (it * 1.6f).sp, color = c.onSurface, textAlign = TextAlign.Center) }
    }
    Text(stringResource(when (q.ask) { Ask.LENGTH -> R.string.learn_ask_length; Ask.TRAP -> R.string.learn_ask_trap; Ask.PICK -> R.string.learn_ask_pick; else -> R.string.learn_ask_listen }),
        fontSize = 14.sp, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
    Column(Modifier.padding(top = 10.dp).widthIn(max = 420.dp).heightIn(min = 124.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (pick && chosen == null) Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            q.options.forEachIndexed { i, o ->
                Recording('A' + i, playing == o, Modifier.weight(1f)) { playing = o; IqroAudio.play(context, listOf(q.clips.getValue(o))) }
            }
        }
        else q.options.chunked(if (pick) 3 else 2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { o -> Answer(o, chosen, q.answer, Modifier.weight(1f)) { answer(o) } }
            }
        }
    }
    // Keeps its room, so the planet doesn't move from one question to the next.
    Box(Modifier.height(48.dp), Alignment.Center) {
        playing?.takeIf { chosen == null }?.let { o -> DashedLink(stringResource(R.string.learn_check), 16.sp, { answer(o) }) }
    }
}

/** A recording to choose: a tap plays it and picks it, to be confirmed. */
@Composable
private fun Recording(letter: Char, on: Boolean, modifier: Modifier, onPlay: () -> Unit) {
    val c = MaterialTheme.colorScheme; val name = stringResource(R.string.learn_recording, letter)
    Column(modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onPlay).semantics { contentDescription = name; selected = on }.padding(vertical = 8.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).background(c.primary.copy(alpha = if (on) .28f else .1f), CircleShape), Alignment.Center) { Icon(painterResource(R.drawable.ic_play), null, Modifier.size(22.dp), tint = c.primary) }
        Text("$letter", Modifier.clearAndSetSemantics {}, fontSize = 14.sp, color = if (on) c.onSurface else c.onSurfaceVariant)
    }
}

/** One answer: dashed like the other links until one is picked, then the right one is mint with a ✓ and a wrong pick red with a ✗. */
@Composable
private fun Answer(option: String, chosen: String?, answer: String, modifier: Modifier, onPick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val (color, mark) = when {
        chosen == null -> c.onSurface to ""
        option == answer -> c.tertiary to "  ✓"
        option == chosen -> c.error to "  ✗"
        else -> c.onSurface.copy(alpha = .35f) to ""
    }
    Row(modifier.heightIn(min = 60.dp).clip(RoundedCornerShape(14.dp)).clickable(enabled = chosen == null, role = Role.Button, onClick = onPick).padding(horizontal = 8.dp),
        Arrangement.Center, Alignment.CenterVertically) {
        val size = if (arabic(option)) fit(option, 32).coerceAtLeast(20) else if (option.length > 16) 15 else 18
        Text(option, Modifier.weight(1f, fill = false).dashed(color), fontSize = size.sp, lineHeight = (size * 1.5f).sp, color = color, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        if (mark.isNotEmpty()) Text(mark, fontSize = 16.sp, color = color)
    }
}

@Composable
private fun Result(book: Int, onStart: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val name = stringResource(R.string.learn_book, book)
    Text(stringResource(R.string.level_result, name), fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface, textAlign = TextAlign.Center)
    Text(if (book == 1) stringResource(R.string.level_result_first) else stringResource(R.string.level_result_open), Modifier.padding(top = 6.dp).widthIn(max = 330.dp),
        fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
    Text(stringResource(R.string.level_teacher), Modifier.padding(top = 8.dp).widthIn(max = 330.dp), fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
    DashedLink(stringResource(R.string.level_start, name), 17.sp, { onStart(book) }, Modifier.padding(top = 12.dp))
    if (book > 1) Text(stringResource(R.string.level_start, stringResource(R.string.learn_book, 1)), Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { onStart(1) }
        .padding(horizontal = 12.dp, vertical = 14.dp), fontSize = 13.sp, color = c.onSurfaceVariant)
}
