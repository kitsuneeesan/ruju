package com.kitsuneeesan.ruju

import android.app.ActivityManager
import android.content.Context
import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** What each planet teaches: Iqro 1–6, then Juz Amma in two halves, in the memorisation order. */
internal object Stages {
    val SURAHS = listOf(Hafalan.PACKS[1] + Hafalan.PACKS[2], Hafalan.PACKS[3] + Hafalan.PACKS[4])
    fun size(planet: Int) = if (planet < 6) Iqro.BOOKS[planet].lessons.size else SURAHS[planet - 6].size
    fun done(c: Context, planet: Int, k: Int) = if (planet < 6) Hijaiyah.lessonDone(c, planet + 1, k + 1) else Hafalan.done(c, SURAHS[planet - 6][k])
    fun planetOpen(c: Context, planet: Int) = planet > 5 || Hijaiyah.bookOpen(c, planet + 1)
    fun open(c: Context, planet: Int, k: Int) = planet > 5 || Hijaiyah.bookOpen(c, planet + 1) && Hijaiyah.lessonOpen(c, planet + 1, k + 1)

    /** Which of R.array.solar_quotes suits lesson [k]: 0 first, 1 nearly there, 2 planet done, 3 again, 4 not yet, 5 planet locked, 6–12 in turn. */
    fun quote(done: List<Boolean>, k: Int, open: Boolean, planetOpen: Boolean): Int {
        val n = done.count { it }
        return when {
            !planetOpen -> 5
            n == done.size -> 2
            done[k] -> 3
            !open -> 4
            n == 0 -> 0
            done.size - n < 3 -> 1
            else -> 6 + (n - 1) % 7
        }
    }

    /** The planet to carry on with, or -1 before the first lesson. */
    fun current(c: Context): Int {
        val planets = 0 until Solar.COUNT
        fun left(p: Int) = (0 until size(p)).any { !done(c, p, it) }
        if (Hijaiyah.start(c) == 0 && planets.none { p -> (0 until size(p)).any { done(c, p, it) } }) return -1
        return (listOf(Hijaiyah.current(c) - 1) + planets).firstOrNull(::left) ?: 0
    }
}

/** Whether the device can draw the solar system; without OpenGL ES 3 there is only the plain page. */
internal fun hasSolar(c: Context) = c.getSystemService(ActivityManager::class.java).deviceConfigurationInfo.reqGlEsVersion >= 0x30000

/** The moving parts of the screen, changed by gestures and by the clock. */
private class Motion(start: Float) {
    var at = start
    var yaw = 0f; var pitch = 0f; var vy = 0f; var vp = 0f
    var zoom = 1f
    var lift = 0f
    var clock = 0f
    var orbit = 0f
    val turn = FloatArray(Solar.COUNT)
    var hold: Float? = null  // the row of moons under a finger
    var touched = false
}

/**
 * Learn to read as a journey through the solar system: every planet is an Iqro book (Uranus and Neptune are Juz Amma) and
 * its moons are the lessons. Swiping flies to the next planet, the row of moons picks a lesson and a tap on the picked one starts it, dragging the planet turns
 * it and two fingers zoom. [start] is the planet to open on, -1 for wherever the learner is.
 */
@Composable
internal fun SolarScreen(start: Int, onPlanet: (Int) -> Unit, onSpace: (Boolean) -> Unit, onBack: () -> Unit, onLesson: (Int, Int) -> Unit, onSurah: (Int) -> Unit, onChart: () -> Unit, onSimple: () -> Unit) {
    val context = LocalContext.current
    val still = reduceMotion()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val done = remember { List(Solar.COUNT) { p -> List(Stages.size(p)) { Stages.done(context, p, it) } } }
    var start0 by remember { mutableIntStateOf(Hijaiyah.start(context)) }  // the level check's book; opens more planets when it changes
    var checking by remember { mutableStateOf(false) }
    var asked by remember { mutableIntStateOf(0) }  // the planet the level check is at
    val planetOpen = remember(start0) { BooleanArray(Solar.COUNT) { Stages.planetOpen(context, it) } }
    val sel = remember { mutableStateListOf<Int>().apply { done.forEach { d -> add(d.indexOf(false).let { if (it < 0) d.size - 1 else it }) } } }
    val bright = remember(start0) { Array(Solar.COUNT) { p -> BooleanArray(done[p].size) { planetOpen[p] && (p + 1 < start0 || done[p][it] || it == done[p].indexOf(false)) } } }
    val motion = remember { Motion(if (start > 0) start.toFloat() else 0f).also { m -> sel.forEachIndexed { i, k -> m.turn[i] = k.toFloat() } } }
    var planet by remember { mutableIntStateOf(motion.at.roundToInt()) }  // 0 = the whole system
    var tick by remember { mutableFloatStateOf(0f) }  // read where the labels are placed, so only those move each frame
    var textTop by remember { mutableFloatStateOf(0f) }
    var frame by remember { mutableStateOf<SolarFrame?>(null, androidx.compose.runtime.neverEqualPolicy()) }
    var glide by remember { mutableStateOf<Job?>(null) }
    var offer by remember { mutableStateOf(false) }  // the planets stutter here: suggest the plain page
    val view = remember { SolarView(context, RujuColors.bg.toArgb()) }
    remember { if (IqroView.mayOffer(context)) view.solar.onStutter = { view.post { if (IqroView.mayOffer(context)) { IqroView.offered(context); offer = true } } } }
    DisposableEffect(Unit) { onSpace(true); onDispose { onSpace(false) } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) view.onResume() else if (e == Lifecycle.Event.ON_PAUSE) view.onPause() }
        lifecycle.addObserver(o)
        onDispose { lifecycle.removeObserver(o); view.solar.close() }
    }

    fun go(to: Int) {
        val i = to.coerceIn(0, Solar.COUNT)
        glide?.cancel()
        glide = if (still) { motion.at = i.toFloat(); null } else scope.launch {
            val from = motion.at
            animate(from, i.toFloat(), animationSpec = tween((420 + abs(i - from) * 140).toInt().coerceAtMost(1100), easing = CubicBezierEasing(.22f, .8f, .3f, 1f))) { v, _ -> motion.at = v }
        }
    }
    LaunchedEffect(Unit) { if (start < 0) Stages.current(context).let { if (it >= 0) go(it + 1) } }
    LaunchedEffect(planet) { onPlanet(planet) }
    /** Into lesson [k] of planet [p], unless it is still locked. */
    fun begin(p: Int, k: Int) { if (Stages.open(context, p, k)) { if (p < 6) onLesson(p + 1, k + 1) else onSurah(Stages.SURAHS[p - 6][k]) } }
    fun back() { if (checking) { checking = false; go(0) } else if (planet > 0) go(0) else onBack() }
    BackHandler { back() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Wait for the full window: a surface that grows after it was made leaves a black strip.
        if (constraints.maxHeight < LocalWindowInfo.current.containerSize.height) return@BoxWithConstraints
        val w = maxWidth.value; val h = maxHeight.value
        // One clock for everything: every display frame while something moves, 30 a second for the slow spin at rest.
        LaunchedEffect(w, h, start0) {
            var last = 0L; var idle = false
            while (true) withFrameNanos { now ->
                if (last != 0L && idle && now - last < 32_000_000) return@withFrameNanos
                val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.05f); last = now
                val m = motion; val near = m.at.roundToInt()
                if (near != planet) { planet = near; m.yaw = 0f; m.pitch = 0f; m.vy = 0f; m.vp = 0f; m.zoom = 1f }
                if (!still) { m.clock += dt; if (m.at < .001f) m.orbit += dt }
                m.yaw += m.vy; m.pitch = (m.pitch + m.vp).coerceIn(-1.6f, 1.1f)
                val drag = if (still) 0f else exp(-dt * 9); m.vy *= drag; m.vp *= drag
                val ease = if (still) 1f else 1 - exp(-dt * 12)
                var moving = m.touched || glide?.isActive == true || abs(m.vy) + abs(m.vp) > .0004f
                for (i in m.turn.indices) { val to = if (near == i + 1) m.hold ?: sel[i].toFloat() else sel[i].toFloat(); if (abs(to - m.turn[i]) > .002f) moving = true; m.turn[i] += (to - m.turn[i]) * ease }
                val rest = if (near > 0) 1 - smooth(clamp(abs(m.at - near) * 2.5f)) else 0f
                // Short screens and long texts push the scene up, so the moons, or the outer orbit, stay above the words.
                val lift = if (textTop > 0) (if (near > 0) (if (checking) h * .52f else h * .674f + 34) - textTop else h * .66f - textTop).coerceIn(0f, h * .22f) * (if (near > 0) rest else 1 - smooth(clamp(m.at * 2))) else 0f
                if (abs(lift - m.lift) > .3f) moving = true
                m.lift += (lift - m.lift) * (if (dt == 0f) 1f else ease)
                idle = !moving
                val f = SolarFrame(m.at.coerceIn(0f, Solar.COUNT.toFloat()), m.yaw + if (still) 0f else sin(m.clock * .3f) * .07f, m.pitch, m.zoom, m.lift,
                    if (near > 0) m.turn[near - 1] else 0f, m.clock, m.orbit, w, h, if (checking) BooleanArray(Solar.COUNT) { true } else planetOpen, if (near > 0 && !checking) bright[near - 1] else BooleanArray(0))
                view.solar.moving = moving
                view.solar.frame = f; frame = f; tick = m.clock + m.at
                view.requestRender()
            }
        }
        AndroidView({ view }, Modifier.fillMaxSize().clearAndSetSemantics {})

        val next = stringResource(R.string.solar_next_planet); val previous = stringResource(R.string.solar_previous_planet)
        val nextLesson = stringResource(R.string.solar_next_lesson); val previousLesson = stringResource(R.string.solar_previous_lesson)
        Box(Modifier.fillMaxSize()
            .semantics {
                fun pick(d: Int) { if (planet > 0) sel[planet - 1] = (sel[planet - 1] + d).coerceIn(0, done[planet - 1].size - 1) }
                customActions = if (checking) emptyList() else listOf(CustomAccessibilityAction(next) { go(planet + 1); true }, CustomAccessibilityAction(previous) { go(planet - 1); true }) +
                    if (planet > 0) listOf(CustomAccessibilityAction(nextLesson) { pick(1); true }, CustomAccessibilityAction(previousLesson) { pick(-1); true }) else emptyList()
            }
            .pointerInput(w, h, checking) {
                if (!checking) awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val m = motion; val from = m.at.roundToInt(); val x = down.position.x / density; val y = down.position.y / density
                    glide?.cancel(); m.touched = true; m.vy = 0f; m.vp = 0f
                    val f = frame; val text = textTop > 0 && y > textTop - 8
                    val onMoons = from > 0 && f != null && !text && y > h * .56f - m.lift
                    val onPlanet = from > 0 && f != null && !text && !onMoons &&
                        Solar.DIST[from - 1].let { d -> f.project(d * kotlin.math.cos(Solar.ANGLE[from - 1]), 0f, d * sin(Solar.ANGLE[from - 1])) }.let { (px, py) -> hypot(x - px, y - py) < maxOf(f.planetRadius() * 1.15f, 70f) }
                    val start = m.at; val picked = if (from > 0) sel[from - 1] else 0
                    var dragged = false; var pinch = 0f; var total = 0f
                    while (true) {
                        val e = awaitPointerEvent()
                        val on = e.changes.filter { it.pressed }
                        if (on.isEmpty()) break
                        if (on.size > 1 && from > 0) {
                            val spread = (on[0].position - on[1].position).getDistance()
                            if (pinch > 0) m.zoom = (m.zoom * pinch / spread).coerceIn(.45f, 1.7f)
                            pinch = spread; dragged = true; on.forEach { it.consume() }
                            continue
                        }
                        if (pinch > 0) { on.forEach { it.consume() }; continue }
                        val c = on.first { true }; val d = c.position - down.position; total = d.x / density
                        if (!dragged && (if (onPlanet) d.getDistance() else abs(d.x)) < viewConfiguration.touchSlop) continue
                        dragged = true; c.consume()
                        val step = (c.position - c.previousPosition) / density
                        when {
                            onMoons -> m.hold = (picked - total / 78).coerceIn(-.3f, done[from - 1].size - .7f).also { sel[from - 1] = it.roundToInt().coerceIn(0, done[from - 1].size - 1) }
                            onPlanet -> { m.vy = -step.x * .008f; m.vp = step.y * .006f }
                            else -> m.at = (start - total / w).coerceIn(0f, Solar.COUNT.toFloat())
                        }
                    }
                    m.touched = false; m.hold = null
                    if (dragged && !onMoons && !onPlanet && pinch == 0f) go(from + if (total < -36) 1 else if (total > 36) -1 else 0) else if (abs(m.at - from) > .001f) go(from)
                }
            }) {
            if (!checking) Labels({ tick; frame }, planet, sel, done, bright, w, h, onPlanet = { go(it + 1) }, onPick = { k -> if (k == sel[planet - 1]) begin(planet - 1, k) else sel[planet - 1] = k })
            // Header: back, the title and the letter chart.
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 8.dp, top = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                HeaderIcon(R.drawable.ic_chevron_left, stringResource(R.string.hafalan_back), ::back)
                Text(stringResource(if (checking) R.string.level_title else R.string.learn_title), Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.headlineLarge)
                val chart = stringResource(R.string.hijaiyah_chart_title)
                if (!checking) DashedLink("ح", 20.sp, onChart, Modifier.clearAndSetSemantics { contentDescription = chart; role = Role.Button; onClick { onChart(); true } })
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background.copy(alpha = .9f))))
                .onSizeChanged { textTop = h - it.height / density }.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.graphicsLayer { tick; alpha = clamp(1 - abs(motion.at - if (checking) asked else planet) * 3) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    val roomy = h > 600 * LocalDensity.current.fontScale  // short screens with large text drop what can be missed
                    if (checking) LevelCheckPanel(roomy, onFly = { asked = it; go(it) }, onStart = { Hijaiyah.startFrom(context, it); start0 = Hijaiyah.start(context); checking = false; go(it) })
                    else if (planet == 0) Overview(done, roomy, fresh = start0 == 0 && done.take(6).none { true in it }) { asked = LevelCheck.book(LevelCheck.ALL); checking = true } else Lesson(planet - 1, sel[planet - 1], done[planet - 1], planetOpen[planet - 1], roomy) { begin(planet - 1, sel[planet - 1]) }
                }
                Row(Modifier.padding(top = 14.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(Solar.COUNT + 1) { i ->
                        val on = i == planet; val dot = RoundedCornerShape(4.dp)
                        Spacer(Modifier.size(if (on) 22.dp else 7.dp, 7.dp).clip(dot).then(if (i == 0 && !on) Modifier.border(1.dp, Color(0xFF5D6680), dot) else Modifier.background(if (on) Color(0xFFE9ECF5) else Color(0xFF3A4256))))
                    }
                }
            }
            if (offer && !checking) Offer(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp)) { offer = false; if (it) onSimple() }
        }
    }
}

private class SolarView(context: Context, background: Int) : GLSurfaceView(context) {
    val solar = SolarRenderer(context, background) { requestRender() }
    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(SolarRenderer::chooseConfig)
        preserveEGLContextOnPause = true
        setRenderer(solar)
        renderMode = RENDERMODE_WHEN_DIRTY
    }
}

/** A thin dashed line just under a text, fitted to end on a whole dash. */
internal fun Modifier.dashed(color: Color) = drawBehind {
    val y = size.height + 3.dp.toPx()
    val dashes = ((size.width / 1.dp.toPx() + 5) / 11).roundToInt().coerceAtLeast(2)  // about 6 dp each, 5 dp apart
    val unit = size.width / (dashes * 11 - 5)
    drawLine(color.copy(alpha = color.alpha * .6f), Offset(0f, y), Offset(size.width, y), 1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6 * unit, 5 * unit)))
}

/** A plain text button: [text] over a dashed line, which is left out while not [enabled]. */
@Composable
internal fun DashedLink(text: String, size: TextUnit, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Box(modifier.clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick).sizeIn(minWidth = 48.dp, minHeight = 48.dp).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center) {
        Text(text, if (enabled) Modifier.dashed(color) else Modifier, fontSize = size, fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Medium, color = color)
    }
}

/** Shown once when the planets stutter: whether to switch to the plain page. */
@Composable
private fun Offer(modifier: Modifier, onAnswer: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(modifier.widthIn(max = 460.dp).fillMaxWidth().flat(c.surfaceContainerHigh, c.outline, 20.dp).pointerInput(Unit) {}.padding(16.dp)) {
        Text(stringResource(R.string.simple_offer), fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Text(stringResource(R.string.simple_offer_hint), Modifier.padding(top = 2.dp, bottom = 12.dp), fontSize = 14.sp, lineHeight = 20.sp, color = c.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton(stringResource(R.string.learn_no), { onAnswer(false) }, Modifier.weight(1f), filled = false, arrow = false)
            PillButton(stringResource(R.string.simple_switch), { onAnswer(true) }, Modifier.weight(1f), arrow = false)
        }
    }
}

/** The planets of the whole system, and the numbers under the moons in view: what is tapped. */
@Composable
private fun Labels(frame: () -> SolarFrame?, planet: Int, sel: List<Int>, done: List<List<Boolean>>, bright: Array<BooleanArray>, w: Float, h: Float, onPlanet: (Int) -> Unit, onPick: (Int) -> Unit) {
    val names = stringArrayResource(R.array.planets)
    val stages = List(Solar.COUNT) { stage(it) }
    val moon = stringResource(R.string.solar_moon)
    val surahs = surahInfo()
    if (planet <= 1) for (i in 0 until Solar.COUNT) Box(Modifier.size(56.dp)
        .graphicsLayer {
            val f = frame() ?: return@graphicsLayer
            val (x, y) = f.project(Solar.DIST[i] * kotlin.math.cos(Solar.ANGLE[i]), 0f, Solar.DIST[i] * sin(Solar.ANGLE[i]))
            translationX = (x - 28).dp.toPx(); translationY = (y - 28).dp.toPx(); alpha = clamp(1 - f.at * 2.5f); compositingStrategy = CompositingStrategy.ModulateAlpha
        }
        .clickable(remember { MutableInteractionSource() }, null, enabled = planet == 0, role = Role.Button) { onPlanet(i) }
        .semantics { contentDescription = "${names[i]}, ${stages[i]}" })
    if (planet > 0) {
        val p = planet - 1
        for (k in (sel[p] - 4).coerceAtLeast(0)..(sel[p] + 4).coerceAtMost(done[p].size - 1)) key(p, k) {
            val on = k == sel[p]
            val title = if (p < 6) stringResource(R.string.learn_lesson, k + 1) else surahs[Stages.SURAHS[p - 6][k]]?.latin.orEmpty()
            Box(Modifier.size(60.dp)
                .graphicsLayer {
                    val f = frame(); val m = f?.takeIf { it.near == planet }?.moon(k)
                    if (f == null || m == null) { alpha = 0f; translationX = -1000.dp.toPx(); return@graphicsLayer }
                    val (x, y) = f.project(m[0], m[1], m[2], f.proj)
                    translationX = (x - 30).dp.toPx(); translationY = (y - 30).dp.toPx(); alpha = f.still * clamp(2.6f - abs(k - f.turn)); compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onPick(k) }
                .semantics { contentDescription = title; selected = on }, contentAlignment = Alignment.TopCenter) {
                val file = Solar.moon(p, k)
                val name = when { !on || p < 2 -> ""; file == "rock" -> " · $moon"; else -> " · " + file.replaceFirstChar { it.uppercase() } }
                Text("${k + 1}$name", Modifier.wrapContentWidth(unbounded = true).clearAndSetSemantics {}.graphicsLayer {
                    val f = frame(); val m = f?.moon(k) ?: return@graphicsLayer
                    translationY = (30 + m[3] * f.proj[5] * h / 2 / -m[2] + 3).dp.toPx()
                }, fontSize = 13.sp, softWrap = false, maxLines = 1, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                    color = when { on -> Color.White; done[p][k] -> MaterialTheme.colorScheme.primary; else -> Color(0xFF8E97AD) })
            }
        }
    }
}

@Composable
private fun surahInfo(): Map<Int, SurahInfo> { val c = LocalContext.current; return remember { Surahs.all(c).associateBy { it.n } } }

@Composable
internal fun stage(planet: Int) = if (planet < 6) stringResource(R.string.learn_book, planet + 1) else stringResource(R.string.solar_juz_amma, planet - 5)

@Composable
private fun Overview(done: List<List<Boolean>>, roomy: Boolean, fresh: Boolean, onCheck: () -> Unit) {
    val c = MaterialTheme.colorScheme; val links = LocalUriHandler.current
    Text(stringResource(R.string.solar_all_done, done.sumOf { d -> d.count { it } }, done.sumOf { it.size }), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    DashedLink(stringResource(if (fresh) R.string.level_link_new else R.string.level_link), 15.sp, onCheck)
    if (roomy) Text(stringResource(R.string.solar_hint), Modifier.padding(top = 4.dp), fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
    Text(stringResource(R.string.learn_teacher), Modifier.padding(top = 8.dp), fontSize = 12.5.sp, lineHeight = 17.sp, textAlign = TextAlign.Center)
    Text(stringResource(R.string.solar_credit), Modifier.padding(top = 2.dp).clickable { links.openUri("https://www.solarsystemscope.com/textures/") }.padding(vertical = 6.dp), fontSize = 11.sp, lineHeight = 15.sp, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
}

/** The picked lesson: its first letters, its name, which starts it like its moon does, the progress, and a verse, hadith or saying about learning. */
@Composable
private fun Lesson(p: Int, k: Int, done: List<Boolean>, planetOpen: Boolean, roomy: Boolean, onStart: () -> Unit) {
    val c = MaterialTheme.colorScheme; val context = LocalContext.current
    val surah = if (p > 5) surahInfo()[Stages.SURAHS[p - 6][k]] else null
    val open = Stages.open(context, p, k)
    val first = done.indexOf(false)
    Text(surah?.ar ?: Iqro.BOOKS[p].lessons[k].items.first().ar, fontSize = 32.sp, lineHeight = 50.sp, color = Color.White, maxLines = 1)
    DashedLink(surah?.latin ?: stringResource(R.string.learn_lesson, k + 1), 19.sp, onStart, enabled = open)
    Text(stringResource(R.string.solar_progress, stage(p), done.count { it }, done.size), fontSize = 14.sp, lineHeight = 20.sp, color = c.onSurfaceVariant)
    val note = when {
        !planetOpen -> stringResource(R.string.solar_finish_first, stage(p - 1))
        !open -> stringResource(R.string.solar_finish_first, stringResource(R.string.learn_lesson, first + 1))
        k == 0 -> stringResource(R.string.solar_tap)
        else -> null
    }
    if (note != null) Text(note, Modifier.padding(top = 8.dp), fontSize = 14.sp, lineHeight = 20.sp, color = if (open) c.primary else c.onSurfaceVariant, textAlign = TextAlign.Center)
    if (roomy) {
        val (words, source) = stringArrayResource(R.array.solar_quotes)[Stages.quote(done, k, open, planetOpen)].split("|")
        Column(Modifier.padding(top = 12.dp).widthIn(max = 330.dp).heightIn(min = 58.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(words, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading))
            Text(source, Modifier.padding(top = 2.dp), fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}
