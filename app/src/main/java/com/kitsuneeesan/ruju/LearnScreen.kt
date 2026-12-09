package com.kitsuneeesan.ruju

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Hub: learn to read (Iqro 1–6) or how to pray. */
@Composable
fun LearnScreen() {
    var section by remember { mutableIntStateOf(0) }  // 0 = hub, 1 = Iqro, 2 = how to pray, 3 = Juz Amma
    Box(Modifier.fillMaxSize()) {
        when (section) {
            1 -> Iqro(onBack = { section = 0 })
            2 -> PrayerGuideScreen(onBack = { section = 0 })
            3 -> HafalanScreen(onBack = { section = 0 })
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { Text(stringResource(R.string.nav_learn), style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(bottom = 8.dp)) }
                item { ListCard(stringResource(R.string.learn_title), stringResource(R.string.learn_hub_read), "", true) { section = 1 } }
                item { ListCard(stringResource(R.string.pray_title), stringResource(R.string.pray_hub), "", true) { section = 2 } }
                item { ListCard(stringResource(R.string.hafalan_title), stringResource(R.string.hafalan_hub), "", true) { section = 3 } }
            }
        }
    }
}

/** Iqro 1–6: pick a book, then its lessons one after another; finishing every lesson opens the next book. */
@Composable
private fun Iqro(onBack: () -> Unit) {
    var book by remember { mutableIntStateOf(0) }    // 0 = book list
    var lesson by remember { mutableIntStateOf(0) }  // 0 = lesson list, n = playing lesson n
    when {
        book == 0 -> { BackHandler(onBack = onBack); Books(onPick = { book = it; lesson = 0 }) }
        lesson == 0 -> { BackHandler { book = 0 }; Lessons(book, onLesson = { lesson = it }) }
        else -> { BackHandler { lesson = 0 }; LessonScreen(book, lesson, onNext = { lesson++ }, onExit = { lesson = 0 }) }
    }
}

/** A list card like the rest of the app; dimmed and not clickable when not [open]. */
@Composable
internal fun ListCard(title: String, subtitle: String, end: String, open: Boolean, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().alpha(if (open) 1f else 0.5f).clickable(enabled = open, onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = if (open) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
            if (end.isNotEmpty()) Text(end, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

@Composable
private fun Books(onPick: (Int) -> Unit) {
    val context = LocalContext.current
    val hints = stringArrayResource(R.array.iqro_hints)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(stringResource(R.string.learn_title), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.learn_intro), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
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
private fun Lessons(book: Int, onLesson: (Int) -> Unit) {
    val context = LocalContext.current
    val lessons = Iqro.BOOKS[book - 1].lessons
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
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
