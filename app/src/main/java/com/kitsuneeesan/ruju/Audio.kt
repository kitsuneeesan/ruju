package com.kitsuneeesan.ruju

import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import android.content.Context
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Reciters hosted on Quran Foundation's public audio CDN (`verses.quran.com/{folder}/mp3/...`). */
enum class Reciter(val id: String, val folder: String, val displayName: String) {
    ALAFASY("Alafasy", "Alafasy", "Mishary Rashid Alafasy"),
    ABDULBASET("AbdulBaset_Murattal", "AbdulBaset/Murattal", "AbdulBaset AbdulSamad · Murattal"),
    MINSHAWI("Minshawi_Murattal", "Minshawi/Murattal", "Mohamed Siddiq Al-Minshawi · Murattal"),
    SUDAIS("Sudais", "Sudais", "Abdur-Rahman As-Sudais"),
    SHURAYM("Shuraym", "Shuraym", "Sa'ud Ash-Shuraym"),
    SHATRI("Shatri", "Shatri", "Abu Bakr Al-Shatri"),
    RIFAI("Rifai", "Rifai", "Hani Ar-Rifai"),
}

/**
 * Verse recitation from Quran Foundation's public audio host. Files are fetched only when the user asks and kept in the
 * app's private storage (never bundled or committed); the source needs no API credentials.
 */
object Audio {
    var reciter by mutableStateOf(Reciter.ALAFASY); private set
    private var loaded = false

    private fun prefs(c: Context) = c.getSharedPreferences("murottal", Context.MODE_PRIVATE)

    fun restore(c: Context): Reciter {
        val id = prefs(c).getString("reciter", null)
        val r = Reciter.entries.firstOrNull { it.id == id } ?: Reciter.ALAFASY
        reciter = r
        loaded = true
        return r
    }

    fun reciter(c: Context): Reciter = if (loaded) reciter else restore(c)

    fun setReciter(c: Context, r: Reciter) {
        reciter = r
        loaded = true
        prefs(c).edit().putString("reciter", r.id).apply()
    }

    fun credit(c: Context) = "Audio: Quran Foundation · ${reciter(c).displayName}"

    fun url(c: Context, n: Int, i: Int) = "https://verses.quran.com/${reciter(c).folder}/mp3/%03d%03d.mp3".format(n, i)
    fun file(c: Context, n: Int, i: Int) = File(c.filesDir, "audio/${reciter(c).folder}/%03d/%03d.mp3".format(n, i))
    fun ready(c: Context, n: Int, count: Int) = (1..count).all { file(c, n, it).length() > 0 }

    /**
     * Downloads the missing verses of surah [n]; [onProgress] gets the number of verses present. False if one failed.
     * Stops between verses when cancelled; what was fetched stays, so the next attempt resumes.
     */
    suspend fun download(c: Context, n: Int, verses: IntRange, onProgress: (Int) -> Unit): Boolean = withContext(Dispatchers.IO) {
        for (i in verses) {
            ensureActive()
            val f = file(c, n, i)
            if (f.length() == 0L && !fetch(url(c, n, i), f)) return@withContext false
            onProgress(i)
        }
        true
    }

    /** Saves [url] to [f] through a .part file, so a broken download never passes for a saved one; false on any failure. Blocking. */
    fun fetch(url: String, f: File): Boolean {
        try {
            f.parentFile!!.mkdirs()
            val part = File(f.path + ".part")
            val http = URL(url).openConnection() as HttpURLConnection
            try {
                if (http.responseCode != 200) return false
                http.inputStream.use { inp -> part.outputStream().use { inp.copyTo(it) } }
            } finally { http.disconnect() }
            return part.renameTo(f)
        } catch (_: java.io.IOException) {
            return false
        }
    }

    fun delete(c: Context, n: Int) {
        File(c.filesDir, "audio/${reciter(c).folder}/%03d".format(n)).deleteRecursively()
        Murottal.onDeleted?.invoke(n)  // a queued surah shows ⇣ again; the one playing stops and says why
    }

    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null
    private val idleWaiters = mutableListOf<CancellableContinuation<Unit>>()
    /** Told when the verse playing is cut off (by another verse, a screen closing, or the murottal starting). */
    private var onStop: (() -> Unit)? = null

    private fun notifyIdle() {
        if (player != null || pending != null) return
        val waiters = idleWaiters.toList()
        idleWaiters.clear()
        waiters.forEach { if (it.isActive) it.resume(Unit) }
    }

    /** Suspends until any active clip or chained Iqro sequence finishes or is stopped. */
    suspend fun awaitIdle() {
        if (player == null && pending == null) return
        suspendCancellableCoroutine { cont ->
            idleWaiters += cont
            cont.invokeOnCancellation { idleWaiters -= cont }
        }
    }

    fun stop() {
        pending?.let(handler::removeCallbacks); pending = null
        player?.release(); player = null
        onStop?.also { onStop = null }?.invoke()
        notifyIdle()
    }

    /**
     * Plays [f] from the start (stopping anything playing); [onDone] runs when it finishes or can't be played, [onStop]
     * when it is cut off. One sound at a time in the whole app: the murottal pauses for it (and doesn't resume).
     */
    fun play(f: File, onDone: () -> Unit, onStop: () -> Unit = {}) {
        stop()
        Murottal.onVerse?.invoke()
        this.onStop = onStop
        try {
            player = MediaPlayer().apply {
                setDataSource(f.path)
                setOnCompletionListener {
                    player?.release(); player = null
                    this@Audio.onStop = null; onDone(); notifyIdle()
                }
                setOnErrorListener { _, _, _ ->
                    player?.release(); player = null
                    this@Audio.onStop = null; onDone(); notifyIdle(); true
                }
                prepare(); start()
            }
        } catch (_: Exception) { stop(); onDone() }
    }

    /** Plays bundled asset paths (relative to assets/, e.g. "iqro_audio/...") one after another with [gapMs] between chained clips. */
    fun playAssets(c: Context, paths: List<String>, gapMs: Long = 90L, onDone: () -> Unit = {}, onStop: () -> Unit = {}) {
        if (paths.isEmpty()) { onDone(); return }
        stop()
        Murottal.onVerse?.invoke()
        this.onStop = onStop
        fun startStep(idx: Int) {
            player?.release(); player = null
            try {
                val p = MediaPlayer()
                player = p
                c.assets.openFd(paths[idx]).use { afd ->
                    p.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                }
                p.setOnCompletionListener {
                    if (idx + 1 < paths.size) {
                        player?.release(); player = null
                        val next = Runnable { pending = null; startStep(idx + 1) }
                        pending = next
                        handler.postDelayed(next, gapMs)
                    } else {
                        player?.release(); player = null
                        this@Audio.onStop = null
                        onDone()
                        notifyIdle()
                    }
                }
                p.setOnErrorListener { _, _, _ ->
                    player?.release(); player = null
                    this@Audio.onStop = null; onDone(); notifyIdle(); true
                }
                p.prepare(); p.start()
            } catch (_: Exception) { stop(); onDone() }
        }
        startStep(0)
    }
}

private fun assetHashId(key: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
    return bytes.take(6).joinToString("") { "%02x".format(it) }
}

/** Bundled Iqro audio clips under assets/iqro_audio/, keyed by SHA-256 of "ar|read". */
object IqroAudio {
    @Volatile private var available: Set<String>? = null

    private fun assets(c: Context): Set<String> = available ?: synchronized(this) {
        available ?: (c.assets.list("iqro_audio")?.toSet().orEmpty()).also { available = it }
    }

    fun id(ar: String, read: String) = assetHashId("$ar|$read")

    /** Resolves an Iqro item to asset paths; multi-letter Book 1 runs chain the 29 single-letter clips. */
    fun files(c: Context, ar: String, read: String): List<String> {
        val set = assets(c)
        val single = "${id(ar, read)}.mp3"
        if (single in set) return listOf("iqro_audio/$single")
        if (' ' !in ar) return emptyList()
        val ars = ar.split(' ')
        val reads = read.split(' ')
        if (ars.size != reads.size) return emptyList()
        val names = ars.zip(reads).map { (a, r) -> "${id(a, r)}.mp3" }
        return if (names.all { it in set }) names.map { "iqro_audio/$it" } else emptyList()
    }

    fun has(c: Context, ar: String, read: String) = files(c, ar, read).isNotEmpty()

    fun play(c: Context, ar: String, read: String, onDone: () -> Unit = {}, onStop: () -> Unit = {}) {
        Audio.playAssets(c, files(c, ar, read), onDone = onDone, onStop = onStop)
    }

    fun has(c: Context, i: Item) = has(c, i.ar, i.read)

    /** [items] one after another, with a clear pause between them. */
    fun play(c: Context, items: List<Item>, onDone: () -> Unit = {}, onStop: () -> Unit = {}) =
        Audio.playAssets(c, items.flatMap { files(c, it.ar, it.read) }, if (items.size > 1) 380L else 90L, onDone, onStop)
}

/** Bundled prayer/wudhu/dzikir audio clips under assets/pray_audio/, keyed by SHA-256 of [arabic]. */
object PrayAudio {
    @Volatile private var available: Set<String>? = null

    private fun assets(c: Context): Set<String> = available ?: synchronized(this) {
        available ?: (c.assets.list("pray_audio")?.toSet().orEmpty()).also { available = it }
    }

    private fun path(c: Context, ar: String): String? {
        val name = "${assetHashId(ar)}.mp3"
        return if (name in assets(c)) "pray_audio/$name" else null
    }

    fun has(c: Context, ar: String) = ar.isNotEmpty() && path(c, ar) != null

    fun play(c: Context, ar: String, onDone: () -> Unit = {}, onStop: () -> Unit = {}) {
        path(c, ar)?.let { Audio.playAssets(c, listOf(it), onDone = onDone, onStop = onStop) } ?: onDone()
    }
}

/** One surah's recitation on a screen: whether it is downloaded, download progress, and which verse is playing. */
class SurahAudio(private val c: Context, private val scope: CoroutineScope, private val surah: Int, val count: Int) {
    var ready by mutableStateOf(Audio.ready(c, surah, count)); private set
    var progress by mutableIntStateOf(-1); private set  // -1 idle, else verses downloaded
    var failed by mutableStateOf(false); private set
    var playing by mutableIntStateOf(-1); private set  // verse index, -1 when quiet

    fun download() {
        failed = false; progress = 0
        scope.launch {
            try { if (Audio.download(c, surah, 1..count) { progress = it }) ready = true else failed = true } finally { progress = -1 }
        }
    }

    /** Plays verse [i]; with [chain] it carries on through the following verses, up to verse index [end]. */
    fun play(i: Int, chain: Boolean, end: Int = count - 1) {
        playing = i
        Audio.play(Audio.file(c, surah, i + 1), { if (chain && i < end) play(i + 1, true, end) else playing = -1 }, { if (playing == i) playing = -1 })
    }

    fun stop() { Audio.stop(); playing = -1 }
    fun delete() { stop(); Audio.delete(c, surah); ready = false }
}

/** A [SurahAudio] that lives as long as the calling screen; leaving it stops playback and any download. */
@Composable
fun rememberSurahAudio(surah: Int, count: Int): SurahAudio {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val reciter = Audio.reciter
    val audio = remember(surah, count, reciter) { SurahAudio(c, scope, surah, count) }
    DisposableEffect(audio) { onDispose { audio.stop() } }
    return audio
}

/**
 * The surah's recitation as a small player card: one round button (download, then play all / stop), what is happening,
 * delete (asks first), a thin bar for download or verse progress, and the credit the audio's terms ask for.
 */
@Composable
fun AudioControls(a: SurahAudio, modifier: Modifier = Modifier) {
    var confirm by remember { mutableStateOf(false) }
    val busy = a.progress >= 0
    val c = MaterialTheme.colorScheme
    // Flat and quiet: one row (play or download, a line of status, delete), a hairline of progress, and the credit.
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton({ when { !a.ready -> a.download(); a.playing >= 0 -> a.stop(); else -> a.play(0, true) } }, Modifier.size(40.dp), enabled = !busy) {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(painterResource(when { !a.ready -> R.drawable.ic_download; a.playing >= 0 -> R.drawable.ic_stop; else -> R.drawable.ic_play }),
                    stringResource(when { !a.ready -> R.string.audio_download; a.playing >= 0 -> R.string.audio_stop; else -> R.string.audio_play_all }), Modifier.size(20.dp))
            }
            Text(
                when {
                    a.failed -> stringResource(R.string.audio_failed)
                    busy -> stringResource(R.string.audio_downloading, a.progress, a.count)
                    !a.ready -> stringResource(R.string.audio_offline_hint, a.count)
                    a.playing >= 0 -> stringResource(R.string.audio_playing, a.playing + 1, a.count)
                    else -> stringResource(R.string.audio_ready, a.count)
                },
                Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.bodySmall,
                color = if (a.failed) c.error else c.onSurfaceVariant,
            )
            if (a.ready) IconButton({ confirm = true }, Modifier.size(40.dp)) { Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.audio_delete), Modifier.size(20.dp), tint = c.onSurfaceVariant) }
        }
        val done = when { busy -> a.progress.toFloat() / a.count; a.playing >= 0 -> (a.playing + 1f) / a.count; else -> null }
        if (done != null) LinearProgressIndicator({ done }, Modifier.fillMaxWidth().padding(top = 8.dp).height(2.dp), drawStopIndicator = {})
        Text(Audio.credit(LocalContext.current), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant.copy(alpha = 0.7f))
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        confirmButton = { TextButton({ confirm = false; a.delete() }) { Text(stringResource(R.string.audio_delete)) } },
        dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.audio_cancel)) } },
        text = { Text(stringResource(R.string.audio_delete_confirm)) },
    )
}

/**
 * Beside a run of [count] verses of surah [n] starting at index [from]: plays them through as it appears when they are
 * on the phone (▶/■ to replay or stop); otherwise a download button that saves just those verses, then plays them.
 */
@Composable
fun VerseRunSound(n: Int, from: Int, count: Int, autoPlay: Boolean = true) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val reciter = Audio.reciter
    val verses = from + 1..from + count
    var ready by remember(n, from, count, reciter) { mutableStateOf(verses.all { Audio.file(c, n, it).length() > 0 }) }
    var busy by remember(n, from, count, reciter) { mutableStateOf(false) }
    var playing by remember(n, from, count, reciter) { mutableIntStateOf(-1) }
    fun play(v: Int) { playing = v; Audio.play(Audio.file(c, n, v), { if (v < verses.last) play(v + 1) else playing = -1 }, { if (playing == v) playing = -1 }) }
    LaunchedEffect(n, from, count, reciter) { if (autoPlay && ready) play(verses.first) }
    DisposableEffect(n, from, count, reciter) { onDispose { Audio.stop() } }
    when {
        ready -> IconButton({ if (playing >= 0) { Audio.stop(); playing = -1 } else play(verses.first) }) {
            Icon(painterResource(if (playing >= 0) R.drawable.ic_stop else R.drawable.ic_play),
                stringResource(if (playing >= 0) R.string.audio_stop else R.string.audio_play_verse), tint = MaterialTheme.colorScheme.primary)
        }
        busy -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        else -> IconButton({
            busy = true
            scope.launch { try { if (Audio.download(c, n, verses) {}) { ready = true; play(verses.first) } } finally { busy = false } }
        }) { Icon(painterResource(R.drawable.ic_download), stringResource(R.string.audio_download), tint = MaterialTheme.colorScheme.primary) }
    }
}

/** Beside a verse: plays it (or stops it); downloads the surah first when it is not on the phone yet. */
@Composable
fun VerseSound(a: SurahAudio, i: Int) {
    when {
        a.ready -> IconButton({ if (a.playing == i) a.stop() else a.play(i, false) }) {
            Icon(painterResource(if (a.playing == i) R.drawable.ic_stop else R.drawable.ic_play),
                stringResource(if (a.playing == i) R.string.audio_stop else R.string.audio_play_verse), tint = MaterialTheme.colorScheme.primary)
        }
        a.progress >= 0 -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        else -> IconButton({ a.download() }) {
            Icon(painterResource(R.drawable.ic_download), stringResource(R.string.audio_download), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/** ▶ for verse [i] once the surah is downloaded, ■ while it plays; [chain] carries on to the following verses. */
@Composable
fun PlayButton(a: SurahAudio, i: Int, chain: Boolean) {
    if (a.ready) IconButton({ if (a.playing == i) a.stop() else a.play(i, chain) }) {
        Icon(painterResource(if (a.playing == i) R.drawable.ic_stop else R.drawable.ic_play),
            stringResource(if (a.playing == i) R.string.audio_stop else R.string.audio_play_verse), tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun AssetSound(key: Any, ready: Boolean, play: (onDone: () -> Unit, onStop: () -> Unit) -> Unit, modifier: Modifier = Modifier, auto: Boolean = false, icon: Dp = 24.dp) {
    if (!ready) return
    var playing by remember(key) { mutableStateOf(false) }
    if (auto) LaunchedEffect(key) { playing = true; play({ playing = false }, { playing = false }) }
    DisposableEffect(key) { onDispose { if (playing) Audio.stop() } }
    IconButton({
        if (playing) { Audio.stop(); playing = false }
        else { playing = true; play({ playing = false }, { playing = false }) }
    }, modifier) {
        Icon(painterResource(if (playing) R.drawable.ic_stop else R.drawable.ic_play),
            stringResource(if (playing) R.string.audio_stop else R.string.audio_play_verse), Modifier.size(icon), tint = MaterialTheme.colorScheme.primary)
    }
}

/** The big round button of a question by ear: [items] one after another, by themselves at first when [auto]. */
@Composable
fun IqroSounds(items: List<Item>, size: Dp = 84.dp, auto: Boolean = true) {
    val c = LocalContext.current
    AssetSound(items, true, { onDone, onStop -> IqroAudio.play(c, items, onDone, onStop) },
        Modifier.size(size).background(MaterialTheme.colorScheme.primary.copy(alpha = .12f), CircleShape), auto, size * .4f)
}

/** Play/stop button for a bundled Iqro clip (or chained Book 1 syllable run); renders nothing if audio isn't bundled yet. */
@Composable
fun IqroSound(ar: String, read: String, modifier: Modifier = Modifier) {
    val c = LocalContext.current
    val ready = remember(ar, read) { IqroAudio.has(c, ar, read) }
    AssetSound(ar to read, ready, { onDone, onStop -> IqroAudio.play(c, ar, read, onDone, onStop) }, modifier)
}

/** Play/stop button for a bundled prayer/wudhu/dzikir clip; renders nothing if audio isn't bundled. */
@Composable
fun PraySound(ar: String, modifier: Modifier = Modifier) {
    val c = LocalContext.current
    val ready = remember(ar) { PrayAudio.has(c, ar) }
    AssetSound(ar, ready, { onDone, onStop -> PrayAudio.play(c, ar, onDone, onStop) }, modifier)
}
