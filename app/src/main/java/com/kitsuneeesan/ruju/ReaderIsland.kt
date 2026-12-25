package com.kitsuneeesan.ruju

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Recitation following as the island sees it; null when the build has no tracker. */
class IslandFollow(
    val state: RecitationFollowState,
    val status: String,
    val micDenied: Boolean,
    val onStart: () -> Unit,
    val onStop: () -> Unit,
)

private val AREA_W = 276.dp
private val AREA_H = 74.dp
private val PILL_H = 52.dp
private val MAIN_W = 196.dp
private val DROP_GAP = 16.dp

/**
 * Floating obsidian liquid-glass notch in the reader. At rest it offers Listen/Download (and Follow where
 * supported). When active, it draws out a slow viscous liquid neck, pinches off a bouncing stop droplet,
 * and ripples softly in Ruju's moonlight-and-gold palette.
 */
@Composable
fun ReaderIsland(audio: SurahAudio, follow: IslandFollow?, modifier: Modifier = Modifier) {
    val stage = follow?.state?.stage ?: FollowStage.IDLE
    val busy = audio.progress >= 0
    val playing = audio.playing >= 0
    val wide = stage != FollowStage.IDLE || busy || playing
    val message = when {
        stage == FollowStage.ERROR -> follow?.state?.detail ?: stringResource(R.string.audio_failed)
        follow?.micDenied == true -> stringResource(R.string.mushaf_follow_mic_denied)
        audio.failed -> stringResource(R.string.audio_failed)
        else -> null
    }

    val morph = remember { Animatable(if (wide) 1f else 0f) }
    val still = reduceMotion()
    LaunchedEffect(wide) {
        val target = if (wide) 1f else 0f
        if (still) {
            morph.snapTo(target)
        } else {
            // Unhurried viscous spring (~0.9s) so the liquid neck pull and droplet pinch-off read clearly.
            morph.animateTo(target, spring(dampingRatio = 0.68f, stiffness = 74f))
        }
    }

    // Whisper-soft glint when live tracking advances to the next word.
    val wordPulse = remember { Animatable(0f) }
    LaunchedEffect(follow?.state?.activeAyah, follow?.state?.activeWord, stage) {
        if (!still && stage == FollowStage.LISTENING && follow?.state?.activeWord != null) {
            wordPulse.snapTo(1f)
            wordPulse.animateTo(0f, tween(560, easing = FastOutSlowInEasing))
        } else if (stage != FollowStage.LISTENING) {
            wordPulse.snapTo(0f)
        }
    }

    val rawLevel: State<Float> = when {
        stage == FollowStage.LISTENING -> RecitationFollow.level.collectAsState()
        playing -> rememberUpdatedState(0.45f)
        stage == FollowStage.PREPARING || busy -> rememberUpdatedState(0.16f)
        else -> rememberUpdatedState(0f)
    }
    val smoothLevel by animateFloatAsState(
        targetValue = rawLevel.value,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 220f),
        label = "islandLevel",
    )

    val showActive by remember { derivedStateOf { morph.value > 0.56f } }
    var status by remember { mutableStateOf("") }
    if (wide) status = when {
        stage == FollowStage.PREPARING -> {
            val pct = (follow!!.state.progress * 100).toInt().coerceIn(0, 100)
            if (pct > 0) stringResource(R.string.mushaf_follow_preparing, pct)
            else stringResource(R.string.mushaf_follow_preparing_init)
        }
        stage != FollowStage.IDLE -> follow!!.status
        busy -> stringResource(R.string.audio_downloading, audio.progress, audio.count)
        else -> stringResource(R.string.audio_playing, audio.playing + 1, audio.count)
    }

    val restW = if (follow != null) 204.dp else 152.dp
    Column(modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (message != null) Text(
            message,
            Modifier
                .padding(bottom = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Box(Modifier.size(AREA_W, AREA_H)) {
            LiquidShell(
                morph = morph,
                restW = restW,
                level = smoothLevel,
                wordPulse = wordPulse,
                active = wide,
                still = still,
            )
            val restAlpha by remember { derivedStateOf { (1f - morph.value * 2.1f).coerceIn(0f, 1f) } }
            val activeAlpha by remember { derivedStateOf { ((morph.value - 0.56f) / 0.44f).coerceIn(0f, 1f) } }
            val groupTotalW = MAIN_W + DROP_GAP + PILL_H
            val activeLeftPad = (AREA_W - groupTotalW) / 2
            if (!showActive) {
                Row(
                    Modifier
                        .align(Alignment.Center)
                        .width(restW)
                        .height(PILL_H)
                        .graphicsLayer {
                            alpha = restAlpha
                            val s = 0.94f + 0.06f * restAlpha
                            scaleX = s
                            scaleY = s
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Action(
                        if (audio.ready) R.drawable.ic_play else R.drawable.ic_download,
                        stringResource(if (audio.ready) R.string.island_listen else R.string.island_download),
                        Modifier.weight(1f),
                    ) { if (audio.ready) audio.play(0, true) else audio.download() }
                    if (follow != null) {
                        Box(Modifier.width(1.dp).height(20.dp).background(MaterialTheme.colorScheme.outline))
                        Action(R.drawable.ic_mic, stringResource(R.string.island_follow), Modifier.weight(1f), follow.onStart)
                    }
                }
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = activeLeftPad)
                        .graphicsLayer {
                            alpha = activeAlpha
                            val s = 0.92f + 0.08f * activeAlpha
                            scaleX = s
                            scaleY = s
                        },
                ) {
                    Column(
                        Modifier.align(Alignment.CenterStart).width(MAIN_W).padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        LiquidWave(level = smoothLevel, active = playing || stage != FollowStage.IDLE, still = still)
                        Text(
                            status,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        Modifier
                            .align(Alignment.CenterEnd)
                            .size(PILL_H)
                            .clip(CircleShape)
                            .clickable(enabled = !busy) { if (stage != FollowStage.IDLE) follow!!.onStop() else audio.stop() },
                        Alignment.Center,
                    ) {
                        when {
                            busy -> CircularProgressIndicator({ audio.progress.toFloat() / audio.count }, Modifier.size(22.dp), strokeWidth = 2.dp)
                            stage == FollowStage.PREPARING -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            else -> Icon(painterResource(R.drawable.ic_stop), stringResource(R.string.audio_stop), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Flat liquid surface with volume-conserving squash/stretch and early droplet emergence so the
 * viscous metaball bridge draws out, thins cleanly, and pinches off before springing back to round.
 */
@Composable
private fun BoxScope.LiquidShell(
    morph: Animatable<Float, *>,
    restW: androidx.compose.ui.unit.Dp,
    level: Float,
    wordPulse: Animatable<Float, *>,
    active: Boolean,
    still: Boolean,
) {
    val phase by rememberInfiniteTransition(label = "liquidPhase").animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(6400, easing = LinearEasing)),
        label = "moonlightShift",
    )
    val fill = MaterialTheme.colorScheme.surfaceContainer
    val line = MaterialTheme.colorScheme.outline.copy(alpha = .55f)
    Canvas(Modifier.matchParentSize()) {
        val mRaw = morph.value
        val m = mRaw.coerceIn(0f, 1f)
        val elastic = mRaw - m
        val pulse = wordPulse.value
        val p = if (still) 0f else phase
        val breathe = if (still) 0f else sin(p) * 0.5f + 0.5f

        val midY = size.height / 2f
        val basePillH = PILL_H.toPx()
        // Mild vertical pinch mid-stretch mimics liquid volume conservation while the droplet tears away.
        val pinchPx = sin(PI * m).toFloat() * 3.2.dp.toPx()
        val swellPx = (level * 1.4f + pulse * 0.9f + breathe * (if (active) 0.45f else 0.2f)).dp.toPx()
        val pillH = (basePillH - pinchPx + swellPx).coerceAtLeast(basePillH * 0.84f)
        val capR = pillH / 2f

        val restWidthPx = restW.toPx()
        val mainWidthPx = MAIN_W.toPx()
        val activeGroupW = mainWidthPx + DROP_GAP.toPx() + basePillH
        val restLeft = (size.width - restWidthPx) / 2f
        val restRight = restLeft + restWidthPx
        val activeLeft = (size.width - activeGroupW) / 2f
        val activeMainRight = activeLeft + mainWidthPx
        val activeDropCx = activeLeft + activeGroupW - basePillH / 2f

        // Advance the droplet early while the capsule retracts left so the viscous neck stays visible longer.
        val capT = m.pow(0.75f)
        val dropT = 1f - (1f - m).pow(1.6f)
        val pullRight = sin(PI * m).toFloat() * 7.dp.toPx()
        val capLeft = lerp(restLeft, activeLeft, capT) - elastic.coerceAtMost(0f) * 2.5.dp.toPx()
        val capRight = lerp(restRight, activeMainRight, capT) + pullRight
        val targetDropR = (basePillH + swellPx * 0.7f) / 2f
        val dropR = (lerp(capR * 0.58f, targetDropR, dropT) + abs(elastic) * 1.4.dp.toPx()).coerceAtLeast(4f)
        val dropCx = lerp(restRight - capR, activeDropCx, dropT) + elastic * 5.5.dp.toPx()

        val c0x = capLeft + capR
        val c1x = (capRight - capR).coerceAtLeast(c0x + 1f)
        val d = dropCx - c1x
        val bridgeReach = capR + dropR + 10.5.dp.toPx()

        val mergedShapes: List<Path> = if (d <= capR - dropR) {
            listOf(capsulePath(capLeft, midY - capR, capRight, midY + capR, capR))
        } else if (d < bridgeReach) {
            val t = ((d - (capR - dropR)) / (bridgeReach - (capR - dropR))).coerceIn(0f, 1f)
            val neckHalf = lerp((capR + dropR) * 0.5f, dropR * 0.12f, t.pow(1.35f))
            val waistX = lerp(c1x + capR * 0.5f, dropCx - dropR * 0.5f, 0.5f)
            val pOut = Path().apply {
                arcTo(Rect(c0x - capR, midY - capR, c0x + capR, midY + capR), 270f, -180f, false)
                lineTo(c1x, midY + capR)
                val segL = (waistX - c1x).coerceAtLeast(1f)
                val segR = (dropCx - waistX).coerceAtLeast(1f)
                cubicTo(c1x + segL * 0.46f, midY + capR, waistX - segL * 0.46f, midY + neckHalf, waistX, midY + neckHalf)
                cubicTo(waistX + segR * 0.46f, midY + neckHalf, dropCx - segR * 0.46f, midY + dropR, dropCx, midY + dropR)
                arcTo(Rect(dropCx - dropR, midY - dropR, dropCx + dropR, midY + dropR), 90f, -180f, false)
                cubicTo(dropCx - segR * 0.46f, midY - dropR, waistX + segR * 0.46f, midY - neckHalf, waistX, midY - neckHalf)
                cubicTo(waistX - segL * 0.46f, midY - neckHalf, c1x + segL * 0.46f, midY - capR, c1x, midY - capR)
                close()
            }
            listOf(pOut)
        } else {
            val cap = capsulePath(capLeft, midY - capR, capRight, midY + capR, capR)
            val drop = Path().apply { addOval(Rect(dropCx - dropR, midY - dropR, dropCx + dropR, midY + dropR)) }
            val shapes = ArrayList<Path>(3)
            shapes.add(cap)
            shapes.add(drop)
            val snapFade = (1f - ((d - bridgeReach) / 5.5.dp.toPx()).coerceIn(0f, 1f))
            if (snapFade > 0.06f) {
                val beadR = 2.4.dp.toPx() * snapFade
                val beadX = (capRight + (dropCx - dropR)) * 0.5f
                shapes.add(Path().apply { addOval(Rect(beadX - beadR, midY - beadR, beadX + beadR, midY + beadR)) })
            }
            shapes
        }

        mergedShapes.forEach { shape ->
            drawPath(shape, fill)
            drawPath(shape, line, style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private fun capsulePath(left: Float, top: Float, right: Float, bottom: Float, radius: Float): Path = Path().apply {
    addRoundRect(RoundRect(left, top, right, bottom, CornerRadius(radius)))
}

@Composable
private fun Action(icon: Int, label: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(22.dp)).clickable(onClick = onClick).height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Twin overlapping liquid waves anchored softly at both ends in the theme's accent color.
 */
@Composable
private fun LiquidWave(level: Float, active: Boolean, still: Boolean) {
    val phase by rememberInfiniteTransition(label = "liquidWave").animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1650, easing = LinearEasing)),
        label = "wavePhase",
    )
    val backPath = remember { Path() }
    val frontPath = remember { Path() }
    val accent = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(20.dp)) {
        val w = size.width
        val h = size.height
        val midY = h * 0.56f
        val p = if (still || !active) 0f else phase
        val ampScale = (0.14f + level * 0.86f).coerceIn(0.14f, 1f)
        val steps = 36

        frontPath.reset()
        backPath.reset()

        for (i in 0..steps) {
            val u = i.toFloat() / steps
            val x = u * w
            val env = sin(PI * u).toFloat().pow(1.45f)
            val yFront = midY - (sin(u * 4.2f * PI + p * 2f) * 0.65f + sin(u * 7.5f * PI - p * 3f) * 0.35f).toFloat() * (h * 0.44f * ampScale * env)
            val yBack = midY - (sin(u * 3.4f * PI - p * 2f + 1.3f) * 0.7f + cos(u * 6.0f * PI + p) * 0.3f).toFloat() * (h * 0.36f * ampScale * env)
            if (i == 0) {
                frontPath.moveTo(x, yFront)
                backPath.moveTo(x, yBack)
            } else {
                frontPath.lineTo(x, yFront)
                backPath.lineTo(x, yBack)
            }
        }
        drawPath(backPath, accent, alpha = 0.3f, style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(frontPath, accent, style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Under the last verse: the credit the audio's terms ask for, and removing the saved audio (asks first). */
@Composable
fun AudioFooter(a: SurahAudio) {
    var confirm by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(Audio.credit(LocalContext.current), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant.copy(alpha = .7f), textAlign = TextAlign.Center)
        if (a.ready) TextButton({ confirm = true }) { Text(stringResource(R.string.audio_delete), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant) }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        confirmButton = { TextButton({ confirm = false; a.delete() }) { Text(stringResource(R.string.audio_delete)) } },
        dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.audio_cancel)) } },
        text = { Text(stringResource(R.string.audio_delete_confirm)) },
    )
}
