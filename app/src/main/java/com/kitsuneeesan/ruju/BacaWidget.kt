package com.kitsuneeesan.ruju

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import kotlin.concurrent.thread

/**
 * Home-screen widget showing the user's Quran reading target: title, range, progress bar, surah count,
 * days left, and the next surah to read. Tapping it opens the app. The widget refreshes every 30 min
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

        /** The widget's looks by size: 2x1, 3x1/4x1, 2x2, 4x2 and 4x3 or more; each its own layout, not the same one squeezed. */
        private enum class Kind(val layout: Int, val width: Float, val height: Float) {
            TINY(R.layout.w_baca_tiny, 0f, 0f),
            ROW(R.layout.w_baca_row, 220f, 60f),
            SMALL(R.layout.w_baca_small, 100f, 130f),
            CARD(R.layout.w_baca, 230f, 120f),
            LARGE(R.layout.w_baca_large, 230f, 220f),
        }

        /** The layout for a widget of [widthDp] x [heightDp] (before Android 12, which can't offer several at once). */
        private fun kindFor(widthDp: Int, heightDp: Int) = Kind.entries.filter { widthDp >= it.width && heightDp >= it.height }
            .maxByOrNull { it.width * it.height + it.ordinal } ?: Kind.TINY

        private fun views(c: Context, widthDp: Int, heightDp: Int, target: BacaTarget?, surahs: List<SurahInfo>): RemoteViews {
            if (Build.VERSION.SDK_INT < 31) return layout(c, kindFor(widthDp, heightDp), target, surahs)
            return RemoteViews(Kind.entries.associate { SizeF(it.width, it.height) to layout(c, it, target, surahs) })
        }

        /** Every look for [target], smallest first, for the debug screenshots. Blocking. */
        internal fun previews(c: Context, target: BacaTarget) = Surahs.all(c).let { s -> Kind.entries.map { layout(c, it, target, s) } }

        private fun layout(c: Context, kind: Kind, target: BacaTarget?, surahs: List<SurahInfo>): RemoteViews {
            val v = RemoteViews(c.packageName, kind.layout)
            v.setPanel(c)
            v.setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(
                c, 200, Intent(c, AppActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))

            // Only what this layout has: a missing view would break the whole widget.
            val has = when (kind) {
                Kind.TINY -> setOf(R.id.baca_percent, R.id.baca_range, R.id.baca_days_left)
                Kind.ROW -> setOf(R.id.baca_percent, R.id.baca_range, R.id.baca_count, R.id.baca_progress)
                Kind.SMALL -> setOf(R.id.baca_label, R.id.baca_percent, R.id.baca_range, R.id.baca_progress, R.id.baca_days_left)
                Kind.CARD -> setOf(R.id.baca_label, R.id.baca_range, R.id.baca_progress, R.id.baca_count, R.id.baca_pace, R.id.baca_next, R.id.baca_days_left)
                Kind.LARGE -> setOf(R.id.baca_label, R.id.baca_percent, R.id.baca_range, R.id.baca_progress, R.id.baca_next, R.id.baca_days_left,
                    R.id.baca_stat_done, R.id.baca_stat_pace, R.id.baca_stat_left, R.id.baca_stat_done_l, R.id.baca_stat_pace_l, R.id.baca_stat_left_l)
            }
            fun text(id: Int, value: String) { if (id in has) v.setTextViewText(id, value) }
            fun progress(permille: Int) {
                if (R.id.baca_progress !in has) return
                v.setProgressBar(R.id.baca_progress, 1000, permille, false)
                if (Build.VERSION.SDK_INT >= 31) v.setColorStateList(R.id.baca_progress, "setProgressTintList", ColorStateList.valueOf(c.getColor(R.color.w_accent)))
            }
            text(R.id.baca_label, c.getString(R.string.baca_title))
            text(R.id.baca_stat_done_l, c.getString(R.string.baca_stat_read))
            text(R.id.baca_stat_pace_l, c.getString(R.string.baca_stat_pace))
            text(R.id.baca_stat_left_l, c.getString(R.string.baca_stat_left))

            if (target == null) {
                text(R.id.baca_range, c.getString(R.string.baca_widget_no_target))
                for (id in listOf(R.id.baca_percent, R.id.baca_days_left, R.id.baca_count, R.id.baca_pace, R.id.baca_next, R.id.baca_stat_done, R.id.baca_stat_pace, R.id.baca_stat_left)) text(id, "")
                progress(0)
                return v
            }
            val name = { n: Int -> surahs.firstOrNull { it.n == n }?.latin ?: "" }
            val percent = (target.progress() * 100).toInt()
            text(R.id.baca_percent, "$percent%")
            text(R.id.baca_range, when {
                target.finished -> c.getString(R.string.baca_finished)
                target.type == BacaType.KHATAM -> c.getString(R.string.baca_type_khatam)
                else -> "${name(target.fromSurah)} → ${name(target.toSurah)}"
            })
            text(R.id.baca_days_left, if (target.finished) "" else c.getString(R.string.baca_days_left, target.daysLeft))
            text(R.id.baca_count, c.getString(R.string.baca_progress, target.doneSurahs, target.totalSurahs))
            text(R.id.baca_pace, if (target.finished) "" else c.getString(R.string.baca_pace_short, target.surahsPerDay()))
            text(R.id.baca_stat_done, "${target.doneSurahs}/${target.totalSurahs}")
            text(R.id.baca_stat_pace, if (target.finished) "–" else "%.1f".format(target.surahsPerDay()))
            text(R.id.baca_stat_left, if (target.finished) "–" else "${target.daysLeft}")
            progress((target.progress() * 1000).toInt())
            val next = surahs.firstOrNull { it.n == target.lastDone + 1 && it.n <= target.toSurah }
            text(R.id.baca_next, if (next != null && !target.finished) c.getString(R.string.baca_next_up, "${next.n}. ${next.latin}") else "")
            return v
        }
    }
}
