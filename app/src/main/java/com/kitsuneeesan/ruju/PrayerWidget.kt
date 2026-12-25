package com.kitsuneeesan.ruju

import android.animation.ArgbEvaluator
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.concurrent.thread
import kotlin.math.cos
import kotlin.math.sin

// One provider per starting size; all responsive (resizing swaps the layout) and all follow the
// phone's light/dark theme via values-night. Class names are kept from earlier versions so widgets
// already on the home screen survive updates.
class PrayerWidget : BaseWidget()  // 4x2 card; also receives the tick/tap/app-updated broadcasts
class GlassRow : BaseWidget()      // 4x1 schedule
class WidgetNext : BaseWidget()    // 2x2 next prayer
class PrayerLockWidget : BaseWidget() // 2x1 next prayer for Samsung's lock screen (see prayer_lock_info.xml)

/** Whether widget [id] was placed on the lock screen rather than the home screen. */
internal fun AppWidgetManager.isOnLockScreen(id: Int) =
    getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY, -1) ==
        AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD

/** Samsung's One UI Home, which blurs under a see-through widget panel and gives widgets its own shape. */
internal val ONE_UI = Build.MANUFACTURER.equals("samsung", ignoreCase = true)

/**
 * Colour the widget's panel at the chosen opacity: every layout's root is `@android:id/background`.
 * One UI: a plain colour. While it's see-through (alpha 1..254) and the provider declares Samsung's
 * widgetStyle="colorful" + a widgetSize, One UI Home (7+) blurs the wallpaper under it, like its own widgets, and
 * clips it to its own shape: a 1-row widget with a widgetSize is always a pill (half its height).
 * Other launchers neither blur nor (mostly) round it, so the panel brings its own rounded corners (panel_*.xml).
 * Both are resources, so the launcher resolves them for the current light/dark theme.
 */
internal fun RemoteViews.setPanel(c: Context) {
    val level = BaseWidget.panelLevel(c)
    when {
        !ONE_UI -> setInt(android.R.id.background, "setBackgroundResource", BaseWidget.PANEL_SHAPES[level])
        Build.VERSION.SDK_INT >= 31 -> setColor(android.R.id.background, "setBackgroundColor", BaseWidget.PANELS[level])
        else -> setInt(android.R.id.background, "setBackgroundColor", c.getColor(BaseWidget.PANELS[level]))
    }
}

/** No panel (and so no blur): the content sits straight on the wallpaper. */
internal fun RemoteViews.clearBackground() = setInt(android.R.id.background, "setBackgroundColor", Color.TRANSPARENT)

abstract class BaseWidget : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            TAP -> refresh(context, true)
            TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED -> refresh(context, false)
        }
    }

    // Periodic (30 min): also follow the phone's location; fails quietly without background location access.
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context, true)

    override fun onDisabled(context: Context) = refresh(context, false)

    private fun refresh(context: Context, locate: Boolean) {
        val pending = goAsync()
        thread {
            try {
                // Render first so a tap shows something immediately; location lookup can take seconds.
                render(context)
                if (locate && Shalat.isAuto(context)) {
                    val before = Shalat.location(context)
                    runCatching { Shalat.autoLocate(context) }
                    if (Shalat.location(context) != before) {
                        render(context)
                        Adhan.scheduleNext(context)
                        Reminder.scheduleNext(context)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    /**
     * [current] = prayer running now and when it ends (null between sunrise and Dhuhr).
     * The widgets feature [focus]: the running prayer, or the next one when none is running.
     * [minutes] = time left until it ends (running) or starts (next).
     * [progress] = how much of the running prayer's window has passed, or of the wait for the next one.
     */
    internal class State(
        val times: List<LocalTime>, val next: Int, val current: Pair<Int, LocalTime>?,
        val minutes: Int, val progress: Float,
        /** Ramadan only: (imsak?, when) to count down to, see Hijri.fasting. */
        val fast: Pair<Boolean, LocalDateTime>? = null,
    ) {
        val focus get() = current?.first ?: next
    }

    companion object {
        private const val TICK = "com.kitsuneeesan.ruju.TICK"
        private const val TAP = "com.kitsuneeesan.ruju.REFRESH"

        /** Provider -> layout to use where sized layouts aren't supported (< Android 12). */
        private val TYPES = listOf(
            PrayerWidget::class.java to R.layout.w_card,
            GlassRow::class.java to R.layout.w_row,
            WidgetNext::class.java to R.layout.w_small,
            PrayerLockWidget::class.java to R.layout.w_lock,
            OrbitWidget::class.java to R.layout.w_orbit,
        )

        /**
         * Minimum size (dp) for each layout. The launcher uses the closest one that fits.
         * On One UI Home (colorful widgets get their real size) 2/3/4 columns are ~156/245/334dp wide and
         * 1/2/3 rows ~72/182/292dp tall.
         */
        private val SIZES = listOf(
            SizeF(0f, 0f) to R.layout.w_tiny,        // 2x1
            SizeF(220f, 60f) to R.layout.w_row,      // 3x1, 4x1
            SizeF(100f, 150f) to R.layout.w_small,   // 2x2
            SizeF(100f, 250f) to R.layout.w_tall,    // 2x3+
            SizeF(230f, 150f) to R.layout.w_clock,   // 3x2
            SizeF(300f, 150f) to R.layout.w_card,    // 4x2+
        )

        private val CELL = intArrayOf(R.id.cell_subuh, R.id.cell_dzuhur, R.id.cell_ashar, R.id.cell_maghrib, R.id.cell_isya)
        private val NAME = intArrayOf(R.id.name_subuh, R.id.name_dzuhur, R.id.name_ashar, R.id.name_maghrib, R.id.name_isya)
        private val TIME = intArrayOf(R.id.time_subuh, R.id.time_dzuhur, R.id.time_ashar, R.id.time_maghrib, R.id.time_isya)
        private val BAR = intArrayOf(R.id.bar_subuh, R.id.bar_dzuhur, R.id.bar_ashar, R.id.bar_maghrib, R.id.bar_isya)
        private val LABEL = intArrayOf(R.string.subuh, R.string.dzuhur, R.string.ashar, R.string.maghrib, R.string.isya)
        private val ICON = intArrayOf(R.drawable.ic_subuh, R.drawable.ic_dzuhur, R.drawable.ic_ashar, R.drawable.ic_maghrib, R.drawable.ic_isya)
        private val MARK = intArrayOf(R.id.mark_subuh, R.id.mark_dzuhur, R.id.mark_ashar, R.id.mark_maghrib, R.id.mark_isya)

        /** The 3x2 clock: its dial's size (clock_face.xml), a prayer marker's size, and how far out markers sit (dp). */
        private const val DIAL = 136f
        private const val MARK_SIZE = 18f
        private const val MARK_RADIUS = 44f

        /**
         * The panel colour per opacity level, chosen in Settings like One UI's (see setPanel); the last is solid, so
         * no blur. Lock-screen copies have no panel.
         */
        val PANELS = intArrayOf(R.color.w_panel_1, R.color.w_panel_2, R.color.w_panel_3, R.color.w_solid)
        /** The same levels as rounded panels, for launchers other than One UI. */
        val PANEL_SHAPES = intArrayOf(R.drawable.panel_1, R.drawable.panel_2, R.drawable.panel_3, R.drawable.panel_solid)

        /** Until one is picked: see-through on One UI (it blurs behind), solid elsewhere (see-through there only looks hazy). */
        fun panelLevel(c: Context) = Shalat.prefs(c).getInt("opacity", if (ONE_UI) 1 else PANELS.lastIndex).coerceIn(PANELS.indices)

        /** The panel colour at the chosen opacity, for the previews in Settings. */
        fun panel(c: Context) = PANELS[panelLevel(c)]

        fun setPanelLevel(c: Context, level: Int) = Shalat.prefs(c).edit().putInt("opacity", level).apply()

        internal fun hhmm(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)

        internal fun state(c: Context): State? {
            val now = LocalDateTime.now()
            val date = now.toLocalDate()
            val day = Shalat.day(c, date) ?: return null
            val tomorrow = Shalat.day(c, date.plusDays(1))
            val times = Shalat.times(day)
            val tomorrowSubuh = tomorrow?.let { Shalat.times(it)[0] } ?: times[0]
            val offset = Hijri.offset(c)
            val fast = Hijri.fasting(
                now, Shalat.imsak(day), times[3], tomorrow?.let(Shalat::imsak) ?: Shalat.imsak(day),
                Hijri.isRamadan(date, offset), Hijri.isRamadan(date.plusDays(1), offset),
            )
            val time = now.toLocalTime()
            val (next, toNext) = Shalat.next(times, tomorrowSubuh, time)
            val current = Shalat.current(times, LocalTime.parse(day.getString("terbit")), tomorrowSubuh, time)
            return if (current != null) {
                val (i, end) = current
                State(times, next, current, Shalat.minutesUntil(time, end), Shalat.elapsed(times[i], end, time), fast)
            } else {
                State(times, next, null, toNext, Shalat.progress(times, next, toNext), fast)
            }
        }

        private fun views(c: Context, layout: Int, s: State?): RemoteViews {
            val v = RemoteViews(c.packageName, layout)
            v.setPanel(c)
            v.setTextViewText(R.id.location, Shalat.location(c).second)
            // Tap = refresh in place (re-detects location too); settings live behind the widget's reconfigure.
            v.setOnClickPendingIntent(
                android.R.id.background,
                PendingIntent.getBroadcast(c, 1, Intent(c, PrayerWidget::class.java).setAction(TAP), PendingIntent.FLAG_IMMUTABLE),
            )
            if (s == null) {
                v.setTextViewText(R.id.focus_name, c.getString(R.string.offline))
                v.setTextViewText(R.id.focus_in, c.getString(R.string.tap_retry))
                return v
            }
            // Running prayer: highlighted pill + a bar that turns red as its time runs out. Upcoming: accent name.
            val bar = (s.progress * 1000).toInt()
            val barColor = barColor(c, s)
            val current = s.current?.first
            s.times.forEachIndexed { i, time ->
                val now = i == current
                v.setTextViewText(TIME[i], hhmm(time))
                v.setInt(CELL[i], "setBackgroundResource", if (now) R.drawable.cell_active else R.drawable.cell_idle)
                textColor(c, v, NAME[i], if (now || i == s.next) R.color.w_accent else R.color.w_muted)
                textColor(c, v, TIME[i], if (now) R.color.w_accent else R.color.w_text)
                v.setViewVisibility(BAR[i], if (now) View.VISIBLE else View.GONE)
                if (now) {
                    v.setProgressBar(BAR[i], 1000, bar, false)
                    tint(v, BAR[i], barColor)
                }
            }
            // 3x2 clock: each prayer's marker sits on the dial at its hour (12-hour, like the hands); the one in focus
            // is highlighted. Placing views by margin needs Android 12; older ones show just the clock.
            if (Build.VERSION.SDK_INT >= 31) s.times.forEachIndexed { i, time ->
                val a = Math.toRadians((time.hour % 12 + time.minute / 60.0) * 30)
                val dp = TypedValue.COMPLEX_UNIT_DIP
                v.setViewLayoutMargin(MARK[i], RemoteViews.MARGIN_LEFT, (DIAL / 2 + MARK_RADIUS * sin(a) - MARK_SIZE / 2).toFloat(), dp)
                v.setViewLayoutMargin(MARK[i], RemoteViews.MARGIN_TOP, (DIAL / 2 - MARK_RADIUS * cos(a) - MARK_SIZE / 2).toFloat(), dp)
                v.setColor(MARK[i], "setColorFilter", if (i == s.focus) R.color.w_accent else R.color.w_icon)
                v.setInt(MARK[i], "setBackgroundResource", if (i == s.focus) R.drawable.badge_glass else 0)
                v.setViewVisibility(MARK[i], View.VISIBLE)
            }
            s.fast?.let { (imsak, at) ->
                val mins = Shalat.minutesUntil(LocalTime.now(), at.toLocalTime())
                val left = if (mins >= 60) c.getString(R.string.countdown_hm, mins / 60, mins % 60) else c.getString(R.string.countdown_m, mins)
                v.setTextViewText(R.id.ramadan_line, c.getString(if (imsak) R.string.ramadan_imsak else R.string.ramadan_iftar, hhmm(at.toLocalTime()), left))
                v.setViewVisibility(R.id.ramadan_line, View.VISIBLE)
            }
            v.setTextViewText(R.id.focus_label, c.getString(if (s.current != null) R.string.now else R.string.next))
            v.setTextViewText(R.id.focus_name, c.getString(LABEL[s.focus]))
            v.setTextViewText(R.id.focus_time, hhmm(s.times[s.focus]))
            val h = s.minutes / 60
            val m = s.minutes % 60
            val left = if (h > 0) c.getString(R.string.countdown_hm, h, m) else c.getString(R.string.countdown_m, m)
            v.setTextViewText(R.id.focus_in, c.getString(if (s.current != null) R.string.time_left else R.string.time_in, left))
            v.setImageViewResource(R.id.focus_icon, ICON[s.focus])
            v.setProgressBar(R.id.progress, 1000, bar, false)
            tint(v, R.id.progress, barColor)
            return v
        }

        /**
         * Accent for the first half of the current prayer's window, then fading to amber and red near
         * its end. Computed for the theme active at render time; re-rendered every minute.
         */
        private fun barColor(c: Context, s: State): Int {
            val accent = c.getColor(R.color.w_accent)
            if (s.current == null) return accent
            val warn = c.getColor(R.color.w_warn)
            val p = s.progress
            val mix = ArgbEvaluator()
            return when {
                p < 0.5f -> accent
                p < 0.8f -> mix.evaluate((p - 0.5f) / 0.3f, accent, warn) as Int
                else -> mix.evaluate((p - 0.8f) / 0.2f, warn, c.getColor(R.color.w_late)) as Int
            }
        }

        private fun tint(v: RemoteViews, id: Int, color: Int) {
            if (Build.VERSION.SDK_INT >= 31) v.setColorStateList(id, "setProgressTintList", ColorStateList.valueOf(color))
        }

        /** By resource id where possible, so the launcher resolves it for the current light/dark theme. */
        private fun textColor(c: Context, v: RemoteViews, id: Int, color: Int) =
            if (Build.VERSION.SDK_INT >= 31) v.setColor(id, "setTextColor", color) else v.setTextColor(id, c.getColor(color))

        /** Every size layout with live data, for the debug preview screen. Blocking. */
        internal fun previews(c: Context): List<Pair<SizeF, RemoteViews>> {
            val s = state(c)
            return SIZES.map { (size, layout) -> size to views(c, layout, s) }
        }

        /** The 4x1 row with the current prayer's window forced to [progress], to check the bar colours. */
        internal fun rowAt(c: Context, progress: Float): RemoteViews =
            views(c, R.layout.w_row, state(c)?.let { State(it.times, it.next, it.current, it.minutes, progress, it.fast) })

        /** Blocking (may hit the network); call off the main thread. */
        fun render(c: Context) {
            val manager = AppWidgetManager.getInstance(c)
            val targets = TYPES.map { (cls, fallback) -> Triple(cls, manager.getAppWidgetIds(ComponentName(c, cls)), fallback) }
                .filter { it.second.isNotEmpty() }
            val am = c.getSystemService(AlarmManager::class.java)
            if (targets.isEmpty()) return am.cancel(tickIntent(c))
            val s = state(c)
            targets.forEach { (cls, ids, fallback) ->
                // Lock-screen copies drop the glass panel and sit straight on the wallpaper.
                // Samsung's lock-screen slot has one fixed size and its own short layout.
                if (cls == PrayerLockWidget::class.java) {
                    return@forEach manager.updateAppWidget(ids, views(c, R.layout.w_lock, s).also { it.clearBackground() })
                }
                ids.groupBy { manager.isOnLockScreen(it) }.forEach { (lock, group) ->
                    if (cls == OrbitWidget::class.java) {
                        OrbitWidget.update(c, manager, group.toIntArray(), lock, s)
                    } else {
                        fun build(layout: Int) = views(c, layout, s).also { if (lock) it.clearBackground() }
                        val rv = if (Build.VERSION.SDK_INT >= 31) RemoteViews(SIZES.associate { (size, layout) -> size to build(layout) })
                        else build(fallback)
                        manager.updateAppWidget(group.toIntArray(), rv)
                    }
                }
            }

            // Re-render just after the next minute boundary so the countdown stays in step with the clock.
            // Non-wakeup: fires when the screen is next on; inexact (can lag) without exact-alarm access.
            val at = (System.currentTimeMillis() / 60_000 + 1) * 60_000 + 500
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExact(AlarmManager.RTC, at, tickIntent(c))
            else am.set(AlarmManager.RTC, at, tickIntent(c))
        }

        private fun tickIntent(c: Context) = PendingIntent.getBroadcast(
            c, 0, Intent(c, PrayerWidget::class.java).setAction(TICK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
