package com.kitsuneeesan.ruju

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.concurrent.thread

/**
 * A notification at each prayer time, apart from the adhan, with a "Prayed" button that ticks the checklist and a
 * "Not praying today" button that silences all remaining reminders for that day (automatically resets the next day).
 * While the prayer isn't ticked and its time is still running it comes again, up to [count] times spread evenly over
 * the time, the last half an hour before the time is up; Isha counts until midnight, so nobody is woken in the night.
 * One alarm at a time, for the next of those moments, like the adhan's.
 */
object Reminder {
    private const val CHANNEL = "prayer_reminder"
    private const val FIRE = "com.kitsuneeesan.ruju.REMIND"
    private const val PRAYED = "com.kitsuneeesan.ruju.PRAYED"
    private const val SKIP_DAY = "com.kitsuneeesan.ruju.SKIP_DAY"
    const val MAX = 3
    /** The last reminder comes this long before the prayer's time is up. */
    const val LAST_MINUTES = 30L

    private fun prefs(c: Context) = c.getSharedPreferences("reminder", Context.MODE_PRIVATE)

    fun isOn(c: Context) = prefs(c).getBoolean("on", true)

    fun setOn(c: Context, on: Boolean) = prefs(c).edit().putBoolean("on", on).apply()

    fun count(c: Context) = prefs(c).getInt("count", MAX).coerceIn(1, MAX)

    fun setCount(c: Context, n: Int) = prefs(c).edit().putInt("count", n.coerceIn(1, MAX)).apply()

    /** Whether the user tapped "Not praying today" on [day] (epoch day); resets automatically the next day. */
    fun isSkipped(c: Context, day: Long = LocalDate.now().toEpochDay()) =
        prefs(c).getLong("skip_day", -1L) == day

    /** Record a "Not praying today" tap: silence all remaining reminders for [day]. */
    fun skipDay(c: Context, day: Long = LocalDate.now().toEpochDay()) =
        prefs(c).edit().putLong("skip_day", day).apply()

    /** Each prayer's time on [date] as (start, end): Fajr until sunrise, Dhuhr to Maghrib until the next one, Isha until midnight. */
    fun windows(date: LocalDate, times: List<LocalTime>, sunrise: LocalTime): List<Pair<LocalDateTime, LocalDateTime>> =
        List(5) { i ->
            date.atTime(times[i]) to when (i) {
                0 -> date.atTime(sunrise)
                4 -> date.plusDays(1).atStartOfDay()
                else -> date.atTime(times[i + 1])
            }
        }

    /** When to remind within [start]..[end]: at [start], then evenly until [LAST_MINUTES] before [end]; at most [count]. */
    fun slots(start: LocalDateTime, end: LocalDateTime, count: Int): List<LocalDateTime> {
        val last = end.minusMinutes(LAST_MINUTES)
        if (count <= 1 || !last.isAfter(start)) return listOf(start)
        val seconds = java.time.Duration.between(start, last).seconds
        return List(count) { start.plusSeconds(seconds * it / (count - 1)) }.distinct()
    }

    /** One reminder: [prayer] on [date], number [index] of [of], at [at]; the prayer's time is [start]..[end]. */
    data class Slot(val prayer: Int, val date: LocalDate, val index: Int, val of: Int, val at: LocalDateTime, val start: LocalDateTime, val end: LocalDateTime)

    /** A day's prayer times: its date, the five times and sunrise. */
    data class Day(val date: LocalDate, val times: List<LocalTime>, val sunrise: LocalTime)

    /**
     * The next reminder strictly after [now] over [days], skipping prayers already ticked ([ticked]: a day's checklist
     * mask), days where the user tapped "Not praying today" ([skipped]: epoch days), and, for prayers whose adhan is
     * on ([adhan]), the first one: the adhan is there at that moment.
     */
    fun next(days: List<Day>, count: Int, adhan: Set<Int>, ticked: (LocalDate) -> Int, skipped: (Long) -> Boolean, now: LocalDateTime): Slot? =
        days.flatMap { d ->
            windows(d.date, d.times, d.sunrise).flatMapIndexed { p, (start, end) ->
                val s = slots(start, end, count)
                s.mapIndexed { i, at -> Slot(p, d.date, i, s.size, at, start, end) }
            }
        }
            .filter { it.at.isAfter(now) && !(it.index == 0 && it.prayer in adhan) && !PrayerLog.has(ticked(it.date), it.prayer) && !skipped(it.date.toEpochDay()) }
            .minByOrNull { it.at }

    private fun millis(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun time(ms: Long) = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())

    private fun alarm(c: Context, s: Slot? = null) = PendingIntent.getBroadcast(
        c, 2, Intent(c, Receiver::class.java).setAction(FIRE).apply {
            if (s != null) putExtra("prayer", s.prayer).putExtra("day", s.date.toEpochDay()).putExtra("index", s.index).putExtra("of", s.of)
                .putExtra("at", millis(s.at)).putExtra("start", millis(s.start)).putExtra("end", millis(s.end))
        },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** (Re)set the alarm for the next reminder after [after], or clear it. May hit the network. Blocking. */
    fun scheduleNext(c: Context, after: LocalDateTime = LocalDateTime.now()) {
        val am = c.getSystemService(AlarmManager::class.java)
        if (!isOn(c)) return am.cancel(alarm(c))
        val date = after.toLocalDate()
        val days = listOf(date, date.plusDays(1)).mapNotNull { d ->
            Shalat.day(c, d)?.let { Day(d, Shalat.times(it), LocalTime.parse(it.getString("terbit"))) }
        }
        val adhan = (0..4).filter { Adhan.isOn(c, it) }.toSet()
        val s = next(days, count(c), adhan, { PrayerLog.mask(c, it.toEpochDay()) }, { isSkipped(c, it) }, after) ?: return am.cancel(alarm(c))
        val at = millis(s.at)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(c, s))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(c, s))
    }

    private fun ensureChannel(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(CHANNEL, c.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_HIGH).apply {
            description = c.getString(R.string.reminder_channel_desc)
        },
    )

    /** "Prayed": ticks [prayer] on [day] and clears its notifications. */
    fun prayedAction(c: Context, prayer: Int, day: Long): Notification.Action = Notification.Action.Builder(
        null, c.getString(R.string.reminder_prayed),
        PendingIntent.getBroadcast(
            c, 300 + prayer, Intent(c, Receiver::class.java).setAction(PRAYED).putExtra("prayer", prayer).putExtra("day", day),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        ),
    ).build()

    /** "Not praying today": silences all remaining reminders for [day] and dismisses all prayer notifications. */
    fun skipDayAction(c: Context, day: Long): Notification.Action = Notification.Action.Builder(
        null, c.getString(R.string.reminder_not_praying),
        PendingIntent.getBroadcast(
            c, 310, Intent(c, Receiver::class.java).setAction(SKIP_DAY).putExtra("day", day),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        ),
    ).build()

    /** "Asr time · 15:16 — Have you prayed?"; the last one says the time is nearly up. One card per prayer, alerting again. */
    fun show(c: Context, prayer: Int, day: Long, last: Boolean, start: LocalDateTime) {
        if (!Adhan.canNotify(c)) return
        ensureChannel(c)
        val name = c.getString(Adhan.LABELS[prayer])
        val open = PendingIntent.getActivity(c, 0, Intent(c, AppActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(c, CHANNEL)
            .setSmallIcon(Adhan.notificationIcon(prayer))
            .setContentTitle(c.getString(R.string.reminder_title, name, "%02d:%02d".format(start.hour, start.minute)))
            .setContentText(if (last) c.getString(R.string.reminder_last, name, Reminder.LAST_MINUTES) else c.getString(R.string.reminder_text))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(open).setAutoCancel(true)
            .addAction(prayedAction(c, prayer, day))
            .addAction(skipDayAction(c, day))
            .build()
        c.getSystemService(NotificationManager::class.java).notify(200 + prayer, n)
    }

    /** [prayer]'s reminder and (finished) adhan notifications away. */
    fun dismiss(c: Context, prayer: Int) = c.getSystemService(NotificationManager::class.java).run { cancel(200 + prayer); cancel(100 + prayer) }

    /** After [prayer] was ticked or unticked in the app: clear its notifications if ticked, and set the next reminder. */
    fun changed(c: Context, prayer: Int) {
        if (PrayerLog.has(PrayerLog.mask(c), prayer)) dismiss(c, prayer)
        thread { scheduleNext(c) }
    }

    /** A reminder now, for the prayer whose time is running (or the next one), as it will look. */
    fun test(c: Context) = thread {
        val now = LocalDateTime.now()
        val day = Shalat.day(c, now.toLocalDate()) ?: return@thread
        val w = windows(now.toLocalDate(), Shalat.times(day), LocalTime.parse(day.getString("terbit")))
        val p = w.indexOfFirst { (s, e) -> !now.isBefore(s) && now.isBefore(e) }.takeIf { it >= 0 } ?: w.indexOfFirst { it.first.isAfter(now) }.coerceAtLeast(0)
        show(c, p, now.toLocalDate().toEpochDay(), false, w[p].first)
    }

    /** The reminder alarm, and the "Prayed" / "Not praying today" buttons. */
    class Receiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val pending = goAsync()
            thread {
                try {
                    var after = LocalDateTime.now()
                    val prayer = intent.getIntExtra("prayer", -1)
                    val day = intent.getLongExtra("day", 0)
                    when (intent.action) {
                        FIRE -> {
                            // Only while the prayer is still unticked, its time still running, and the day isn't skipped.
                            if (prayer in 0..4 && isOn(context) && !PrayerLog.has(PrayerLog.mask(context, day), prayer) &&
                                System.currentTimeMillis() < intent.getLongExtra("end", 0) &&
                                !isSkipped(context, day)
                            ) show(context, prayer, day, intent.getIntExtra("index", 0) == intent.getIntExtra("of", 1) - 1 && intent.getIntExtra("of", 1) > 1,
                                time(intent.getLongExtra("start", 0)))
                            // Never hand back the reminder that just rang, even if it went off a moment early.
                            val rang = time(intent.getLongExtra("at", 0))
                            if (rang.isAfter(after)) after = rang
                        }
                        PRAYED -> if (prayer in 0..4) { PrayerLog.mark(context, prayer, day); dismiss(context, prayer) }
                        SKIP_DAY -> {
                            // Silence all remaining notifications for today and cancel the next alarm for the same day.
                            skipDay(context, day)
                            (0..4).forEach { dismiss(context, it) }
                        }
                    }
                    scheduleNext(context, after)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
