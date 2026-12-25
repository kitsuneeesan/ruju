package com.kitsuneeesan.ruju

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.concurrent.thread
import kotlin.math.cos
import kotlin.math.sin

/**
 * Home-screen widget showing the user's Quran reading target: how much is read, whether that is on schedule, and where
 * to go on. Each size draws the progress its own way ([Chart]). Tapping it opens the target; its button, the next verse. The widget refreshes every 30 min
 * (Android's minimum) and whenever the app updates the target.
 */
class BacaWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refresh(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        refresh(context)
    }

    companion object {
        /** Called from [BacaQuran.save] / [BacaQuran.clear] so the widget reacts immediately. */
        fun refresh(c: Context) {
            val pending = AppWidgetManager.getInstance(c)
                .getAppWidgetIds(ComponentName(c, BacaWidget::class.java))
            if (pending.isEmpty()) return
            val manager = AppWidgetManager.getInstance(c)
            val t = BacaQuran.load(c)
            val surahs = Surahs.all(c)
            for (id in pending) {
                val options = manager.getAppWidgetOptions(id)
                val widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300)
                val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 120)
                manager.updateAppWidget(id, views(c, widthDp, heightDp, t, surahs))
            }
        }

        /**
         * Calls [refresh] on a background thread — safe to call from any context (e.g. from [BacaQuran]
         * after saving) without blocking the caller.
         */
        fun refreshAsync(c: Context) = thread { refresh(c) }

        /** The widget's looks by size: 2x1, 3x1/4x1, 2x2, 3x2, 4x2 and 3x3/4x3 or more; each its own layout, not the same one squeezed. */
        private enum class Kind(val layout: Int, val width: Float, val height: Float, val chart: Chart) {
            TINY(R.layout.w_baca_tiny, 0f, 0f, Chart.RING),
            ROW(R.layout.w_baca_row, 220f, 60f, Chart.BAR),
            SMALL(R.layout.w_baca_small, 100f, 155f, Chart.RING),
            WIDE(R.layout.w_baca_wide, 220f, 160f, Chart.RING),
            CARD(R.layout.w_baca, 270f, 158f, Chart.RING),
            LARGE(R.layout.w_baca_large, 240f, 268f, Chart.HALF),
        }

        /** The layout for a widget of [widthDp] x [heightDp] (before Android 12, which can't offer several at once). */
        private fun kindFor(widthDp: Int, heightDp: Int) = Kind.entries.filter { widthDp >= it.width && heightDp >= it.height }
            .maxByOrNull { it.width * it.height + it.ordinal } ?: Kind.TINY

        private fun views(c: Context, widthDp: Int, heightDp: Int, target: BacaTarget?, surahs: List<SurahInfo>): RemoteViews {
            if (Build.VERSION.SDK_INT < 31) return layout(c, kindFor(widthDp, heightDp), target, surahs)
            return RemoteViews(Kind.entries.associate { SizeF(it.width, it.height) to layout(c, it, target, surahs) })
        }

        /** Every look for [target], smallest first, for the debug screenshots. Blocking. */
        internal fun previews(c: Context, target: BacaTarget?) = Surahs.all(c).let { s -> Kind.entries.map { layout(c, it, target, s) } }

        private fun open(c: Context, code: Int, extras: Intent.() -> Unit) = PendingIntent.getActivity(
            c, code, Intent(c, AppActivity::class.java).apply(extras), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        private fun layout(c: Context, kind: Kind, target: BacaTarget?, surahs: List<SurahInfo>): RemoteViews {
            val v = RemoteViews(c.packageName, kind.layout)
            v.setPanel(c)
            val toTarget = open(c, 200) { putExtra("baca", true) }
            v.setOnClickPendingIntent(android.R.id.background, toTarget)
            val roomy = kind == Kind.WIDE || kind == Kind.CARD || kind == Kind.LARGE

            // White shapes; the layout tints them, so they follow the launcher's light or dark mode.
            val done = target?.progress() ?: 0f
            v.setImageViewBitmap(R.id.baca_track, kind.chart.track())
            v.setImageViewBitmap(R.id.baca_fill, kind.chart.fill(done))
            if (target == null) {
                v.setTextViewText(R.id.baca_title, c.getString(when (kind) {
                    Kind.ROW -> R.string.baca_widget_no_target
                    Kind.TINY -> R.string.baca_set
                    else -> R.string.baca_tile_none
                }))
                if (roomy) {
                    v.setViewVisibility(R.id.baca_details, View.GONE)
                    v.setTextViewText(R.id.baca_continue, c.getString(R.string.baca_set))
                    v.setOnClickPendingIntent(R.id.baca_go, toTarget)
                }
                return v
            }

            val name = { n: Int -> surahs.firstOrNull { it.n == n }?.latin ?: "" }
            val range = when {
                target.type == BacaType.KHATAM -> c.getString(R.string.baca_type_khatam)
                target.fromSurah == target.toSurah -> name(target.fromSurah)
                else -> "${name(target.fromSurah)} → ${name(target.toSurah)}"
            }
            val finished = c.getString(R.string.baca_finished)
            val daysLeft = c.getString(R.string.baca_days_left, target.daysLeft)
            val next = target.lastDone + 1 to target.ayah + 1
            v.setTextViewText(R.id.baca_percent, "${(done * 100).toInt()}%")
            v.setTextViewText(R.id.baca_title, when {
                kind == Kind.TINY || kind == Kind.SMALL -> if (target.finished) finished else "${name(next.first)} · ${next.second}"
                else -> range
            })
            val surahCount = c.getString(R.string.baca_progress, target.doneSurahs, target.totalSurahs)
            when (kind) {
                Kind.ROW -> v.setTextViewText(R.id.baca_sub, if (target.finished) finished else "$surahCount · $daysLeft")
                Kind.TINY, Kind.SMALL -> v.setTextViewText(R.id.baca_days_left, if (target.finished) range else daysLeft)
                else -> Unit
            }
            if (kind != Kind.TINY && kind != Kind.ROW) v.setTextViewText(R.id.baca_verses,
                if (kind == Kind.LARGE) c.getString(R.string.baca_verses, target.doneVerses, target.totalVerses) else "${target.doneVerses} / ${target.totalVerses}")
            if (!roomy) return v

            val ahead = target.versesAhead
            v.setTextViewText(R.id.baca_status, when {
                target.finished -> finished
                ahead > 0 -> c.getString(R.string.baca_ahead, ahead)
                ahead < 0 -> c.getString(R.string.baca_behind, -ahead)
                else -> c.getString(R.string.baca_on_track)
            })
            if (!target.finished) v.setImageViewBitmap(R.id.baca_mark, kind.chart.mark(target.timeProgress()))
            if (kind == Kind.LARGE) {
                v.setTextViewText(R.id.baca_stat_done, "${target.doneSurahs}/${target.totalSurahs}")
                v.setTextViewText(R.id.baca_stat_pace, if (target.finished) "–" else "${target.versesPerDay}")
                v.setTextViewText(R.id.baca_stat_left, if (target.finished) "–" else "${target.daysLeft}")
            } else {
                val locale = c.resources.configuration.locales[0]
                val day = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMM"), locale).format(LocalDate.ofEpochDay(target.deadlineDay))
                // The 3x2 has no room for labels beside the values, so its lines say it themselves.
                val wide = kind == Kind.WIDE
                v.setTextViewText(R.id.baca_last, target.lastRead?.let { (s, a) -> "${name(s)} · $a".let { if (wide) c.getString(R.string.baca_last_short, it) else it } }
                    ?: c.getString(R.string.baca_not_started))
                v.setTextViewText(R.id.baca_pace, if (target.finished) (if (wide) "" else "–")
                    else c.getString(if (wide) R.string.baca_verses_each_day else R.string.baca_verses_day, target.versesPerDay))
                v.setTextViewText(R.id.baca_deadline, if (target.finished) (if (wide) "" else day) else "$day · $daysLeft")
            }
            val go = c.getString(if (target.finished) R.string.baca_new else if (target.lastRead == null) R.string.baca_open else R.string.baca_continue)
            v.setTextViewText(R.id.baca_continue, when {
                target.finished -> go
                target.lastRead == null -> if (kind == Kind.CARD) go else "$go · ${name(next.first)}"
                kind != Kind.CARD -> "$go · " + c.getString(R.string.baca_verse, name(next.first), next.second)
                else -> "$go · ${name(next.first)} ${next.second}"
            })
            v.setOnClickPendingIntent(R.id.baca_go, if (target.finished) toTarget
                else open(c, 201) { putExtra("surah", next.first).putExtra("ayah", next.second) })
            return v
        }

        /** How a size draws its progress, as white shapes [w] x [h] px: a ring, a half circle or a bar cut into dashes. */
        private enum class Chart(val w: Int, val h: Int, val stroke: Float) {
            RING(300, 300, 22f), HALF(624, 348, 30f), BAR(882, 21, 21f);

            private fun draw(block: (Canvas, Paint) -> Unit): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                block(Canvas(it), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND })
            }

            // The arcs leave room for the glow around the head, 1.2 strokes wide.
            private val start get() = if (this == RING) -90f else 180f
            private val sweep get() = if (this == RING) 360f else 180f
            private val cx get() = w / 2f
            private val cy get() = if (this == RING) h / 2f else h - stroke * 1.2f
            private val r get() = w / 2f - stroke * 1.2f
            private val oval get() = RectF(cx - r, cy - r, cx + r, cy + r)
            private fun head(at: Float) = Math.toRadians((start + sweep * at).toDouble()).let { cx + r * cos(it).toFloat() to cy + r * sin(it).toFloat() }

            private fun dashes(canvas: Canvas, paint: Paint, upTo: Float) {
                val n = 30
                val gap = 8f
                val each = (w + gap) / n
                canvas.clipRect(0f, 0f, w * upTo, h.toFloat())
                paint.style = Paint.Style.FILL
                for (i in 0 until n) canvas.drawRoundRect(i * each, 0f, i * each + each - gap, h.toFloat(), 7f, 7f, paint)
            }

            fun track() = draw { canvas, paint -> if (this == BAR) dashes(canvas, paint, 1f) else canvas.drawArc(oval, start, sweep, false, paint) }

            /** The part read, brightening towards a glowing head. */
            fun fill(done: Float) = draw { canvas, paint ->
                if (done <= 0f) return@draw
                if (this == BAR) return@draw dashes(canvas, paint, done.coerceAtLeast(.01f))
                if (done < 1f) paint.shader = SweepGradient(cx, cy, intArrayOf(0x59FFFFFF, 0x59FFFFFF, Color.WHITE, Color.WHITE), floatArrayOf(0f, .04f, .04f + sweep / 360f * done * .92f, 1f))
                    .apply { setLocalMatrix(Matrix().apply { setRotate(start - 14f, cx, cy) }) }
                canvas.drawArc(oval, start, sweep * done, false, paint)
                if (done == 1f) return@draw
                paint.shader = null
                paint.style = Paint.Style.FILL
                val (x, y) = head(done)
                canvas.drawCircle(x, y, stroke * 1.15f, paint.apply { alpha = 70 })
                canvas.drawCircle(x, y, stroke * .62f, paint.apply { alpha = 255 })
            }

            /** A dot where an even pace would be by now. */
            fun mark(at: Float) = draw { canvas, paint ->
                val (x, y) = head(at)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(x, y, stroke * .24f, paint)
            }
        }
    }
}
