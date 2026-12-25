package com.kitsuneeesan.ruju

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingDeque

/**
 * Plays the murottal in the background, verse by verse from the same files as the reader and Juz Amma
 * (Audio.file, filesDir/audio/Alafasy), the basmala before each surah from Al-Fatihah's first verse. ExoPlayer gets the
 * verses already on the phone from where it is; the rest are downloaded ahead (and it waits, "Loading…", for one that
 * isn't there yet). A media session gives the notification, the lock screen and headset buttons; their previous/next
 * move by verse. Losing audio focus (a call, the adhan) or headphones coming out pauses it, and it never resumes by
 * itself.
 */
@OptIn(UnstableApi::class)
class MurottalService : MediaSessionService() {
    private lateinit var exo: ExoPlayer
    private lateinit var session: MediaSession
    private val main = Handler(Looper.getMainLooper())
    private val bulk = Executors.newSingleThreadExecutor()
    /** Verses (surah, verse) to download ahead, nearest first; replaced whenever playback jumps. */
    private val wanted = LinkedBlockingDeque<Pair<Int, Int>>()
    @Volatile private var inFlight: Pair<Int, Int>? = null
    private val worker = Thread {
        try {
            while (true) {
                val k = wanted.take()
                inFlight = k
                val ok = have(k) || (canDownload() && Audio.fetch(Audio.url(this, k.first, k.second), Audio.file(this, k.first, k.second)))
                inFlight = null
                main.post { fetched(k, ok) }
            }
        } catch (_: InterruptedException) {}
    }
    /** The verse it waits to download before going on, and whether to play it then. */
    private var waiting: Pos? = null
    private var waitingPlay = false
    private var waitingFraction = 0f
    private var pendingSeekFraction: Float? = null
    private var focus: AudioFocusRequest? = null
    private var fading = false

    private fun count(s: Int) = Quran.COUNTS[s - 1]
    private fun have(k: Pair<Int, Int>) = Audio.file(this, k.first, k.second).length() > 0
    /** The file a place plays: the basmala is Al-Fatihah 1:1. */
    private fun key(p: Pos) = if (p.ayah == 0) 1 to 1 else Murottal.queue[p.index] to p.ayah
    private fun ready(p: Pos) = have(key(p))
    private fun basmala() = Murottal.basmala && (!Murottal.onlyDownloaded || have(1 to 1))
    private fun playable(s: Int) = !Murottal.onlyDownloaded || Audio.ready(this, s, count(s))
    private fun nextOf(p: Pos) = MurottalQueue.next(Murottal.queue, p, Murottal.repeat, basmala(), ::count, ::playable)
    private fun upcoming(p: Pos) = MurottalQueue.upcoming(Murottal.queue, p, Murottal.repeat, basmala(), ::count, ::playable)

    /** Playing as far as the user is concerned (also while it buffers or waits for a download). */
    fun exoPlaying() = exo.playWhenReady || (waiting != null && waitingPlay)

    private fun title(p: Pos): String {
        val s = Murottal.queue[p.index]
        val name = Surahs.all(this).getOrNull(s - 1)?.latin ?: "$s"
        return "$name · " + if (p.ayah == 0) getString(R.string.murottal_basmala) else getString(R.string.murottal_ayah, p.ayah)
    }

    private fun item(p: Pos): MediaItem {
        val (s, a) = key(p)
        return MediaItem.Builder().setMediaId("${p.index}:${Murottal.queue[p.index]}:${p.ayah}")
            .setUri(Uri.fromFile(Audio.file(this, s, a)))
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title(p)).setArtist(Audio.reciter(this).displayName).setAlbumTitle(Murottal.name).build())
            .build()
    }

    private fun posOf(item: MediaItem?) = item?.mediaId?.split(":")?.takeIf { it.size == 3 }?.let { Pos(it[0].toInt(), it[2].toInt()) }

    /** Plays (or with [play] false, cues up) from [p]: the verses there are go to the player, the rest are fetched. */
    fun go(p: Pos, play: Boolean, fraction: Float = 0f) {
        if (Murottal.queue.isEmpty()) return
        if (play) Audio.stop()
        Murottal.pos = p; Murottal.audioProgress = fraction.coerceIn(0f, 1f); Murottal.message = null
        Murottal.save(this)
        val next = upcoming(p)
        wanted.clear()
        if (play) fetch(next)  // downloads only once the user plays
        val ready = next.takeWhile(::ready)
        if (ready.isEmpty()) {
            exo.stop(); exo.clearMediaItems()
            waiting = p; waitingPlay = play; waitingFraction = fraction.coerceIn(0f, 1f)
            Murottal.loading = play; Murottal.playing = play
            return
        }
        waiting = null
        pendingSeekFraction = fraction.coerceIn(0f, 1f).takeIf { it > 0f }
        Murottal.loading = false
        exo.setMediaItems(ready.map(::item))
        exo.prepare()
        if (play) resume() else exo.pause()
    }

    fun resume() {
        if (Murottal.queue.isEmpty()) return
        Audio.stop()
        if (exo.mediaItemCount == 0) return go(waiting ?: Murottal.pos, true)
        if (exo.playbackState == Player.STATE_ENDED && nextOf(Murottal.pos) == null) {
            return go(Pos(0, MurottalQueue.first(Murottal.queue[0], basmala())), true)  // the queue had finished: from its start
        }
        if (!focus()) return
        Murottal.message = null
        fetch(upcoming(Murottal.pos))
        exo.play()
    }

    fun pause() {
        waitingPlay = false
        Murottal.loading = false
        exo.pause()
        if (waiting != null) Murottal.playing = false
    }

    fun next() { nextOf(Murottal.pos)?.let { go(it, exoPlaying()) } }

    fun prev() {
        val played = if (exo.mediaItemCount > 0) exo.currentPosition else 0
        val p = MurottalQueue.back(Murottal.queue, Murottal.pos, played, basmala(), ::count, ::playable)
        if (p == Murottal.pos && exo.mediaItemCount > 0) { Murottal.audioProgress = 0f; exo.seekTo(0) } else go(p, exoPlaying())
    }

    fun nextSurah() {
        MurottalQueue.nextSurah(Murottal.queue, Murottal.pos.index, Murottal.repeat == Repeat.QUEUE, basmala(), ::playable)?.let { go(it, exoPlaying()) }
    }

    fun prevSurah() = go(MurottalQueue.prevSurah(Murottal.queue, Murottal.pos.index, basmala(), ::playable), exoPlaying())

    /** The queue, repeat or settings changed: what follows the verse playing is worked out again. */
    fun queueChanged() {
        if (exo.mediaItemCount == 0) { if (waiting != null) waiting = Murottal.pos; return }
        val cur = exo.currentMediaItemIndex
        if (exo.mediaItemCount > cur + 1) exo.removeMediaItems(cur + 1, exo.mediaItemCount)
        extend()
    }

    /** Reciter changed: reload the active queue from the new reciter's folder. */
    fun reciterChanged() {
        if (Murottal.queue.isNotEmpty()) go(Murottal.pos, exoPlaying())
    }

    /** Puts the next ready verses after the player's last, within the look-ahead from where it plays, and fetches the rest. */
    private fun extend() {
        if (exo.mediaItemCount == 0 || Murottal.queue.isEmpty()) return
        val window = upcoming(Murottal.pos)
        if (exoPlaying()) fetch(window)
        val inWindow = window.toSet()
        val last = exo.mediaItemCount - 1
        var tail = if (last == exo.currentMediaItemIndex) Murottal.pos else posOf(exo.getMediaItemAt(last)) ?: return
        var q = nextOf(tail)
        var added = 0
        while (q != null && q in inWindow && ready(q) && added < window.size) {
            exo.addMediaItem(item(q)); tail = q; q = nextOf(q); added++
        }
    }

    private fun fetch(ps: List<Pos>) {
        for (p in ps) {
            val k = key(p)
            if (!have(k) && k != inFlight && k !in wanted) wanted.add(k)
        }
    }

    private fun fetched(k: Pair<Int, Int>, ok: Boolean) {
        val w = waiting
        if (w != null && Murottal.queue.isNotEmpty() && key(w) == k) {
            if (ok) go(w, waitingPlay, waitingFraction)
            else if (waitingPlay) {
                waiting = null; Murottal.loading = false; Murottal.playing = false
                Murottal.message = blocked()
            }
            return
        }
        if (ok) extend()
    }

    /** 0 no connection, 1 mobile data, 2 Wi-Fi (or any unmetered one). */
    private fun network(): Int {
        val cm = getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return 0
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return 0
        return if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) 2 else 1
    }

    private fun canDownload() = network().let { it == 2 || (it == 1 && !Murottal.wifiOnly) }

    private fun blocked() = getString(if (network() == 1 && Murottal.wifiOnly) R.string.murottal_wifi else R.string.murottal_missing)

    /** Every verse of the queue (and the basmala) onto the phone, with progress; picks up where it stopped. */
    fun downloadQueue() {
        if (Murottal.queueDownload != null || Murottal.queue.isEmpty()) return
        val all = ((if (Murottal.basmala) listOf(1 to 1) else emptyList()) + Murottal.queue.distinct().flatMap { s -> (1..count(s)).map { s to it } }).distinct()
        Murottal.queueDownload = all.count(::have) to all.size
        bulk.execute {
            var done = all.count(::have)
            for (k in all) {
                if (have(k)) continue
                if (!canDownload() || !Audio.fetch(Audio.url(this, k.first, k.second), Audio.file(this, k.first, k.second))) {
                    main.post { Murottal.queueDownload = null; Murottal.message = blocked() }
                    return@execute
                }
                done++
                val d = done
                main.post { Murottal.queueDownload = d to all.size; extend() }
            }
            main.post { Murottal.queueDownload = null; extend() }
        }
    }

    /** A surah's audio was deleted: if it is playing, it stops and says so; otherwise its verses leave the player. */
    fun deleted(s: Int) {
        if (Murottal.surah == s || (s == 1 && Murottal.pos.ayah == 0)) {
            exo.pause(); exo.stop(); exo.clearMediaItems()
            waiting = null; Murottal.loading = false; Murottal.playing = false
            Murottal.message = getString(R.string.murottal_deleted)
        } else queueChanged()
    }

    /** Sleep timer: [minutes] from now, -1 at the end of this surah, 0 off. */
    fun setTimer(minutes: Int) {
        main.removeCallbacks(timerRun)
        Murottal.timerSurahEnd = minutes < 0
        Murottal.timerEnd = if (minutes > 0) System.currentTimeMillis() + minutes * 60_000L else 0
        if (minutes > 0) main.postDelayed(timerRun, minutes * 60_000L - FADE_MS)
    }

    private val timerRun = Runnable { fade() }

    /** The sound down over [FADE_MS], then paused; the timer is done. */
    private fun fade() {
        if (fading) return
        fading = true
        val steps = 10
        for (i in 1..steps) main.postDelayed({
            exo.volume = 1f - i / steps.toFloat()
            if (i == steps) {
                exo.pause(); exo.volume = 1f; fading = false
                Murottal.timerEnd = 0; Murottal.timerSurahEnd = false
            }
        }, i * FADE_MS / steps)
    }

    /** While playing: "at the end of this surah" fades out over the surah's last seconds. */
    private val ticker = object : Runnable {
        override fun run() {
            if (!exo.isPlaying) return
            val duration = exo.duration
            Murottal.audioProgress = if (duration > 0 && duration != C.TIME_UNSET) {
                (exo.currentPosition.toFloat() / duration).coerceIn(0f, 1f)
            } else 0f
            if (Murottal.timerSurahEnd && Murottal.surah > 0 && Murottal.pos.ayah == count(Murottal.surah) &&
                exo.duration != C.TIME_UNSET && exo.duration - exo.currentPosition < FADE_MS
            ) fade()
            main.postDelayed(this, 100)
        }
    }

    private fun focus(): Boolean {
        val f = focus ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build(),
            )
            // Any loss (a call, the adhan, another player): pause, and stay paused.
            .setOnAudioFocusChangeListener({ if (it < 0) pause() }, main)
            .build().also { focus = it }
        return getSystemService(AudioManager::class.java).requestAudioFocus(f) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    /** Stops, forgets the queue, and goes. */
    fun close() {
        main.removeCallbacksAndMessages(null)
        wanted.clear()
        exo.stop(); exo.clearMediaItems()
        Murottal.clear(); Murottal.save(this)
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        stopSelf()
    }

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val p = posOf(mediaItem) ?: return
            val before = Murottal.pos
            Murottal.pos = p
            Murottal.audioProgress = 0f
            Murottal.save(this@MurottalService)
            // Sleep timer at the end of the surah: the surah just ended, so stop here (at the next one's start).
            if (Murottal.timerSurahEnd && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && Murottal.queue.getOrNull(before.index)?.let { before.ayah == count(it) } == true) {
                exo.pause(); exo.volume = 1f; fading = false; Murottal.timerSurahEnd = false
            }
            main.post {
                // What has played leaves the player; previous is worked out from the queue, not from it.
                if (exo.currentMediaItemIndex > 0) exo.removeMediaItems(0, exo.currentMediaItemIndex)
                extend()
            }
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) {
                pendingSeekFraction?.let { fraction ->
                    val duration = exo.duration
                    if (duration > 0 && duration != C.TIME_UNSET) {
                        pendingSeekFraction = null
                        exo.seekTo(0, (duration * fraction).toLong().coerceIn(0L, duration))
                    }
                }
            }
            if (state != Player.STATE_ENDED) return
            // The player ran out: the next verse isn't on the phone yet (wait for it), or the queue is done.
            nextOf(Murottal.pos)?.let { go(it, true) } ?: exo.pause()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            Murottal.playing = playWhenReady || (waiting != null && waitingPlay)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) { Murottal.loading = false; main.removeCallbacks(ticker); main.post(ticker) }
        }

        override fun onPlayerError(error: PlaybackException) {
            exo.pause()
            Murottal.loading = false; Murottal.playing = false
            Murottal.message = getString(R.string.murottal_missing)
        }
    }

    override fun onCreate() {
        super.onCreate()
        exo = ExoPlayer.Builder(this)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), false)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        exo.addListener(listener)
        // Buttons from the notification, the lock screen and headsets: previous / next by verse, play after the queue's rules.
        val player = object : ForwardingPlayer(exo) {
            override fun play() = resume()
            override fun pause() = this@MurottalService.pause()
            override fun setPlayWhenReady(playWhenReady: Boolean) = if (playWhenReady) resume() else this@MurottalService.pause()
            override fun seekToNext() = next()
            override fun seekToNextMediaItem() = next()
            override fun seekToPrevious() = prev()
            override fun seekToPreviousMediaItem() = prev()
            override fun hasNextMediaItem() = Murottal.queue.isNotEmpty() && nextOf(Murottal.pos) != null
            override fun hasPreviousMediaItem() = Murottal.queue.isNotEmpty()
            override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon().addAll(*NAV.toIntArray()).build()
            override fun isCommandAvailable(command: Int) = command in NAV || super.isCommandAvailable(command)
        }
        val close = SessionCommand(CLOSE, Bundle.EMPTY)
        session = MediaSession.Builder(this, player)
            .setSessionActivity(
                PendingIntent.getActivity(this, 2, Intent(this, AppActivity::class.java).putExtra("murottal", true),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
            .setMediaButtonPreferences(
                listOf(CommandButton.Builder(CommandButton.ICON_UNDEFINED).setCustomIconResId(R.drawable.ic_close)
                    .setDisplayName(getString(R.string.murottal_close)).setSessionCommand(close).setSlots(CommandButton.SLOT_OVERFLOW).build()),
            )
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
                    MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon().add(close).build())
                        .build()

                override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
                    if (customCommand.customAction == CLOSE) close()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            })
            .build()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).setChannelId(CHANNEL).setChannelName(R.string.murottal_channel).build()
                .also { it.setSmallIcon(R.drawable.ic_quran) },
        )
        addSession(session)
        worker.isDaemon = true
        worker.start()
        instance = this
        Murottal.onVerse = { pause() }
        Murottal.onDeleted = { deleted(it) }
        val asked = pending.toList()
        pending.clear()
        asked.forEach { it(this) }
        // Woken without a command (a media button after a restart): the last place, paused.
        if (asked.isEmpty() && Murottal.queue.isNotEmpty() && exo.mediaItemCount == 0) go(Murottal.pos, false)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        instance = null
        Murottal.onVerse = null
        Murottal.onDeleted = null
        worker.interrupt()
        bulk.shutdownNow()
        main.removeCallbacksAndMessages(null)
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        session.release()
        exo.release()
        Murottal.playing = false; Murottal.loading = false; Murottal.queueDownload = null
        super.onDestroy()
    }

    companion object {
        @Volatile var instance: MurottalService? = null
        /** Commands that came before the service was up; run once it is. */
        val pending = mutableListOf<MurottalService.() -> Unit>()
        private const val CLOSE = "com.kitsuneeesan.ruju.MUROTTAL_CLOSE"
        private const val CHANNEL = "murottal"
        const val FADE_MS = 5000L
        private val NAV = setOf(
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, Player.COMMAND_PLAY_PAUSE,
        )
    }
}
