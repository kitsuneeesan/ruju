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
import java.time.format.DateTimeFormatter
import kotlin.concurrent.thread

/**
 * Gentle reminders for the fasting record, one alarm at a time for the next of them (see [Puasa.nextAlarm]):
 * - each evening of Ramadan not yet recorded (with direct Fasted / Didn't fast actions),
 * - 30 and 7 days before the next Ramadan while fasts are still owed,
 * - H-1 evening and day-of evening for every planned qadha date (with direct Done / Later actions).
 * Ignoring one changes nothing. Lock-screen visibility stays private.
 */
object PuasaReminder {
    private const val CHANNEL = "puasa"
    private const val FIRE = "com.kitsuneeesan.ruju.PUASA_REMIND"
    private const val ACTION_RAMADAN_FASTED = "com.kitsuneeesan.ruju.PUASA_ACTION_FASTED"
    private const val ACTION_PLAN_DONE = "com.kitsuneeesan.ruju.PUASA_ACTION_PLAN_DONE"
    private const val ACTION_DISMISS = "com.kitsuneeesan.ruju.PUASA_ACTION_DISMISS"
    internal const val DAILY_ID = 400
    private const val BEFORE_ID = 401
    private const val PLAN_EVE_ID = 402
    private const val PLAN_DAY_ID = 403

    private fun millis(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Its own request code, apart from the adhan's and the prayer reminders' alarms. */
    private fun alarm(c: Context, a: PuasaAlarm? = null) = PendingIntent.getBroadcast(
        c, 4000, Intent(c, Receiver::class.java).setAction(FIRE).apply {
            if (a != null) {
                putExtra("kind", a.kind.name).putExtra("date", a.date.toEpochDay()).putExtra("at", millis(a.at)).putExtra("days", a.daysBefore)
                a.planKind?.let { putExtra("plan_kind", it.name) }
            }
        },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** What is due after [after], from what is recorded now. */
    private fun next(c: Context, after: LocalDateTime): PuasaAlarm? {
        val data = Puasa.load(c)
        val today = after.toLocalDate()
        val year = Puasa.hijriYear(today, Hijri.offset(c))
        val periods = (year - 1..year + 1).map { Puasa.effective(it, data.periods, Hijri.offset(c)) }
        return Puasa.nextAlarm(
            after, Puasa.remindDaily(c), Puasa.remindMinutes(c), Puasa.remindBefore(c),
            periods, data.days.keys, data.balance.remaining, data.plans, data.done.keys, data.sunnahDone,
        )
    }

    /** (Re)set the alarm for the next reminder after [after], or clear it. */
    fun scheduleNext(c: Context, after: LocalDateTime = LocalDateTime.now()) {
        val am = c.getSystemService(AlarmManager::class.java)
        val due = if (Adhan.canNotify(c)) next(c, after) else null
        if (due == null) return am.cancel(alarm(c))
        // Not exact: a reminder to record a fast can come a little late.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis(due.at), alarm(c, due))
    }

    /** After something changed (a record, a setting, a plan, the Hijri day correction): set the alarm again off main. */
    fun rescheduleAsync(c: Context) { val app = c.applicationContext; thread { scheduleNext(app) } }

    fun cancelNotification(c: Context, id: Int) {
        c.getSystemService(NotificationManager::class.java).cancel(id)
    }

    private fun ensureChannel(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(CHANNEL, c.getString(R.string.puasa_channel), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = c.getString(R.string.puasa_channel_desc)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        },
    )

    private fun actionBroadcast(c: Context, reqCode: Int, action: String, date: Long, notifId: Int, planKind: PlanKind? = null): PendingIntent =
        PendingIntent.getBroadcast(
            c, reqCode,
            Intent(c, Receiver::class.java).setAction(action).putExtra("date", date).putExtra("notif_id", notifId).apply {
                planKind?.let { putExtra("plan_kind", it.name) }
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun show(c: Context, a: PuasaAlarm, remaining: Int) {
        if (!Adhan.canNotify(c)) return
        ensureChannel(c)
        val open = PendingIntent.getActivity(
            c, 4001,
            Intent(c, AppActivity::class.java).putExtra("puasa", true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // On the lock screen: only that it is Ruju's fasting reminder.
        val public = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_mosque)
            .setContentTitle(c.getString(R.string.puasa_notif_public))
            .build()

        val epoch = a.date.toEpochDay()
        val fmt = DateTimeFormatter.ofPattern("d MMM")
        val notifId = when (a.kind) {
            PuasaAlarmKind.DAILY -> DAILY_ID
            PuasaAlarmKind.BEFORE -> BEFORE_ID
            PuasaAlarmKind.PLAN_EVE -> PLAN_EVE_ID
            PuasaAlarmKind.PLAN_DAY -> PLAN_DAY_ID
        }
        val isSunnah = a.planKind == PlanKind.SUNNAH
        val text = when (a.kind) {
            PuasaAlarmKind.DAILY -> c.getString(R.string.puasa_notif_daily)
            PuasaAlarmKind.BEFORE -> c.resources.getQuantityString(R.plurals.puasa_notif_before, remaining, a.daysBefore, remaining)
            PuasaAlarmKind.PLAN_EVE -> c.getString(if (isSunnah) R.string.puasa_notif_plan_sunnah_eve else R.string.puasa_notif_plan_eve, a.date.format(fmt))
            PuasaAlarmKind.PLAN_DAY -> c.getString(if (isSunnah) R.string.puasa_notif_plan_sunnah_day else R.string.puasa_notif_plan_day)
        }
        val builder = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_mosque)
            .setContentTitle(c.getString(R.string.puasa_title))
            .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
            .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(public)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(open).setAutoCancel(true)

        when (a.kind) {
            PuasaAlarmKind.DAILY -> {
                val fastedPi = actionBroadcast(c, 4002, ACTION_RAMADAN_FASTED, epoch, DAILY_ID)
                val missedPi = PendingIntent.getActivity(
                    c, 4003,
                    Intent(c, AppActivity::class.java).putExtra("puasa", true).putExtra("puasa_missed_day", epoch),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                builder.addAction(Notification.Action.Builder(null, c.getString(R.string.puasa_status_fasting), fastedPi).build())
                builder.addAction(Notification.Action.Builder(null, c.getString(R.string.puasa_status_missed), missedPi).build())
            }
            PuasaAlarmKind.PLAN_DAY -> {
                val donePi = actionBroadcast(c, 4004, ACTION_PLAN_DONE, epoch, PLAN_DAY_ID, a.planKind)
                val laterPi = actionBroadcast(c, 4005, ACTION_DISMISS, epoch, PLAN_DAY_ID)
                builder.addAction(Notification.Action.Builder(null, c.getString(R.string.puasa_notif_action_done), donePi).build())
                builder.addAction(Notification.Action.Builder(null, c.getString(R.string.puasa_today_later), laterPi).build())
            }
            else -> Unit
        }

        c.getSystemService(NotificationManager::class.java).notify(notifId, builder.build())
    }

    /** The reminder alarm, direct notification actions, and system events requiring a reschedule. */
    class Receiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val pending = goAsync()
            thread {
                try {
                    when (intent.action) {
                        ACTION_RAMADAN_FASTED -> {
                            val epoch = intent.getLongExtra("date", Long.MIN_VALUE)
                            if (epoch != Long.MIN_VALUE) {
                                val data = Puasa.load(context)
                                val offset = Hijri.offset(context)
                                val date = LocalDate.ofEpochDay(epoch)
                                val period = Puasa.currentPeriod(date, data.periods, offset)
                                    ?: Puasa.effective(Puasa.hijriYear(date, offset), data.periods, offset)
                                if (period.contains(epoch)) {
                                    Puasa.record(context, period, epoch, FastStatus.FASTING, null, null)
                                }
                            }
                            cancelNotification(context, intent.getIntExtra("notif_id", DAILY_ID))
                        }
                        ACTION_PLAN_DONE -> {
                            val epoch = intent.getLongExtra("date", Long.MIN_VALUE)
                            if (epoch != Long.MIN_VALUE) {
                                val data = Puasa.load(context)
                                val date = LocalDate.ofEpochDay(epoch)
                                val pKind = PlanKind.entries.firstOrNull { it.name == intent.getStringExtra("plan_kind") }
                                    ?: data.plans[epoch] ?: PlanKind.QADHA
                                val err = Puasa.validQadhaDate(date, LocalDate.now(), data.periods, Hijri.offset(context), data.done.keys)
                                if (err == null) {
                                    if (pKind == PlanKind.SUNNAH) Puasa.setSunnahDone(context, epoch)
                                    else Puasa.setDone(context, epoch, DoneKind.QADHA)
                                }
                            }
                            cancelNotification(context, intent.getIntExtra("notif_id", PLAN_DAY_ID))
                        }
                        ACTION_DISMISS -> {
                            cancelNotification(context, intent.getIntExtra("notif_id", PLAN_DAY_ID))
                        }
                        FIRE -> {
                            var after = LocalDateTime.now()
                            val kind = PuasaAlarmKind.entries.firstOrNull { it.name == intent.getStringExtra("kind") }
                            val planKind = PlanKind.entries.firstOrNull { it.name == intent.getStringExtra("plan_kind") }
                            val epoch = intent.getLongExtra("date", 0)
                            val date = LocalDate.ofEpochDay(epoch)
                            val at = intent.getLongExtra("at", 0)
                            val data = Puasa.load(context)
                            val remaining = data.balance.remaining
                            // Only while it still applies, and not for one the phone slept through (an hour late is too late).
                            val fresh = System.currentTimeMillis() - at < 60 * 60_000
                            val due = when (kind) {
                                PuasaAlarmKind.DAILY -> Puasa.remindDaily(context) && epoch !in data.days
                                PuasaAlarmKind.BEFORE -> Puasa.remindBefore(context) && remaining > 0
                                PuasaAlarmKind.PLAN_EVE, PuasaAlarmKind.PLAN_DAY -> epoch in data.plans && epoch !in data.done && epoch !in data.sunnahDone
                                null -> false
                            }
                            if (due && fresh && kind != null) {
                                show(context, PuasaAlarm(kind, LocalDateTime.now(), date, intent.getIntExtra("days", 0), planKind ?: data.plans[epoch]), remaining)
                            }
                            val rang = LocalDateTime.ofInstant(Instant.ofEpochMilli(at), ZoneId.systemDefault())
                            if (rang.isAfter(after)) after = rang
                            scheduleNext(context, after)
                        }
                        else -> scheduleNext(context)
                    }
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
