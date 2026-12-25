package com.kitsuneeesan.ruju

import android.app.ActivityManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** How Learn to read looks: the 3D solar system, a plain page, or whichever suits the phone. */
internal enum class IqroView {
    AUTO, SOLAR, SIMPLE;

    companion object {
        // ponytail: 3 GB phones report under 3 GB and 4 GB ones about 3.7; move this once real phones say otherwise.
        const val ENOUGH_RAM = 3_500_000_000L

        fun simple(v: IqroView, es3: Boolean, lowRam: Boolean, ram: Long) = !es3 || v == SIMPLE || v == AUTO && (lowRam || ram < ENOUGH_RAM)

        fun simple(c: Context): Boolean {
            val m = c.getSystemService(ActivityManager::class.java)
            return simple(get(c), hasSolar(c), m.isLowRamDevice, ActivityManager.MemoryInfo().also(m::getMemoryInfo).totalMem)
        }

        private fun prefs(c: Context) = c.getSharedPreferences("learn", Context.MODE_PRIVATE)
        fun get(c: Context) = entries.firstOrNull { it.name == prefs(c).getString("iqro_view", null) } ?: AUTO
        fun set(c: Context, v: IqroView) = prefs(c).edit().putString("iqro_view", v.name).apply()

        /** Whether to suggest the plain page if the planets stutter: once, and only while the choice is ours. */
        fun mayOffer(c: Context) = get(c) == AUTO && !prefs(c).getBoolean("iqro_offered", false)
        fun offered(c: Context) = prefs(c).edit().putBoolean("iqro_offered", true).apply()
    }
}

/** Watches the time between frames while the planets move; stutters when half of [N] frames in a row came later than 30 a second. */
internal class Pace {
    private val gaps = LongArray(N); private var n = 0; private var last = 0L

    /** The next frame isn't a sign of speed: nothing moves, or maps are still loading. */
    fun pause() { last = 0 }

    fun stutters(now: Long): Boolean {
        if (last != 0L) gaps[n++] = now - last
        last = now
        if (n < N) return false
        n = 0
        return gaps.sorted()[N / 2] > 34_000_000
    }

    companion object { const val N = 60 }
}

/** The stage and lesson to carry on with, given what is [done] in each stage, from the [current] one; null once all is done. */
internal fun nextLesson(done: List<List<Boolean>>, current: Int): Pair<Int, Int>? =
    (listOf(current.coerceAtLeast(0)) + done.indices).firstOrNull { false in done[it] }?.let { it to done[it].indexOf(false) }

/**
 * Learn to read without the planets, light enough for any phone: the lesson to carry on with, then the six books
 * as rows that open in place (Juz Amma has its own tile in the Learn tab). [open] is the row that is open plus one, 0 for none, -1 for the one being learnt.
 */
@Composable
internal fun SimpleIqro(open: Int, list: LazyListState, onOpen: (Int) -> Unit, onBack: () -> Unit, onLesson: (Int, Int) -> Unit, onChart: () -> Unit) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val done = remember { List(Iqro.BOOKS.size) { p -> List(Stages.size(p)) { Stages.done(context, p, it) } } }
    var start by remember { mutableIntStateOf(Hijaiyah.start(context)) }  // the level check's book; opens more books when it changes
    var checking by remember { mutableStateOf(false) }
    val next = remember(start) { nextLesson(done, Hijaiyah.current(context) - 1) }
    val shown = if (open < 0) next?.first ?: -1 else open - 1
    fun go(p: Int, k: Int) = onLesson(p + 1, k + 1)
    fun back() { if (checking) checking = false else onBack() }
    BackHandler { back() }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 8.dp, end = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            HeaderIcon(R.drawable.ic_chevron_left, stringResource(R.string.hafalan_back), ::back)
            Text(stringResource(if (checking) R.string.level_title else R.string.learn_title), Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.headlineLarge)
            val chart = stringResource(R.string.hijaiyah_chart_title)
            if (!checking) Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(c.primaryContainer).clickable(role = Role.Button, onClick = onChart)
                .semantics { contentDescription = chart }, Alignment.Center) { Text("ح", Modifier.clearAndSetSemantics {}, fontSize = 24.sp, color = c.primary) }
        }
        if (checking) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            LevelCheckPanel(roomy = true, onFly = {}, onStart = { Hijaiyah.startFrom(context, it); start = Hijaiyah.start(context); onOpen(it); checking = false })
        }
        else LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            next?.let { (p, k) -> item { Next(p, k) { go(p, k) } } }
            item {
                val fresh = start == 0 && done.none { true in it }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.solar_all_done, done.sumOf { d -> d.count { it } }, done.sumOf { it.size }), Modifier.weight(1f), fontSize = 14.sp, color = c.onSurfaceVariant)
                    TextButton({ checking = true }) { Text(stringResource(R.string.level_link)) }
                }
                if (fresh) Text(stringResource(R.string.simple_fresh), fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant)
            }
            items(done.indices.toList()) { p ->
                Stage(p, done[p], next?.takeIf { it.first == p }?.second, p == shown, { onOpen(if (p == shown) 0 else p + 1) }) { go(p, it) }
            }
            item { Text(stringResource(R.string.learn_teacher), Modifier.padding(top = 18.dp), fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant) }
        }
    }
}

/** The lesson to carry on with, and the button into it. */
@Composable
private fun Next(p: Int, k: Int, onStart: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.primaryContainer).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.simple_next), fontSize = 13.sp, color = c.onSurfaceVariant)
                Text("${stage(p)} · ${stringResource(R.string.learn_lesson, k + 1)}", fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, color = c.onSurface)
            }
            Text(Iqro.BOOKS[p].lessons[k].items.first().ar, Modifier.padding(start = 12.dp), fontSize = 32.sp, lineHeight = 50.sp, maxLines = 1, color = c.onSurface)
        }
        PillButton(stringResource(R.string.learn_review_start), onStart, Modifier.padding(top = 12.dp))
    }
}

/** A book: its progress, and its lessons once opened. */
@Composable
private fun Stage(p: Int, done: List<Boolean>, next: Int?, open: Boolean, onToggle: () -> Unit, onPick: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme; val context = LocalContext.current
    val unlocked = Stages.planetOpen(context, p)
    val n = done.count { it }
    val state = stringResource(if (open) R.string.simple_shown else R.string.simple_hidden)
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle).semantics { stateDescription = state }.padding(vertical = 14.dp), Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stage(p), Modifier.weight(1f).alpha(if (unlocked) 1f else .6f), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(if (unlocked) stringResource(R.string.simple_count, n, done.size) else stringResource(R.string.learn_locked), fontSize = 13.sp, color = c.onSurfaceVariant)
                Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.padding(start = 10.dp).size(16.dp).rotate(if (open) -90f else 90f), tint = c.onSurfaceVariant)
            }
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.outline)) {
                if (n > 0) Spacer(Modifier.fillMaxWidth(n.toFloat() / done.size).fillMaxHeight().background(c.primary))
            }
        }
        if (open) {
            Text(stringArrayResource(R.array.iqro_hints)[p], Modifier.padding(bottom = 12.dp), fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant)
            val per = 5
            Column(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
                done.indices.chunked(per).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { k -> Lesson(p, k, done[k], k == next, Modifier.weight(1f)) { onPick(k) } }
                        repeat(per - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        HorizontalDivider(color = c.outlineVariant)
    }
}

@Composable
private fun Lesson(p: Int, k: Int, done: Boolean, next: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val open = Stages.open(LocalContext.current, p, k)
    val name = stringResource(R.string.learn_lesson, k + 1)
    val state = if (done) stringResource(R.string.done) else if (!open) stringResource(R.string.learn_locked) else ""
    val shape = RoundedCornerShape(14.dp)
    val color = when { next -> c.onPrimary; done -> c.tertiary; else -> c.onSurface }
    Row(modifier.heightIn(min = 52.dp).alpha(if (open) 1f else .5f).clip(shape).background(if (next) c.primary else c.surfaceContainer).border(1.dp, if (next) c.primary else c.outlineVariant, shape)
        .clickable(enabled = open, role = Role.Button, onClick = onPick).semantics { contentDescription = name; if (state.isNotEmpty()) stateDescription = state }.padding(horizontal = 6.dp),
        Arrangement.Center, Alignment.CenterVertically) {
        Text("${k + 1}", Modifier.weight(1f, fill = false).clearAndSetSemantics {}, fontSize = 15.sp, fontWeight = if (next) FontWeight.SemiBold else FontWeight.Normal,
            color = color, maxLines = 1)
        if (done) Icon(painterResource(R.drawable.ic_check), null, Modifier.padding(start = 4.dp).size(13.dp), tint = color)
    }
}
