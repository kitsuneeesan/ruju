package com.kitsuneeesan.ruju

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.concurrent.thread

/**
 * Adhan at prayer time: one alarm at a time, set for the next prayer the user switched on. When it goes off,
 * AdhanService plays the adhan in full at alarm volume with a Stop button (Fajr has its own recording); when no
 * recording is bundled it falls back to a plain notification.
 */
object Adhan {
    /** Silent: the service plays the adhan itself. (The first version used "adhan", which had a sound.) */
    const val CHANNEL = "adhan_v2"
    private const val OLD_CHANNEL = "adhan"
    private const val FIRE = "com.kitsuneeesan.ruju.ADHAN"
    /** Imsak is a sixth, Ramadan-only reminder: a plain notification with a sound, never the adhan. */
    const val IMSAK = 5
    private const val IMSAK_CHANNEL = "imsak"
    val LABELS = intArrayOf(R.string.subuh, R.string.dzuhur, R.string.ashar, R.string.maghrib, R.string.isya, R.string.imsak)
    private val ICONS = intArrayOf(R.drawable.ic_subuh, R.drawable.ic_dzuhur, R.drawable.ic_ashar, R.drawable.ic_maghrib, R.drawable.ic_isya)

    /** Imsak uses the dawn icon. */
    fun notificationIcon(prayer: Int) = ICONS.getOrNull(prayer) ?: R.drawable.ic_subuh

    private fun prefs(c: Context) = c.getSharedPreferences("adhan", Context.MODE_PRIVATE)

    fun isOn(c: Context, prayer: Int) = prefs(c).getBoolean("on_$prayer", false)

    fun setOn(c: Context, prayer: Int, on: Boolean) = prefs(c).edit().putBoolean("on_$prayer", on).apply()

    /**
     * The first switched-on prayer strictly after [now], from today's and tomorrow's times (indices into
     * Shalat.KEYS), as (prayer, when); null when nothing is switched on.
     */
    fun next(on: Set<Int>, date: LocalDate, today: List<LocalTime>, tomorrow: List<LocalTime>, now: LocalDateTime,
             imsakToday: Boolean = false, imsakTomorrow: Boolean = false): Pair<Int, LocalDateTime>? =
        (on.filter { it != IMSAK || imsakToday }.map { it to date.atTime(today[it]) } +
            on.filter { it != IMSAK || imsakTomorrow }.map { it to date.plusDays(1).atTime(tomorrow[it]) })
            .filter { it.second.isAfter(now) }
            .minByOrNull { it.second }

    private fun alarm(c: Context, prayer: Int = -1, at: Long = 0) = PendingIntent.getBroadcast(
        c, 0, Intent(c, AdhanReceiver::class.java).setAction(FIRE).putExtra("prayer", prayer).putExtra("at", at),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** (Re)set the alarm for the next switched-on prayer after [after], or clear it. May hit the network. Blocking. */
    fun scheduleNext(c: Context, after: LocalDateTime = LocalDateTime.now()) {
        val am = c.getSystemService(AlarmManager::class.java)
        val on = (0..IMSAK).filter { isOn(c, it) }.toSet()
        if (on.isEmpty()) return am.cancel(alarm(c))
        val date = after.toLocalDate()
        val nextDay = date.plusDays(1)
        val todayDay = Shalat.day(c, date) ?: return
        val tomorrowDay = Shalat.day(c, nextDay)
        val today = Shalat.times(todayDay) + Shalat.imsak(todayDay)
        // ponytail: offline on the last day of a month: today's times, about a minute off
        val tomorrow = tomorrowDay?.let { Shalat.times(it) + Shalat.imsak(it) } ?: today
        val offset = Hijri.offset(c)
        val (prayer, time) = next(on, date, today, tomorrow, after, Hijri.isRamadan(date, offset), Hijri.isRamadan(nextDay, offset)) ?: return
        val at = time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // RTC_WAKEUP + allow-while-idle: rings on time even with the screen off and the phone dozing.
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(c, prayer, at))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(c, prayer, at))
    }

    fun ensureChannel(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel(OLD_CHANNEL)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, c.getString(R.string.adhan_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                description = c.getString(R.string.adhan_channel_desc)
                setSound(null, null)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(IMSAK_CHANNEL, c.getString(R.string.imsak_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                description = c.getString(R.string.imsak_channel_desc)
            },
        )
    }

    fun canNotify(c: Context) = Build.VERSION.SDK_INT < 33 ||
        c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** The bundled recording for [prayer] (Fajr has its own), or 0 when this build has none (they're not in git). */
    fun recording(c: Context, prayer: Int) =
        c.resources.getIdentifier(if (prayer == 0) "adhan_fajr" else "adhan", "raw", c.packageName)

    /** "It's time for Asr · 15:08 · Kota Jakarta"; with a Stop button while [playing]. */
    fun notification(c: Context, prayer: Int, at: Long, playing: Boolean): Notification {
        ensureChannel(c)
        val time = LocalDateTime.ofInstant(Instant.ofEpochMilli(at), ZoneId.systemDefault())
        val b = Notification.Builder(c, if (prayer == IMSAK) IMSAK_CHANNEL else CHANNEL)
            .setSmallIcon(notificationIcon(prayer))
            .setContentTitle(if (prayer == IMSAK) c.getString(R.string.imsak_title, "%02d:%02d".format(time.hour, time.minute))
                else c.getString(R.string.adhan_title, c.getString(LABELS[prayer])))
            .setContentText(c.getString(R.string.adhan_text, "%02d:%02d".format(time.hour, time.minute), Shalat.location(c).second))
            .setCategory(Notification.CATEGORY_ALARM)
            .setWhen(at).setShowWhen(true)
        // A prayer not ticked yet can be ticked from here, as from its reminder.
        val day = time.toLocalDate().toEpochDay()
        if (prayer in 0..4 && !PrayerLog.has(PrayerLog.mask(c, day), prayer)) b.addAction(Reminder.prayedAction(c, prayer, day))
        if (playing) {
            val stop = PendingIntent.getService(
                c, 1, Intent(c, AdhanService::class.java).setAction(AdhanService.STOP), PendingIntent.FLAG_IMMUTABLE,
            )
            b.setOngoing(true).addAction(Notification.Action.Builder(null, c.getString(R.string.adhan_stop), stop).build())
                .setDeleteIntent(stop)
        } else {
            b.setAutoCancel(true)
        }
        return b.build()
    }

    /** Ring for [prayer] now: the adhan in full when a recording is bundled, otherwise just the notification. */
    fun ring(c: Context, prayer: Int, at: Long) {
        if (prayer != IMSAK && recording(c, prayer) != 0) {
            val start = Intent(c, AdhanService::class.java).putExtra("prayer", prayer).putExtra("at", at)
            if (runCatching { c.startForegroundService(start) }.isSuccess) return
        }
        if (canNotify(c)) c.getSystemService(NotificationManager::class.java).notify(100 + prayer, notification(c, prayer, at, false))
    }

    /** The adhan alarm, plus the system events after which it has to be set again. */
    class AdhanReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val pending = goAsync()
            thread {
                try {
                    var after = LocalDateTime.now()
                    if (intent.action == FIRE) {
                        val prayer = intent.getIntExtra("prayer", -1)
                        val at = intent.getLongExtra("at", 0)
                        // Skip stale alarms (e.g. the phone was off at the time).
                        if (prayer in 0..IMSAK && isOn(context, prayer) && System.currentTimeMillis() - at < 10 * 60_000) {
                            ring(context, prayer, at)
                        }
                        // Never hand back the alarm that just rang, even if it went off a moment early.
                        val rang = LocalDateTime.ofInstant(Instant.ofEpochMilli(at), ZoneId.systemDefault())
                        if (rang.isAfter(after)) after = rang
                    }
                    scheduleNext(context, after)
                    // Boot, a new time or time zone, an update: the reminders' alarm has to be set again too.
                    if (intent.action != FIRE) Reminder.scheduleNext(context)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}

/** Plays the adhan once, in full, on the alarm stream, as a foreground service with a Stop button. */
class AdhanService : Service() {
    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null
    private var prayer = 1
    private var at = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            finish()
            return START_NOT_STICKY
        }
        player?.release()
        prayer = intent?.getIntExtra("prayer", 1) ?: 1
        at = intent?.getLongExtra("at", System.currentTimeMillis()) ?: System.currentTimeMillis()
        val shown = Adhan.notification(this, prayer, at, playing = true)
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, shown, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(ID, shown)

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)  // alarm volume; still heard on vibrate
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val res = Adhan.recording(this, prayer)
        if (res == 0) {
            finish()
            return START_NOT_STICKY
        }
        // Stop if a call or another app takes the audio over.
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener { if (it == AudioManager.AUDIOFOCUS_LOSS || it == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) finish() }
            .build()
        getSystemService(AudioManager::class.java).requestAudioFocus(focus!!)
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(attrs)
                resources.openRawResourceFd(res).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                setOnCompletionListener { finish() }
                prepare()
                start()
            }
        }.getOrNull()
        if (player == null) finish()
        return START_NOT_STICKY
    }

    /** Stop playing and leave a plain, dismissible notification behind. */
    private fun finish() {
        player?.release()
        player = null
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (Adhan.canNotify(this)) {
            getSystemService(NotificationManager::class.java).notify(100 + prayer, Adhan.notification(this, prayer, at, playing = false))
        }
        stopSelf()
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }

    companion object {
        const val STOP = "com.kitsuneeesan.ruju.ADHAN_STOP"
        private const val ID = 99
    }
}
