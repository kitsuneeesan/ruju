package com.kitsuneeesan.ruju

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.Build
import android.util.SizeF
import android.widget.RemoteViews
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared 24-hour Hijri-day sine wave geometry used by both [HomeScreen] and [OrbitWidget].
 * Maghrib (left) -> Terbit (center) forms the nighttime valley below the horizon, then
 * Terbit -> Maghrib (right) arches above it, aligning left-to-right with one Maghrib-to-Maghrib Hijri day.
 */
object OrbitMath {
    data class Wave(
        val left: Float,
        val right: Float,
        val xMid: Float,
        val horizonY: Float,
        val ampUp: Float,
        val ampDown: Float,
    )

    data class Trails(
        val nightActive: ClosedFloatingPointRange<Float>?,
        val nightDashed: ClosedFloatingPointRange<Float>?,
        val dayActive: ClosedFloatingPointRange<Float>?,
        val dayDashed: ClosedFloatingPointRange<Float>?,
    )

    fun stateAt(timeSec: Int, sunriseSec: Int, maghribSec: Int): Pair<Float, Boolean> {
        val daySec = ((maghribSec - sunriseSec + 86_400) % 86_400).coerceAtLeast(1)
        val nightSec = (86_400 - daySec).coerceAtLeast(1)
        val sinceMaghrib = (timeSec - maghribSec + 86_400) % 86_400
        return if (sinceMaghrib < nightSec) {
            (sinceMaghrib.toFloat() / nightSec).coerceIn(0f, 1f) to true
        } else {
            ((sinceMaghrib - nightSec).toFloat() / daySec).coerceIn(0f, 1f) to false
        }
    }

    fun wave(left: Float, top: Float, right: Float, bottom: Float, daySec: Int): Wave {
        val w = (right - left).coerceAtLeast(1f)
        val availH = (bottom - top).coerceAtLeast(1f)
        // Left valley represents night (Maghrib -> Terbit); right arch represents day (Terbit -> Maghrib).
        val dayRatio = (daySec.toFloat() / 86_400f).coerceIn(0.45f, 0.58f)
        val nightRatio = 1f - dayRatio
        val xMid = left + w * nightRatio
        val ampUp = availH * dayRatio
        val ampDown = availH * nightRatio
        return Wave(left, right, xMid, top + ampUp, ampUp, ampDown)
    }

    fun point(w: Wave, u: Float, night: Boolean): Pair<Float, Float> {
        val p = u.coerceIn(0f, 1f)
        val x = if (night) w.left + (w.xMid - w.left) * p else w.xMid + (w.right - w.xMid) * p
        val s = sin(Math.PI * p).toFloat()
        val y = if (night) w.horizonY + w.ampDown * s else w.horizonY - w.ampUp * s
        return x to y
    }

    /**
     * Hijri-day trail segments for orb progress [u] in phase [isNight], scaled by [drawProgress] (0..1).
     * Elapsed night grows across the left valley from Maghrib and stays lit through the daytime arch until next Maghrib.
     */
    fun trails(u: Float, isNight: Boolean, drawProgress: Float = 1f): Trails {
        val d = drawProgress.coerceIn(0f, 1f)
        val p = u.coerceIn(0f, 1f)
        return if (isNight) {
            val end = p * d
            Trails(
                nightActive = if (end > 0f) 0f..end else null,
                nightDashed = if (end < 1f) end..1f else null,
                dayActive = null,
                dayDashed = 0f..1f,
            )
        } else {
            val drawn = (1f + p) * d
            if (drawn <= 1f) {
                Trails(
                    nightActive = if (drawn > 0f) 0f..drawn else null,
                    nightDashed = if (drawn < 1f) drawn..1f else null,
                    dayActive = null,
                    dayDashed = 0f..1f,
                )
            } else {
                val dayEnd = (drawn - 1f).coerceAtMost(1f)
                Trails(
                    nightActive = 0f..1f,
                    nightDashed = null,
                    dayActive = if (dayEnd > 0f) 0f..dayEnd else null,
                    dayDashed = if (dayEnd < 1f) dayEnd..1f else null,
                )
            }
        }
    }

    /** Whether a marker at ([at], [atNight]) has already elapsed in the current Maghrib-to-Maghrib Hijri day. */
    fun isMarkerPassed(at: Float, atNight: Boolean, u: Float, isNight: Boolean): Boolean =
        if (isNight) atNight && at <= u else atNight || at <= u
}

/** Home-screen widget displaying the 24-hour sun & moon wave orbit alongside the five prayer times. */
class OrbitWidget : BaseWidget() {
    companion object {
        private val SIZES = listOf(
            SizeF(100f, 120f) to R.layout.w_orbit_small,
            SizeF(220f, 120f) to R.layout.w_orbit,
        )

        private val CELL = intArrayOf(R.id.cell_subuh, R.id.cell_dzuhur, R.id.cell_ashar, R.id.cell_maghrib, R.id.cell_isya)
        private val NAME = intArrayOf(R.id.name_subuh, R.id.name_dzuhur, R.id.name_ashar, R.id.name_maghrib, R.id.name_isya)
        private val TIME = intArrayOf(R.id.time_subuh, R.id.time_dzuhur, R.id.time_ashar, R.id.time_maghrib, R.id.time_isya)
        private val LABEL = intArrayOf(R.string.subuh, R.string.dzuhur, R.string.ashar, R.string.maghrib, R.string.isya)

        private fun sunrise(c: Context, now: LocalDateTime, s: BaseWidget.State?) =
            Shalat.day(c, now.toLocalDate())?.let { LocalTime.parse(it.getString("terbit")) }
                ?: s?.times?.getOrNull(0)?.plusMinutes(75)
                ?: LocalTime.of(5, 45)

        /** The 2x2 and the 4x2 look with live data, for the debug screenshots. Blocking. */
        internal fun previews(c: Context): List<RemoteViews> {
            val now = LocalDateTime.now()
            val s = state(c)
            return SIZES.map { (_, layout) -> build(c, layout, s, sunrise(c, now, s), now, small = layout == R.layout.w_orbit_small) }
        }

        internal fun update(c: Context, manager: AppWidgetManager, ids: IntArray, lock: Boolean, s: BaseWidget.State?) {
            val now = LocalDateTime.now()
            val sunrise = sunrise(c, now, s)
            val rv = if (Build.VERSION.SDK_INT >= 31) {
                RemoteViews(SIZES.associate { (size, layout) ->
                    size to build(c, layout, s, sunrise, now, small = layout == R.layout.w_orbit_small).also { if (lock) it.clearBackground() }
                })
            } else {
                build(c, R.layout.w_orbit, s, sunrise, now, small = false).also { if (lock) it.clearBackground() }
            }
            manager.updateAppWidget(ids, rv)
        }

        private fun build(c: Context, layout: Int, s: BaseWidget.State?, sunrise: LocalTime, now: LocalDateTime, small: Boolean): RemoteViews {
            val v = RemoteViews(c.packageName, layout)
            v.setPanel(c)
            v.setTextViewText(R.id.location, Shalat.location(c).second)
            v.setOnClickPendingIntent(
                android.R.id.background,
                PendingIntent.getActivity(c, 300, Intent(c, AppActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
            if (s == null) {
                v.setTextViewText(R.id.focus_name, c.getString(R.string.offline))
                v.setTextViewText(R.id.focus_in, c.getString(R.string.tap_retry))
                return v
            }
            val hijriBase = Hijri.effectiveDate(now, s.times[3])
            if (!small) v.setTextViewText(R.id.orbit_hijri, Hijri.format(c, hijriBase))

            val focusTitle = c.getString(LABEL[s.focus])
            val focusTime = BaseWidget.hhmm(s.times[s.focus])
            v.setTextViewText(R.id.focus_name, "$focusTitle · $focusTime")

            val h = s.minutes / 60
            val m = s.minutes % 60
            val left = if (h > 0) c.getString(R.string.countdown_hm, h, m) else c.getString(R.string.countdown_m, m)
            v.setTextViewText(R.id.focus_in, c.getString(if (s.current != null) R.string.time_left else R.string.time_in, left))

            val bmpW = if (small) 420 else 840
            val bmpH = if (small) 190 else 230
            v.setImageViewBitmap(R.id.orbit_chart, renderBitmap(c, s, sunrise, now.toLocalTime(), bmpW, bmpH))

            if (!small) {
                val current = s.current?.first
                s.times.forEachIndexed { i, time ->
                    val isNow = i == current
                    v.setTextViewText(TIME[i], BaseWidget.hhmm(time))
                    v.setInt(CELL[i], "setBackgroundResource", if (isNow) R.drawable.cell_active else R.drawable.cell_idle)
                    val nameColor = if (isNow || i == s.next) R.color.w_accent else R.color.w_muted
                    val timeColor = if (isNow) R.color.w_accent else R.color.w_text
                    if (Build.VERSION.SDK_INT >= 31) {
                        v.setColor(NAME[i], "setTextColor", nameColor)
                        v.setColor(TIME[i], "setTextColor", timeColor)
                    } else {
                        v.setTextColor(NAME[i], c.getColor(nameColor))
                        v.setTextColor(TIME[i], c.getColor(timeColor))
                    }
                }
            }
            return v
        }

        private fun renderBitmap(c: Context, s: BaseWidget.State, sunrise: LocalTime, now: LocalTime, width: Int, height: Int): Bitmap {
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val scale = width / 280f
            val dark = (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val sunColor = if (dark) 0xFFF2D9A6.toInt() else 0xFF9A6F1C.toInt()
            val moonColor = if (dark) 0xFFA9C3F0.toInt() else 0xFF3F608F.toInt()
            val lineBase = c.getColor(R.color.w_text)
            val muted = c.getColor(R.color.w_muted)

            val sr = sunrise.toSecondOfDay()
            val mg = s.times.getOrNull(3)?.toSecondOfDay() ?: (sr + 12 * 3600)
            val daySec = (mg - sr).coerceAtLeast(1)
            val w = OrbitMath.wave(14f * scale, 16f * scale, width - 14f * scale, height - 16f * scale, daySec)

            fun appendWave(path: Path, from: Float, to: Float, night: Boolean, move: Boolean) {
                if (move) {
                    val (x0, y0) = OrbitMath.point(w, from, night)
                    path.moveTo(x0, y0)
                }
                val n = ((to - from) * 72).toInt().coerceAtLeast(1)
                for (i in 1..n) {
                    val (x, y) = OrbitMath.point(w, from + (to - from) * i / n, night)
                    path.lineTo(x, y)
                }
            }
            fun wavePath(from: Float, to: Float, night: Boolean) = Path().also { appendWave(it, from, to, night, move = true) }

            // Horizon line separating the daytime crest (right) from the nighttime valley (left).
            val horizonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (lineBase and 0x00FFFFFF) or 0x1F000000
                strokeWidth = 1f * scale
            }
            canvas.drawLine(0f, w.horizonY, width.toFloat(), w.horizonY, horizonPaint)

            val dashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.4f * scale
                color = (lineBase and 0x00FFFFFF) or 0x40000000
                pathEffect = DashPathEffect(floatArrayOf(2.5f * scale, 4.5f * scale), 0f)
            }
            val (u, isNight) = OrbitMath.stateAt(now.toSecondOfDay(), sr, mg)
            val orbColor = if (isNight) moonColor else sunColor
            val sunAlpha = (sunColor and 0x00FFFFFF) or 0xE6000000.toInt()
            val moonAlpha = (moonColor and 0x00FFFFFF) or 0xE6000000.toInt()
            val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.8f * scale
                strokeCap = Paint.Cap.ROUND
                shader = LinearGradient(
                    0f, w.horizonY - w.ampUp * 0.45f,
                    0f, w.horizonY + w.ampDown * 0.45f,
                    sunAlpha, moonAlpha,
                    Shader.TileMode.CLAMP,
                )
            }
            val trails = OrbitMath.trails(u, isNight)
            trails.dayDashed?.let { canvas.drawPath(wavePath(it.start, it.endInclusive, night = false), dashedPaint) }
            trails.nightDashed?.let { canvas.drawPath(wavePath(it.start, it.endInclusive, night = true), dashedPaint) }
            val activePath = Path()
            trails.nightActive?.let { appendWave(activePath, it.start, it.endInclusive, night = true, move = true) }
            trails.dayActive?.let { appendWave(activePath, it.start, it.endInclusive, night = false, move = trails.nightActive == null) }
            if (!activePath.isEmpty) canvas.drawPath(activePath, activePaint)

            // Prayer dots: Maghrib anchors left (start) & right (end), Terbit sits at the center horizon crossing.
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val focusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f * scale
                color = orbColor
            }
            val markers = s.times.mapIndexed { i, t -> t to i } + (sunrise to -1)
            markers.forEach { (time, prayer) ->
                val (at, atNight) = OrbitMath.stateAt(time.toSecondOfDay(), sr, mg)
                val (px, py) = OrbitMath.point(w, at, atNight)
                val passed = OrbitMath.isMarkerPassed(at, atNight, u, isNight)
                when {
                    prayer == 3 -> {
                        dotPaint.color = muted
                        canvas.drawCircle(px, py, 2.5f * scale, dotPaint)
                        val (rx, ry) = OrbitMath.point(w, 1f, night = false)
                        if (prayer == s.focus) {
                            canvas.drawCircle(rx, ry, 3.2f * scale, focusPaint)
                        } else {
                            dotPaint.color = (muted and 0x00FFFFFF) or 0x73000000
                            canvas.drawCircle(rx, ry, 2.5f * scale, dotPaint)
                        }
                    }
                    prayer == s.focus -> canvas.drawCircle(px, py, 3.2f * scale, focusPaint)
                    prayer < 0 -> {
                        dotPaint.color = if (!isNight) muted else ((muted and 0x00FFFFFF) or 0x73000000)
                        canvas.drawCircle(px, py, 2f * scale, dotPaint)
                    }
                    else -> {
                        dotPaint.color = if (passed) muted else ((muted and 0x00FFFFFF) or 0x73000000)
                        canvas.drawCircle(px, py, 2.5f * scale, dotPaint)
                    }
                }
            }

            // Sun (with rays) or Moon orb
            val (ox, oy) = OrbitMath.point(w, u, isNight)
            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (orbColor and 0x00FFFFFF) or 0x26000000
            }
            canvas.drawCircle(ox, oy, 13f * scale, haloPaint)
            if (!isNight) {
                val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = (sunColor and 0x00FFFFFF) or 0xE6000000.toInt()
                    strokeWidth = 1.4f * scale
                    strokeCap = Paint.Cap.ROUND
                }
                val rayIn = 7f * scale
                val rayOut = 9.5f * scale
                for (i in 0 until 8) {
                    val a = i * (Math.PI / 4.0)
                    val cx = cos(a).toFloat()
                    val cy = sin(a).toFloat()
                    canvas.drawLine(ox + rayIn * cx, oy + rayIn * cy, ox + rayOut * cx, oy + rayOut * cy, rayPaint)
                }
                dotPaint.color = sunColor
                canvas.drawCircle(ox, oy, 4.8f * scale, dotPaint)
            } else {
                dotPaint.color = moonColor
                canvas.drawCircle(ox, oy, 6f * scale, dotPaint)
            }
            return bmp
        }
    }
}
