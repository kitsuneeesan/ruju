package com.kitsuneeesan.ruju

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.opengl.EGL14
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

internal fun smooth(t: Float) = t * t * (3 - 2 * t)
internal fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
internal fun clamp(t: Float) = t.coerceIn(0f, 1f)

/** One moment of the solar system, made by the screen for each frame. [at]: 0 = the whole system, 1–8 = a planet; [orbit]: seconds spent over the whole system, which turns meanwhile; sizes in dp. */
internal class SolarFrame(
    val at: Float, val yaw: Float, val pitch: Float, val zoom: Float, val lift: Float, val turn: Float,
    val clock: Float, val orbit: Float, val width: Float, val height: Float, val open: BooleanArray, val bright: BooleanArray,
) {
    val near = at.roundToInt()
    /** 1 while resting at a planet, 0 between planets and over the whole system. */
    val still = if (near > 0) 1 - smooth(clamp(abs(at - near) * 2.5f)) else 0f
    val far = 1 - clamp(at)
    val eye = FloatArray(3)
    val view = FloatArray(16)
    val proj = FloatArray(16)
    val viewProj = FloatArray(16)

    init {
        val k = max(1f, .486f / (width / height))
        // Over the whole system the camera circles the sun, so the planets go round; the turn nearest the first planet's side makes for a short flight.
        val first = Solar.ANGLE[0] + Solar.YAW[0] - .1f
        val round = first + (orbit * .05f - first).let { it - 2 * PI.toFloat() * floor(it / (2 * PI.toFloat()) + .5f) }
        // A camera stop: angle and radius of what it looks at, distance, elevation, side and how far it sits below.
        fun stop(i: Int) = if (i == 0) floatArrayOf(.1f, 0f, 250 * k, .5f, round, -9.8f * k)
            else (i - 1).let { floatArrayOf(Solar.ANGLE[it], Solar.DIST[it], 9.2f * k * (if (height <= 700) 1.14f else 1f), .3f, Solar.YAW[it], -.75f * k) }
        val i = min(Solar.COUNT - 1, floor(at).toInt())
        val f = smooth(at - i)
        val p = stop(i); val q = stop(i + 1)
        val own = if (near > 0) 1 - smooth(clamp(abs(at - near) * 2)) else 0f
        val z = mix(1f, zoom, own)
        val between = if (i > 0) sin(PI.toFloat() * f) else 0f
        val d = exp(mix(ln(p[2]), ln(q[2]), f)) * z * (1 + .9f * between)
        val a = mix(p[0], q[0], f); val r = mix(p[1], q[1], f)
        val e = mix(p[3], q[3], f) + pitch * own + .22f * between
        val t = a + mix(p[4], q[4], f) + yaw * own
        val tx = r * cos(a); val tz = r * sin(a)
        val dir = floatArrayOf(cos(e) * cos(t), sin(e), cos(e) * sin(t))
        val up = floatArrayOf(-sin(e) * cos(t), cos(e), -sin(e) * sin(t))
        val y = mix(p[5], q[5], f) * z
        eye[0] = tx + d * dir[0] + up[0] * y; eye[1] = d * dir[1] + up[1] * y; eye[2] = tz + d * dir[2] + up[2] * y
        Matrix.setLookAtM(view, 0, eye[0], eye[1], eye[2], eye[0] - dir[0], eye[1] - dir[1], eye[2] - dir[2], up[0], up[1], up[2])
        Matrix.setRotateM(proj, 0, 12f * smooth(far), 0f, 0f, 1f)  // the whole system leans a little
        Matrix.multiplyMM(viewProj, 0, proj, 0, view, 0); viewProj.copyInto(view)
        // The near plane follows the distance: with a fixed one the far side of a planet wins over its front from afar.
        Matrix.perspectiveM(proj, 0, 40f, width / height, max(.5f, d * .15f), 900f)
        proj[9] -= 2 * lift / height
        Matrix.multiplyMM(viewProj, 0, proj, 0, view, 0)
    }

    /** Where a point of the scene (or, with [m] = [proj], of the camera's own space) lands on the screen, in dp. */
    fun project(x: Float, y: Float, z: Float, m: FloatArray = viewProj): Pair<Float, Float> {
        val w = m[3] * x + m[7] * y + m[11] * z + m[15]
        return (((m[0] * x + m[4] * y + m[8] * z + m[12]) / w + 1) / 2 * width) to ((1 - (m[1] * x + m[5] * y + m[9] * z + m[13]) / w) / 2 * height)
    }

    fun scale(i: Int) = mix(1f, Solar.FAR[i] / Solar.SIZE[i], smooth(far)) * (if (near == i + 1) 1f else 1 - .65f * still)

    /** Moon [k] of the planet in view, in the camera's space: x, y, z and radius; null when it is out of the row. */
    fun moon(k: Int): FloatArray? {
        val o = k - turn; val a = abs(o)
        val show = still * clamp((zoom - .6f) / .3f)
        if (a >= 2.6f || show < .01f) return null
        val back = 1 - cos(o * .55f)
        return floatArrayOf(sin(o * .55f) * min(1f, width / height / .478f), -.6f + .34f * back, -6 - 1.5f * back,
            show * clamp((2.6f - a) * 2) * (.085f + .075f * smooth(clamp(1 - a))))
    }

    /** Radius in dp of the planet in view. */
    fun planetRadius() = Solar.SIZE[max(0, near - 1)] * proj[5] * height / 2 / (9.2f * zoom)
}

/** The eight planets: where they stand, how big and tilted they are, and the moons each really has. */
internal object Solar {
    const val COUNT = 8
    val DIST = floatArrayOf(13f, 16f, 19f, 22f, 28.6f, 32.4f, 36f, 39.4f)
    val ANGLE = floatArrayOf(.5f, 1.75f, 2.95f, 4.2f, 5.35f, 6.7f, 8.64f, 10f)
    val SIZE = floatArrayOf(.8f, .88f, .92f, .86f, 1.02f, .7f, .84f, .82f)
    /** Radii over the whole system: in the real order of size, but far closer together, or Mercury would be a dot next to Jupiter. The sun is [SUN]. */
    val FAR = floatArrayOf(1.3f, 2.1f, 2.2f, 1.6f, 5f, 4f, 3f, 2.9f)
    const val SUN = 5.8f
    val YAW = floatArrayOf(1.75f, 1.7f, 1.7f, 1.7f, 1.72f, 1.62f, 1.7f, 1.7f)
    val TILT = floatArrayOf(.03f, .05f, .41f, .44f, .06f, .46f, 1.35f, .49f)
    val SPIN = floatArrayOf(1f, 1f, 4.4f, 1f, 2.2f, 1f, 1f, 1f)
    val MAP = listOf("mercury", "venus", "earth", "mars", "jupiter", "saturn", "uranus", "neptune")
    val BUMP = floatArrayOf(.02f, 0f, 0f, .016f, 0f, 0f, 0f, 0f)
    val WRAP = floatArrayOf(0f, .12f, .05f, .03f, .06f, .06f, .08f, .06f)
    val AIR = intArrayOf(0, 0xe8b56a, 0x4f93ff, 0xd98a5c, 0xc9a27c, 0xd8c08c, 0xa8ecf0, 0x5b8cff)
    val AIR_K = floatArrayOf(0f, .55f, 1.1f, .4f, .22f, .2f, .45f, .7f)
    /** Map files; Mercury and Venus have no moons, so theirs are plain and stay unnamed. "rock" is our Moon. */
    val MOONS = listOf(listOf("mercury", "rock"), listOf("rock", "mercury"), listOf("rock"), listOf("phobos", "deimos"), listOf("io", "europa", "ganymede", "callisto"),
        listOf("titan", "enceladus", "rhea", "iapetus", "dione", "tethys", "mimas"), listOf("titania", "oberon", "ariel", "umbriel", "miranda"), listOf("triton"))

    fun moon(planet: Int, k: Int) = MOONS[planet][k % MOONS[planet].size]
}

/** Draws [frame] with OpenGL ES 3: textured planets lit only by the sun, moons, orbits, the asteroid belt and the Milky Way. */
internal class SolarRenderer(private val context: Context, private val background: Int, private val redraw: () -> Unit) : GLSurfaceView.Renderer {
    @Volatile var frame: SolarFrame? = null
    @Volatile var moving = false  // something moves, so frames should follow each other quickly
    @Volatile var onStutter: (() -> Unit)? = null
    private val pace = Pace()

    private class Mesh(val vao: Int, val count: Int)
    private class Program(val id: Int) { val at = HashMap<String, Int>(); fun loc(n: String) = at.getOrPut(n) { glGetUniformLocation(id, n) } }

    private val loader = Executors.newSingleThreadExecutor()
    private val loaded = ConcurrentLinkedQueue<Triple<Int, String, Bitmap>>()
    private var context3d = 0  // counts GL contexts, so a map decoded for a lost one is dropped
    private val asked = HashSet<String>()
    private val maps = HashMap<String, Int>()
    private val shown = HashMap<Int, Long>()  // when each planet's maps were ready, for its fade-in

    private lateinit var surface: Program; private lateinit var halo: Program; private lateinit var ring: Program; private lateinit var sun: Program
    private lateinit var sky: Program; private lateinit var star: Program; private lateinit var line: Program; private lateinit var glow: Program; private lateinit var belt: Program
    private lateinit var ball: Mesh; private lateinit var lump: Mesh; private lateinit var annulus: Mesh; private lateinit var circle: Mesh; private lateinit var quad: Mesh
    private lateinit var stars: Mesh; private lateinit var rocks: Mesh
    private val model = FloatArray(16); private val tmp = FloatArray(16); private val world = FloatArray(16)

    fun close() { loader.shutdownNow() }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        context3d++; maps.clear(); asked.clear(); shown.clear()
        surface = program(VS, SURFACE); halo = program(VS, HALO); ring = program(VS, RING); sun = program(VS, SUN); sky = program(VS, SKY)
        star = program(STAR_VS, STAR); line = program(VS, LINE); glow = program(GLOW_VS, GLOW); belt = program(BELT_VS, BELT)
        val rnd = Random(7)
        val noise = FloatArray(4096) { rnd.nextFloat() }
        ball = sphere(112, 72) { _, _, _ -> 1f }
        // Phobos and Deimos are too small to be round.
        lump = sphere(72, 48, floatArrayOf(1.2f, .86f, .95f)) { x, y, z -> .72f + fbm(noise, x * 1.4f + 9, y * 1.4f + 4, z * 1.4f, 2) * .6f }
        annulus = mesh(FloatArray(182 * 2 * 8).also { v -> for (j in 0..181) for (s in 0..1) {
            val a = j * 2 * PI.toFloat() / 180; val r = if (s == 0) RING_IN else RING_OUT; val o = (j * 2 + s) * 8
            v[o] = r * cos(a); v[o + 2] = r * sin(a); v[o + 4] = 1f; v[o + 6] = s.toFloat(); v[o + 7] = .5f
        } }, null, 364)
        circle = mesh(FloatArray(360 * 8).also { v -> for (j in 0 until 360) { v[j * 8] = cos(j * PI.toFloat() / 180); v[j * 8 + 2] = sin(j * PI.toFloat() / 180) } }, null, 360)
        quad = mesh(FloatArray(32).also { v -> for (j in 0..3) { v[j * 8] = (j and 1) - .5f; v[j * 8 + 1] = (j shr 1) - .5f; v[j * 8 + 6] = (j and 1).toFloat(); v[j * 8 + 7] = (j shr 1).toFloat() } }, null, 4)
        // Single stars, most of them faint: position, colour, size.
        stars = mesh(FloatArray(STARS * 8).also { v -> repeat(STARS) { i ->
            val y = rnd.nextFloat() * 2 - 1; val a = rnd.nextFloat() * 2 * PI.toFloat(); val s = sqrt(1 - y * y)
            val b = .18f + .82f * rnd.nextFloat().pow(5); val h = rnd.nextFloat(); val o = i * 8
            v[o] = 400 * s * cos(a); v[o + 1] = 400 * y; v[o + 2] = 400 * s * sin(a)
            v[o + 3] = b * (if (h < .3f) .75f else 1f); v[o + 4] = b * (if (h < .3f || h > .8f) .85f else 1f); v[o + 5] = b * (if (h > .8f) .68f else 1f)
            v[o + 6] = 1.1f + 2.4f * rnd.nextFloat().pow(7)
        } }, null, STARS)
        rocks = belt(noise, rnd)
        glClearColor(Color.red(background) / 255f, Color.green(background) / 255f, Color.blue(background) / 255f, 1f)
        glEnable(GL_DEPTH_TEST); glDepthFunc(GL_LEQUAL)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) = glViewport(0, 0, width, height)

    override fun onDrawFrame(gl: GL10?) {
        loaded.poll()?.let { (from, name, map) -> if (from == context3d) maps[name] = upload(map) else map.recycle() }
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        val f = frame ?: return
        glDepthMask(false); glDisable(GL_DEPTH_TEST); glEnable(GL_BLEND); glBlendFunc(GL_ONE, GL_ONE)
        map("milkyway")?.let { m ->
            use(sky, f); bind("map", sky, 0, m)
            Matrix.setIdentityM(model, 0); Matrix.rotateM(model, 0, 60f, 1f, 0f, 0f); Matrix.rotateM(model, 0, 23f, 0f, 1f, 0f); Matrix.rotateM(model, 0, 29f, 0f, 0f, 1f); Matrix.scaleM(model, 0, 420f, 420f, 420f)
            draw(sky, ball)
        }
        use(star, f); glUniform1f(star.loc("px"), context.resources.displayMetrics.density * .8f); glBindVertexArray(stars.vao); glDrawArrays(GL_POINTS, 0, stars.count)
        // The orbits go behind everything: the planets are drawn far too big for them, so the lines would cut through planets and rings.
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA); use(line, f)
        for (i in 0 until Solar.COUNT) {
            Matrix.setIdentityM(model, 0); Matrix.scaleM(model, 0, Solar.DIST[i], 1f, Solar.DIST[i]); loop((if (f.open[i]) .42f else .2f) * (1 - f.still))
        }
        glEnable(GL_DEPTH_TEST); glDepthMask(true)
        // So do the asteroids, or they would stick out of Jupiter, which reaches into their belt.
        if (f.still < .99f) map("rock")?.let { m ->
            use(belt, f); bind("map", belt, 0, m); glUniform1f(belt.loc("alpha"), 1 - f.still);
            Matrix.setIdentityM(model, 0); Matrix.rotateM(model, 0, f.clock * .09f, 0f, 1f, 0f); glUniformMatrix4fv(belt.loc("model"), 1, false, model, 0)
            glBindVertexArray(rocks.vao); glDrawElementsInstanced(GL_TRIANGLES, rocks.count, GL_UNSIGNED_SHORT, 0, ROCKS)
            glClear(GL_DEPTH_BUFFER_BIT)
        }
        glDisable(GL_BLEND)

        val sunSize = mix(.54f, Solar.SUN, f.far)
        map("sun")?.let { m ->
            use(sun, f); bind("map", sun, 0, m); glUniform1f(sun.loc("t"), f.clock)
            Matrix.setIdentityM(model, 0); Matrix.scaleM(model, 0, sunSize, sunSize, sunSize); draw(sun, ball)
        }
        // The planet in view first, so its maps are asked for first.
        val order = (0 until Solar.COUNT).sortedBy { abs(it + 1 - f.near) }
        val fades = FloatArray(Solar.COUNT)
        for (i in order) fades[i] = planet(f, i)
        if (f.near > 0) moons(f)

        glEnable(GL_BLEND); glDepthMask(false)
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA)
        use(line, f)
        for ((r, a) in listOf(1.36f to .2f, 1.52f to .45f)) { place(f, 6); (Solar.SIZE[6] * r * f.scale(6)).let { Matrix.scaleM(model, 0, it, it, it) }; loop(a * fades[6]) }
        saturnRing(f, fades[5])
        glBlendFunc(GL_ONE, GL_ONE)
        use(halo, f)
        for (i in 0 until Solar.COUNT) if (Solar.AIR_K[i] > 0 && fades[i] > 0) {
            Matrix.setIdentityM(model, 0); Matrix.translateM(model, 0, Solar.DIST[i] * cos(Solar.ANGLE[i]), 0f, Solar.DIST[i] * sin(Solar.ANGLE[i]))
            (Solar.SIZE[i] * f.scale(i) * (if (i == 2) 1.05f else 1.035f)).let { Matrix.scaleM(model, 0, it, it, it) }
            colour(halo, "c", Solar.AIR[i]); glUniform1f(halo.loc("k"), Solar.AIR_K[i] * (if (i == 2) 1.15f else .8f) * fades[i]); draw(halo, ball)
        }
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_COLOR)  // a light over a light brightens it without clipping
        use(glow, f); glUniformMatrix4fv(glow.loc("view"), 1, false, f.view, 0); glUniformMatrix4fv(glow.loc("proj"), 1, false, f.proj, 0)
        glUniform1f(glow.loc("size"), 2 * GLOW_REACH * sunSize); glUniform1f(glow.loc("t"), f.clock); glBindVertexArray(quad.vao); glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
        glDisable(GL_BLEND); glDepthMask(true)
        if (loaded.isNotEmpty()) redraw()
        if (!moving || maps.size < asked.size) pace.pause() else if (onStutter != null && pace.stutters(System.nanoTime())) { onStutter?.invoke(); onStutter = null }
    }

    /** Puts [model] at planet [i], tilted. */
    private fun place(f: SolarFrame, i: Int) {
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, Solar.DIST[i] * cos(Solar.ANGLE[i]), 0f, Solar.DIST[i] * sin(Solar.ANGLE[i]))
        Matrix.rotateM(model, 0, deg(PI.toFloat() / 2 - Solar.ANGLE[i] - Solar.YAW[i]), 0f, 1f, 0f)
        if (i == 6) Matrix.rotateM(model, 0, deg(.42f), 1f, 0f, 0f)
        Matrix.rotateM(model, 0, -deg(Solar.TILT[i]), 0f, 0f, 1f)
    }

    /** Draws planet [i] once its maps are there; returns how far it has faded in, dimmed while locked. */
    private fun planet(f: SolarFrame, i: Int): Float {
        val map = map(Solar.MAP[i]); val night = if (i == 2) map("night") else 0; val clouds = if (i == 2) map("clouds") else 0; val rings = if (i == 5) map("ring") else 0
        if (map == null || night == null || clouds == null || rings == null) return 0f
        val now = System.nanoTime()
        val on = clamp((now - shown.getOrPut(i) { now }) / 4e8f + .02f) * (if (f.open[i]) 1f else .5f)
        if (on < (if (f.open[i]) 1f else .5f)) redraw()
        place(f, i)
        val axis = floatArrayOf(model[4], model[5], model[6]); val size = Solar.SIZE[i] * f.scale(i); val at = floatArrayOf(model[12], model[13], model[14])
        Matrix.rotateM(model, 0, deg(Solar.SPIN[i] + f.clock * (if (i > 3) .09f else .05f) + f.orbit * .3f), 0f, 1f, 0f); Matrix.scaleM(model, 0, size, size, size)
        use(surface, f)
        bind("map", surface, 0, map); bind("night", surface, 1, night); bind("clouds", surface, 2, clouds); bind("ringMap", surface, 3, rings)
        lit(bump = Solar.BUMP[i], wrap = Solar.WRAP[i], airK = Solar.AIR_K[i], on = on, ambient = .012f + .12f * f.far)  // some light on the night sides that face us over the whole system
        glUniform1f(surface.loc("earth"), if (i == 2) 1f else 0f); glUniform1f(surface.loc("drift"), -f.clock * .0012f); colour(surface, "air", Solar.AIR[i])
        glUniform3fv(surface.loc("axis"), 1, axis, 0); glUniform3fv(surface.loc("mid"), 1, at, 0)
        glUniform2f(surface.loc("ring"), if (i == 5) size * RING_IN else 0f, if (i == 5) size * RING_OUT else 0f)
        draw(surface, ball)
        return on
    }

    private fun lit(bump: Float, wrap: Float, airK: Float, on: Float, ambient: Float) {
        glUniform1f(surface.loc("bump"), bump); glUniform1f(surface.loc("wrap"), wrap); glUniform1f(surface.loc("airK"), airK); glUniform1f(surface.loc("on"), on); glUniform1f(surface.loc("ambient"), ambient)
    }

    /** The row of lesson moons rides with the camera, so it stays in reach however the planet is turned. */
    private fun moons(f: SolarFrame) {
        Matrix.invertM(world, 0, f.view, 0)
        use(surface, f); glUniform1f(surface.loc("earth"), 0f); glUniform2f(surface.loc("ring"), 0f, 0f)
        for (k in f.bright.indices) {
            val (x, y, z, r) = f.moon(k) ?: continue
            val name = Solar.moon(f.near - 1, k); val map = map(name) ?: continue
            Matrix.setIdentityM(tmp, 0); Matrix.translateM(tmp, 0, x, y, z)
            Matrix.rotateM(tmp, 0, 40f * sin(k * 2.4f), 1f, 0f, 0f); Matrix.rotateM(tmp, 0, k * 137f + deg(f.clock * .16f), 0f, 1f, 0f); Matrix.scaleM(tmp, 0, r, r, r)
            Matrix.multiplyMM(model, 0, world, 0, tmp, 0)
            bind("map", surface, 0, map)
            lit(bump = if (name == "titan" || name == "europa") .0004f else .003f, wrap = 0f, airK = 0f, on = if (f.bright[k]) 1f else .3f, ambient = .1f)
            draw(surface, if (f.near == 4) lump else ball)
        }
    }

    private fun saturnRing(f: SolarFrame, on: Float) {
        val map = map("ring") ?: return
        if (on == 0f) return
        place(f, 5); val size = Solar.SIZE[5] * f.scale(5)
        use(ring, f); bind("map", ring, 0, map)
        glUniform3f(ring.loc("mid"), model[12], model[13], model[14]); glUniform1f(ring.loc("r"), size); glUniform1f(ring.loc("on"), on)
        glUniform1f(ring.loc("far"), f.far)  // from afar the planet's shadow looks like a piece missing from the ring
        Matrix.scaleM(model, 0, size, size, size); glUniformMatrix4fv(ring.loc("model"), 1, false, model, 0)
        glBindVertexArray(annulus.vao); glDrawArrays(GL_TRIANGLE_STRIP, 0, annulus.count)
    }

    private fun loop(alpha: Float) {
        if (alpha <= .005f) return
        glUniform1f(line.loc("alpha"), alpha); glUniformMatrix4fv(line.loc("model"), 1, false, model, 0)
        glLineWidth(context.resources.displayMetrics.density * .6f); glBindVertexArray(circle.vao); glDrawArrays(GL_LINE_LOOP, 0, circle.count)
    }

    private fun use(p: Program, f: SolarFrame) { glUseProgram(p.id); glUniformMatrix4fv(p.loc("vp"), 1, false, f.viewProj, 0); glUniform3fv(p.loc("eye"), 1, f.eye, 0) }
    private fun draw(p: Program, m: Mesh) { glUniformMatrix4fv(p.loc("model"), 1, false, model, 0); glBindVertexArray(m.vao); glDrawElements(GL_TRIANGLES, m.count, GL_UNSIGNED_SHORT, 0) }
    private fun bind(name: String, p: Program, unit: Int, map: Int) { glActiveTexture(GL_TEXTURE0 + unit); glBindTexture(GL_TEXTURE_2D, map); glUniform1i(p.loc(name), unit) }
    private fun colour(p: Program, name: String, rgb: Int) = glUniform3f(p.loc(name), (rgb shr 16 and 255) / 255f, (rgb shr 8 and 255) / 255f, (rgb and 255) / 255f)
    private fun deg(rad: Float) = rad * 180 / PI.toFloat()

    /** The uploaded map, or null while it is still being decoded in the background. */
    private fun map(name: String): Int? {
        maps[name]?.let { return it }
        if (asked.add(name) && !loader.isShutdown) {
            val from = context3d
            loader.execute {
                val b = context.assets.open("planets/$name.webp").use { BitmapFactory.decodeStream(it) }
                loaded.add(Triple(from, name, b)); redraw()
            }
        }
        return null
    }

    private fun upload(b: Bitmap): Int {
        val id = IntArray(1); glGenTextures(1, id, 0); glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, id[0])
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GL_TEXTURE_2D, 0, b, 0); glGenerateMipmap(GL_TEXTURE_2D); b.recycle()
        return id[0]
    }

    private fun program(vs: String, fs: String): Program {
        val id = glCreateProgram()
        for ((type, src) in listOf(GL_VERTEX_SHADER to vs, GL_FRAGMENT_SHADER to fs)) {
            val s = glCreateShader(type); glShaderSource(s, "#version 300 es\nprecision highp float;\n$src"); glCompileShader(s)
            val ok = IntArray(1); glGetShaderiv(s, GL_COMPILE_STATUS, ok, 0); check(ok[0] != 0) { glGetShaderInfoLog(s) }
            glAttachShader(id, s); glDeleteShader(s)
        }
        glLinkProgram(id)
        val ok = IntArray(1); glGetProgramiv(id, GL_LINK_STATUS, ok, 0); check(ok[0] != 0) { glGetProgramInfoLog(id) }
        return Program(id)
    }

    /** Vertices of 8 floats: position, normal (or colour), map position. */
    private fun mesh(v: FloatArray, index: ShortArray?, count: Int): Mesh {
        val vao = IntArray(1); glGenVertexArrays(1, vao, 0); glBindVertexArray(vao[0])
        buffer(GL_ARRAY_BUFFER, v)
        for ((slot, size, at) in listOf(Triple(0, 3, 0), Triple(1, 3, 12), Triple(2, 2, 24))) { glEnableVertexAttribArray(slot); glVertexAttribPointer(slot, size, GL_FLOAT, false, 32, at) }
        if (index != null) {
            val b = IntArray(1); glGenBuffers(1, b, 0); glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, b[0])
            glBufferData(GL_ELEMENT_ARRAY_BUFFER, index.size * 2, ByteBuffer.allocateDirect(index.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().put(index).apply { position(0) }, GL_STATIC_DRAW)
        }
        glBindVertexArray(0)
        return Mesh(vao[0], count)
    }

    private fun buffer(target: Int, v: FloatArray) {
        val b = IntArray(1); glGenBuffers(1, b, 0); glBindBuffer(target, b[0])
        glBufferData(target, v.size * 4, ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(v).apply { position(0) }, GL_STATIC_DRAW)
    }

    /** A sphere of [w] × [h] faces whose radius follows [shape], stretched by [stretch]. */
    private fun sphere(w: Int, h: Int, stretch: FloatArray = floatArrayOf(1f, 1f, 1f), shape: (Float, Float, Float) -> Float): Mesh {
        fun point(i: Int, j: Int): FloatArray {
            val a = 2 * PI.toFloat() * (i % w) / w; val b = PI.toFloat() * j.coerceIn(0, h) / h
            val x = -cos(a) * sin(b); val y = cos(b); val z = sin(a) * sin(b); val r = shape(x, y, z)
            return floatArrayOf(x * r * stretch[0], y * r * stretch[1], z * r * stretch[2])
        }
        val v = FloatArray((w + 1) * (h + 1) * 8)
        for (j in 0..h) for (i in 0..w) {
            val p = point(i, j); val o = (j * (w + 1) + i) * 8
            // The slope from the neighbours; at the poles simply outwards.
            val e = point(i + 1, j); val l = point(i + w - 1, j); val u = point(i, j - 1); val d = point(i, j + 1)
            val ax = e[0] - l[0]; val ay = e[1] - l[1]; val az = e[2] - l[2]; val bx = u[0] - d[0]; val by = u[1] - d[1]; val bz = u[2] - d[2]
            var n = floatArrayOf(ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx)
            if (j == 0 || j == h) n = p.copyOf()
            val s = 1 / sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2])
            p.copyInto(v, o); v[o + 3] = n[0] * s; v[o + 4] = n[1] * s; v[o + 5] = n[2] * s; v[o + 6] = i.toFloat() / w; v[o + 7] = j.toFloat() / h
        }
        val index = ShortArray(w * h * 6); var k = 0
        for (j in 0 until h) for (i in 0 until w) { val a = j * (w + 1) + i; for (q in intArrayOf(a, a + w + 1, a + 1, a + 1, a + w + 1, a + w + 2)) index[k++] = q.toShort() }
        return mesh(v, index, index.size)
    }

    /** One rough rock, drawn many times: each copy has its place, size and turn. */
    private fun belt(noise: FloatArray, rnd: Random): Mesh {
        val m = sphere(18, 12, floatArrayOf(1.25f, .82f, 1f)) { x, y, z -> .55f + fbm(noise, x * 1.3f + 5, y * 1.3f, z * 1.3f, 3) * .9f }
        glBindVertexArray(m.vao)
        buffer(GL_ARRAY_BUFFER, FloatArray(ROCKS * 8).also { v -> repeat(ROCKS) { i ->
            val main = i % 8 > 0; val a = rnd.nextFloat() * 2 * PI.toFloat(); val r = if (main) 25.4f + (rnd.nextFloat() - .5f) * 1.8f else 13 + rnd.nextFloat() * 25; val o = i * 8
            v[o] = r * cos(a); v[o + 1] = (rnd.nextFloat() - .5f) * (if (main) .9f else 4f); v[o + 2] = r * sin(a); v[o + 3] = .05f + (if (main) .24f else .12f) * rnd.nextFloat().pow(2.8f)
            v[o + 4] = rnd.nextFloat() * 6.28f; v[o + 5] = rnd.nextFloat() * 6.28f
        } })
        for ((slot, at) in listOf(3 to 0, 4 to 16)) { glEnableVertexAttribArray(slot); glVertexAttribPointer(slot, 4, GL_FLOAT, false, 32, at); glVertexAttribDivisor(slot, 1) }
        glBindVertexArray(0)
        return m
    }

    private fun fbm(p: FloatArray, x: Float, y: Float, z: Float, octaves: Int): Float {
        fun noise(x: Float, y: Float, z: Float): Float {
            val i = floor(x).toInt(); val j = floor(y).toInt(); val k = floor(z).toInt(); val u = smooth(x - i); val v = smooth(y - j); val w = smooth(z - k)
            fun h(a: Int, b: Int, c: Int) = p[((i + a) * 73 xor (j + b) * 179 xor (k + c) * 283) and 4095]
            return mix(mix(mix(h(0, 0, 0), h(1, 0, 0), u), mix(h(0, 1, 0), h(1, 1, 0), u), v), mix(mix(h(0, 0, 1), h(1, 0, 1), u), mix(h(0, 1, 1), h(1, 1, 1), u), v), w)
        }
        var s = 0f; var a = .5f; var n = 0f; var q = 1f
        repeat(octaves) { s += a * noise(x * q + it * 17, y * q + it * 5, z * q + it * 31); n += a; a *= .5f; q *= 2 }
        return s / n
    }

    companion object {
        private const val STARS = 3200
        private const val ROCKS = 640
        private const val RING_IN = 1.24f
        private const val RING_OUT = 2.05f

        /** Four samples per pixel for smooth edges where the device has them. */
        fun chooseConfig(egl: EGL10, display: javax.microedition.khronos.egl.EGLDisplay): EGLConfig {
            for (samples in intArrayOf(4, 0)) {
                val out = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
                egl.eglChooseConfig(display, intArrayOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, 16,
                    EGL10.EGL_RENDERABLE_TYPE, 0x40, EGL10.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL10.EGL_SAMPLES, samples, EGL14.EGL_NONE), out, 1, n)
                if (n[0] > 0) return out[0]!!
            }
            error("no OpenGL ES 3 configuration")
        }

        private const val VS = """layout(location=0) in vec3 p; layout(location=1) in vec3 n; layout(location=2) in vec2 uv; uniform mat4 vp, model; out vec2 u; out vec3 N, P;
void main(){ u=uv; N=normalize(mat3(model)*n); vec4 w=model*vec4(p,1.); P=w.xyz; gl_Position=vp*w; }"""
        private const val FILM = "vec3 film(vec3 x){x=(x*(2.51*x+.03))/(x*(2.43*x+.59)+.14);return pow(clamp(x,0.,1.),vec3(1./2.2));}"
        // Lit from the origin, with day and night, relief, clouds, city lights, the shadow of a ring, and air at the rim.
        private const val SURFACE = FILM + """float lum(vec3 c){return dot(c,vec3(.3,.6,.1));}
uniform sampler2D map, night, clouds, ringMap; uniform float bump, earth, wrap, airK, drift, on, ambient; uniform vec3 air, axis, mid, eye; uniform vec2 ring; in vec2 u; in vec3 N, P; out vec4 o;
void main(){ vec3 n=normalize(N), g=n, L=normalize(-P), E=normalize(eye-P), a=pow(texture(map,u).rgb,vec3(2.2));
if(bump>0.){ vec2 dx=dFdx(u), dy=dFdy(u); if(abs(dx.x)+abs(dy.x)<.2){ float h=lum(texture(map,u).rgb), hx=lum(texture(map,u+dx).rgb)-h, hy=lum(texture(map,u+dy).rgb)-h;
 vec3 sx=dFdx(P), sy=dFdy(P), r1=cross(sy,n), r2=cross(n,sx); float d=dot(sx,r1); n=normalize(abs(d)*n-bump*sign(d)*(hx*r1+hy*r2)); } }
float s=dot(g,L), lit=max((dot(n,L)+wrap)/(1.+wrap),0.)*smoothstep(-.12-wrap,.06,s); vec3 extra=vec3(0.);
if(earth>.5){ float c=smoothstep(.12,.85,texture(clouds,vec2(u.x+drift,u.y)).r), sea=smoothstep(.0,.06,a.b-a.r)*(1.-c); a=mix(a*1.15,vec3(.86),c);
 extra=vec3(1.,.9,.75)*pow(max(dot(reflect(-L,g),E),0.),38.)*sea*.75*step(0.,s); extra+=pow(texture(night,u).rgb,vec3(1.7))*vec3(1.5,1.15,.7)*smoothstep(.06,-.14,s)*(1.-c*.75); }
if(ring.y>0.){ float k=dot(L,axis), t=dot(mid-P,axis)/k; if(t>0.){ float q=(length(P+t*L-mid)-ring.x)/(ring.y-ring.x); if(q>0.&&q<1.) lit*=1.-.88*texture(ringMap,vec2(q,.5)).a; } }
float rim=pow(1.-max(dot(g,E),0.),2.6); vec3 warm=mix(vec3(1.),vec3(1.,.62,.4),smoothstep(.28,.0,s)*min(airK,1.)*.7);
vec3 c=a*(lit*2.35*warm+ambient*max(dot(n,E),.12))+extra+air*rim*airK*smoothstep(-.18,.45,s); o=vec4(film(c*on),1.); }"""
        private const val HALO = """uniform vec3 c, eye; uniform float k; in vec2 u; in vec3 N, P; out vec4 o;
void main(){ float b=dot(normalize(N),normalize(P-eye)); if(b<=0.) discard; o=vec4(c*pow(clamp(b*2.6,0.,1.),2.2)*k*smoothstep(-.3,.5,dot(normalize(N),normalize(-P))),1.); }"""
        private const val RING = FILM + """uniform sampler2D map; uniform vec3 mid, eye; uniform float r, on, far; in vec2 u; in vec3 N, P; out vec4 o;
void main(){ vec4 t=texture(map,vec2(u.x*.996+.002,.5)); vec3 L=normalize(-P), q=P-mid; float b=dot(q,L), d=sqrt(max(dot(q,q)-b*b,0.)), sh=b<0.?smoothstep(r*.96,r*1.03,d):1.; sh=max(sh,far); o=vec4(film(pow(t.rgb/max(t.a,.01),vec3(2.2))*(1.5*sh+.02)*on),t.a); }"""
        private const val GLOW_REACH = 4.5f  // in radii of the sun
        // White-hot in the middle and more orange towards the edge, as we see less deep there; the grain only shows near the edge.
        private const val SUN = """uniform sampler2D map; uniform float t; uniform vec3 eye; in vec2 u; in vec3 N, P; out vec4 o;
void main(){ vec2 w=texture(map,u*2.+vec2(t*.004,0.)).rg-.5; float g=dot(texture(map,u+w*.03+vec2(t*.002,0.)).rgb,vec3(.5,.4,.1)), f=max(dot(normalize(N),normalize(eye-P)),0.);
vec3 c=mix(vec3(1.,.76,.42),vec3(1.,.91,.66),smoothstep(.0,.5,f)); c=mix(c,vec3(1.,.985,.93),smoothstep(.35,.95,f)); o=vec4(c*mix(.84+.3*g,.93+.12*g,smoothstep(.1,.8,f)),1.); }"""
        private const val SKY = "uniform sampler2D map; uniform vec3 eye; in vec2 u; in vec3 N, P; out vec4 o; void main(){ o=vec4(texture(map,u).rgb*.8,1.); }"
        private const val LINE = "uniform float alpha; uniform vec3 eye; in vec2 u; in vec3 N, P; out vec4 o; void main(){ o=vec4(.62,.74,.92,alpha); }"
        private const val STAR_VS = "layout(location=0) in vec3 p; layout(location=1) in vec3 c; layout(location=2) in vec2 s; uniform mat4 vp; uniform float px; out vec3 t; void main(){ t=c; gl_Position=vp*vec4(p,1.); gl_PointSize=s.x*px; }"
        private const val STAR = "in vec3 t; out vec4 o; void main(){ o=vec4(t*smoothstep(.5,.1,length(gl_PointCoord-.5)),1.); }"
        private const val GLOW_VS = "layout(location=0) in vec3 p; layout(location=2) in vec2 uv; uniform mat4 view, proj; uniform float size; out vec2 u; void main(){ u=uv; vec4 c=view*vec4(0.,0.,0.,1.); c.xy+=p.xy*size; gl_Position=proj*c; }"
        // [d]: distance from the middle in radii of the sun. A bright rim that fades fast, a wide faint haze, and slow uneven streamers; the noise hides banding.
        private const val GLOW = """uniform float t; in vec2 u; out vec4 o; void main(){ vec2 q=(u-.5)*9.; float d=length(q), a=atan(q.y,q.x), x=max(d-1.,0.);
float s=.5+.2*sin(a*3.+t*.05)+.17*sin(a*7.-t*.07+1.7)+.13*sin(a*13.+t*.04+.6), k=.9*exp(-x*5.5)+.3*exp(-x*1.7)*(.65+.7*s)+.05*exp(-x*.7); k*=smoothstep(4.5,2.5,d);
vec3 c=mix(vec3(1.,.42,.12),vec3(1.,.80,.48),clamp(k*1.3,0.,1.))*k; o=vec4(max(c+(fract(sin(dot(gl_FragCoord.xy,vec2(12.99,78.23)))*43758.5)-.5)/255.,0.),1.); }"""
        private const val BELT_VS = """layout(location=0) in vec3 p; layout(location=1) in vec3 n; layout(location=2) in vec2 uv; layout(location=3) in vec4 at; layout(location=4) in vec4 turn; uniform mat4 vp, model; out vec2 u; out vec3 N, P;
void main(){ float a=cos(turn.x), b=sin(turn.x), c=cos(turn.y), d=sin(turn.y); mat3 r=mat3(a,0.,-b,0.,1.,0.,b,0.,a)*mat3(1.,0.,0.,0.,c,d,0.,-d,c); u=uv; vec4 w=model*vec4(r*p*at.w+at.xyz,1.); P=w.xyz; N=mat3(model)*(r*n); gl_Position=vp*w; }"""
        private const val BELT = FILM + "uniform sampler2D map; uniform float alpha; uniform vec3 eye; in vec2 u; in vec3 N, P; out vec4 o; void main(){ vec3 a=pow(texture(map,u).rgb,vec3(2.2))*vec3(.42,.38,.34); o=vec4(film(a*(max(dot(normalize(N),normalize(-P)),0.)*2.6+.05)),alpha); }"
    }
}
