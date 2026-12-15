package com.kitsuneeesan.ruju

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Wudhu plus the five daily prayers; 0 = wudhu, 1..5 = Fajr … Isha. */
@Composable
fun PrayerGuideScreen(onBack: () -> Unit) {
    var pick by remember { mutableIntStateOf(-1) }
    if (pick < 0) { BackHandler(onBack = onBack); GuideList(onPick = { pick = it }) }
    else { BackHandler { pick = -1 }; GuideDetail(Prayer.guide(pick)) }
}

@Composable
private fun GuideList(onPick: (Int) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(stringResource(R.string.pray_title), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.pray_intro), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
        }
        items(7) { i ->
            ListCard(Prayer.guide(i).title.text, when (i) {
                0 -> stringResource(R.string.pray_wudhu_hint)
                1 -> stringResource(R.string.pray_dzikir_hint)
                else -> stringResource(R.string.pray_rakahs, Prayer.RAKAHS[i - 2])
            }, "", true) { onPick(i) }
        }
    }
}

@Composable
private fun GuideDetail(guide: Guide) {
    var n = 0
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(guide.title.text, style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.pray_note), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
        for (section in guide.sections) {
            item { Text(section.title.text, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp)) }
            for (step in section.steps) { val k = ++n; item { StepCard(k, step) } }
        }
    }
}

@Composable
private fun StepCard(number: Int, step: PrayStep) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PoseIcon(step.pose, Modifier.size(56.dp))
                Text("$number. ${step.title.text}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 12.dp).weight(1f))
            }
            if (step.arabic.isNotEmpty()) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(step.arabic, fontSize = 24.sp, lineHeight = 44.sp, textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            }
            if (step.read.isNotEmpty()) Text(step.read, fontStyle = FontStyle.Italic, modifier = Modifier.padding(top = 8.dp))
            step.meaning?.let { Text(it.tr(LocalContext.current), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp)) }
            step.note?.let { Text(it.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp)) }
        }
    }
}

/** Stick figure on a 48×48 grid, facing right. Each line is x1,y1,x2,y2; [head] is the head's centre. */
private class Fig(val head: Pair<Float, Float>, vararg val lines: FloatArray)

private fun l(vararg v: Float) = v

private val FIGS = mapOf(
    Pose.STAND to Fig(24f to 8f, l(24f, 12f, 24f, 28f), l(24f, 28f, 21f, 44f), l(24f, 28f, 27f, 44f), l(24f, 16f, 20f, 28f), l(24f, 16f, 28f, 28f)),
    Pose.RAISE to Fig(24f to 8f, l(24f, 12f, 24f, 28f), l(24f, 28f, 21f, 44f), l(24f, 28f, 27f, 44f), l(24f, 16f, 31f, 15f, 31f, 8f)),
    Pose.HEART to Fig(24f to 8f, l(24f, 12f, 24f, 28f), l(24f, 28f, 21f, 44f), l(24f, 28f, 27f, 44f), l(24f, 16f, 29f, 22f, 23f, 21f)),
    Pose.DROP to Fig(24f to 8f, l(24f, 12f, 24f, 28f), l(24f, 28f, 21f, 44f), l(24f, 28f, 27f, 44f), l(24f, 16f, 31f, 22f, 37f, 17f)),
    Pose.RUKU to Fig(41f to 27f, l(14f, 28f, 36f, 28f), l(14f, 28f, 12f, 44f), l(14f, 28f, 17f, 44f), l(33f, 28f, 33f, 42f)),
    Pose.ITIDAL to Fig(24f to 8f, l(24f, 12f, 24f, 28f), l(24f, 28f, 21f, 44f), l(24f, 28f, 27f, 44f), l(24f, 16f, 30f, 19f, 30f, 12f)),
    Pose.SUJUD to Fig(40f to 40f, l(5f, 44f, 17f, 44f), l(17f, 44f, 19f, 28f), l(19f, 28f, 35f, 37f), l(33f, 37f, 35f, 44f)),
    Pose.SIT to Fig(22f to 12f, l(22f, 16f, 22f, 33f), l(22f, 33f, 34f, 37f), l(34f, 37f, 21f, 43f), l(22f, 21f, 30f, 31f)),
    Pose.SIT_FINGER to Fig(22f to 12f, l(22f, 16f, 22f, 33f), l(22f, 33f, 34f, 37f), l(34f, 37f, 21f, 43f), l(22f, 21f, 31f, 29f, 33f, 24f)),
    Pose.SALAM to Fig(27f to 12f, l(22f, 16f, 22f, 33f), l(22f, 33f, 34f, 37f), l(34f, 37f, 21f, 43f), l(22f, 21f, 30f, 31f)),
)

@Composable
fun PoseIcon(pose: Pose, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    val fig = FIGS.getValue(pose)
    Canvas(modifier) {
        val s = size.minDimension / 48f
        val w = 3f * s
        fun p(x: Float, y: Float) = Offset(x * s, y * s)
        drawCircle(color, 4f * s, p(fig.head.first, fig.head.second), style = Stroke(w))
        for (v in fig.lines) for (i in 0 until v.size / 2 - 1)
            drawLine(color, p(v[2 * i], v[2 * i + 1]), p(v[2 * i + 2], v[2 * i + 3]), w, StrokeCap.Round)
        if (pose == Pose.SUJUD || pose == Pose.RUKU || pose == Pose.SIT || pose == Pose.SIT_FINGER || pose == Pose.SALAM)
            drawLine(color.copy(alpha = 0.4f), p(2f, 46f), p(46f, 46f), 2f * s, StrokeCap.Round)
    }
}
