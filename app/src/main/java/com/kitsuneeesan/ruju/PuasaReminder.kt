package com.kitsuneeesan.ruju

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.concurrent.thread

/**
 * Gentle reminders for the fasting record, one alarm at a time for the next of them (see [Puasa.nextAlarm]): each
 * evening of Ramadan that isn't recorded yet (off until the user turns it on), and 30 and 7 days before the next
 * Ramadan while fasts are still to be made up. Ignoring one changes nothing. The notification says nothing about
 * anything personal on the lock screen; the details show once the phone is unlocked.
 */
object PuasaReminder {
    private const val CHANNEL = "puasa"
    private const val FIRE = "com.kitsuneeesan.ruju.PUASA_REMIND"
    private const val DAILY_ID = 400
    private const val BEFORE_ID = 401

    private fun millis(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Its own request code, apart from the adhan's and the prayer reminders' alarms. */
    private fun alarm(c: Context, a: PuasaAlarm? = null) = PendingIntent.getBroadcast(
        c, 4000, Intent(c, Receiver::class.java).setAction(FIRE).apply {
            if (a != null) putExtra("kind", a.kind.name).putExtra("date", a.date.toEpochDay()).putExtra("at", millis(a.at)).putExtra("days", a.daysBefore)
        },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** What is due after [after], from what is recorded now. */
    private fun next(c: Context, after: LocalDateTime): PuasaAlarm? {
        val data = Puasa.load(c)
        val today = after.toLocalDate()
        val year = Puasa.hijriYear(today, Hijri.offset(c))
        val periods = (year - 1..year + 1).map { Puasa.effective(it, data.periods, Hijri.offset(c)) }
        return Puasa.nextAlarm(after, Puasa.remindDaily(c), Puasa.remindMinutes(c), Puasa.remindBefore(c), periods, data.days.keys, data.balance.remaining)
    }

    /** (Re)set the alarm for the next reminder after [after], or clear it. */
    fun scheduleNext(c: Context, after: LocalDateTime = LocalDateTime.now()) {
        val am = c.getSystemService(AlarmManager::class.java)
        val due = if (Adhan.canNotify(c)) next(c, after) else null
        if (due == null) return am.cancel(alarm(c))
        // Not exact: a reminder to record a fast can come a little late.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis(due.at), alarm(c, due))
    }

    /** After something changed (a record, a setting, the Hijri day correction): set the alarm again, off the main thread. */
    fun rescheduleAsync(c: Context) { val app = c.applicationContext; thread { scheduleNext(app) } }

    private fun ensureChannel(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(CHANNEL, c.getString(R.string.puasa_channel), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = c.getString(R.string.puasa_channel_desc)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        },
    )

    private fun show(c: Context, a: PuasaAlarm, remaining: Int) {
        if (!Adhan.canNotify(c)) return
        ensureChannel(c)
        val open = PendingIntent.getActivity(c, 3, Intent(c, AppActivity::class.java).putExtra("puasa", true), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        // On the lock screen: only that it is Ruju's fasting reminder.
        val public = Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_mosque).setContentTitle(c.getString(R.string.puasa_notif_public)).build()
        val text = if (a.kind == PuasaAlarmKind.DAILY) c.getString(R.string.puasa_notif_daily) else c.resources.getQuantityString(R.plurals.puasa_notif_before, remaining, a.daysBefore, remaining)
        val n = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_mosque)
            .setContentTitle(c.getString(R.string.puasa_title))
            .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
            .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(public)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(open).setAutoCancel(true)
            .build()
        c.getSystemService(NotificationManager::class.java).notify(if (a.kind == PuasaAlarmKind.DAILY) DAILY_ID else BEFORE_ID, n)
    }

    /** The reminder alarm, and the events after which it has to be set again (restart, time or zone change, an update). */
    class Receiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val pending = goAsync()
            thread {
                try {
                    var after = LocalDateTime.now()
                    if (intent.action == FIRE) {
                        val kind = PuasaAlarmKind.entries.firstOrNull { it.name == intent.getStringExtra("kind") }
                        val date = LocalDate.ofEpochDay(intent.getLongExtra("date", 0))
                        val at = intent.getLongExtra("at", 0)
                        val data = Puasa.load(context)
                        val remaining = data.balance.remaining
                        // Only while it still applies, and not for one the phone slept through (an hour late is too late).
                        val fresh = System.currentTimeMillis() - at < 60 * 60_000
                        val due = when (kind) {
                            PuasaAlarmKind.DAILY -> Puasa.remindDaily(context) && date.toEpochDay() !in data.days
                            PuasaAlarmKind.BEFORE -> Puasa.remindBefore(context) && remaining > 0
                            null -> false
                        }
                        if (due && fresh && kind != null) show(context, PuasaAlarm(kind, LocalDateTime.now(), date, intent.getIntExtra("days", 0)), remaining)
                        // Never hand back the reminder that just rang, even if it went off a moment early.
                        val rang = LocalDateTime.ofInstant(Instant.ofEpochMilli(at), ZoneId.systemDefault())
                        if (rang.isAfter(after)) after = rang
                    }
                    scheduleNext(context, after)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
