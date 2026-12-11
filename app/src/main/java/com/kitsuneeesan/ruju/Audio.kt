package com.kitsuneeesan.ruju

import android.content.Context
import android.media.MediaPlayer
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Verse recitation from Quran Foundation's public audio host. Files are fetched only when the user asks and kept in the
 * app's private storage (never bundled or committed); the source needs no API credentials.
 */
object Audio {
    const val RECITER = "Alafasy"
    const val CREDIT = "Audio: Quran Foundation · Mishary Alafasy"

    fun url(n: Int, i: Int) = "https://verses.quran.com/$RECITER/mp3/%03d%03d.mp3".format(n, i)
    fun file(c: Context, n: Int, i: Int) = File(c.filesDir, "audio/$RECITER/%03d/%03d.mp3".format(n, i))
    fun ready(c: Context, n: Int, count: Int) = (1..count).all { file(c, n, it).length() > 0 }

    /**
     * Downloads the missing verses of surah [n]; [onProgress] gets the number of verses present. False if one failed.
     * Stops between verses when cancelled; what was fetched stays, so the next attempt resumes.
     */
    suspend fun download(c: Context, n: Int, verses: IntRange, onProgress: (Int) -> Unit): Boolean = withContext(Dispatchers.IO) {
        for (i in verses) {
            ensureActive()
            val f = file(c, n, i)
            if (f.length() == 0L) try {
                f.parentFile!!.mkdirs()
                val part = File(f.path + ".part")
                val http = URL(url(n, i)).openConnection() as HttpURLConnection
                try {
                    if (http.responseCode != 200) return@withContext false
                    http.inputStream.use { inp -> part.outputStream().use { inp.copyTo(it) } }
                } finally { http.disconnect() }
                if (!part.renameTo(f)) return@withContext false
            } catch (_: java.io.IOException) { return@withContext false }
            onProgress(i)
        }
        true
    }

    fun delete(c: Context, n: Int) { File(c.filesDir, "audio/$RECITER/%03d".format(n)).deleteRecursively() }

    private var player: MediaPlayer? = null

    fun stop() { player?.release(); player = null }

    /** Plays [f] from the start (stopping anything playing); [onDone] runs when it finishes or can't be played. */
    fun play(f: File, onDone: () -> Unit) {
        stop()
        try {
            player = MediaPlayer().apply {
                setDataSource(f.path)
                setOnCompletionListener { onDone() }
                setOnErrorListener { _, _, _ -> onDone(); true }
                prepare(); start()
            }
        } catch (_: Exception) { stop(); onDone() }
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
        Audio.play(Audio.file(c, surah, i + 1)) { if (chain && i < end) play(i + 1, true, end) else playing = -1 }
    }

    fun stop() { Audio.stop(); playing = -1 }
    fun delete() { stop(); Audio.delete(c, surah); ready = false }
}

/** A [SurahAudio] that lives as long as the calling screen; leaving it stops playback and any download. */
@Composable
fun rememberSurahAudio(surah: Int, count: Int): SurahAudio {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val audio = remember(surah, count) { SurahAudio(c, scope, surah, count) }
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
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = c.secondaryContainer)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledIconButton({ when { !a.ready -> a.download(); a.playing >= 0 -> a.stop(); else -> a.play(0, true) } },
                    Modifier.size(52.dp), enabled = !busy) {
                    if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
                    else Icon(painterResource(when { !a.ready -> R.drawable.ic_download; a.playing >= 0 -> R.drawable.ic_stop; else -> R.drawable.ic_play }),
                        stringResource(when { !a.ready -> R.string.audio_download; a.playing >= 0 -> R.string.audio_stop; else -> R.string.audio_play_all }))
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(stringResource(if (a.ready) R.string.audio_recitation else R.string.audio_listen), style = MaterialTheme.typography.titleMedium)
                    Text(
                        when {
                            a.failed -> stringResource(R.string.audio_failed)
                            busy -> stringResource(R.string.audio_downloading, a.progress, a.count)
                            !a.ready -> stringResource(R.string.audio_offline_hint, a.count)
                            a.playing >= 0 -> stringResource(R.string.audio_playing, a.playing + 1, a.count)
                            else -> stringResource(R.string.audio_ready, a.count)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (a.failed) c.error else c.onSecondaryContainer.copy(alpha = 0.75f),
                    )
                }
                if (a.ready) IconButton({ confirm = true }) { Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.audio_delete)) }
            }
            val done = when { busy -> a.progress.toFloat() / a.count; a.playing >= 0 -> (a.playing + 1f) / a.count; else -> null }
            if (done != null) LinearProgressIndicator({ done }, Modifier.fillMaxWidth().padding(top = 12.dp).height(4.dp).clip(RoundedCornerShape(2.dp)),
                trackColor = c.onSecondaryContainer.copy(alpha = 0.15f), drawStopIndicator = {})
            Text(Audio.CREDIT, style = MaterialTheme.typography.labelSmall, color = c.onSecondaryContainer.copy(alpha = 0.6f), modifier = Modifier.padding(top = 8.dp))
        }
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
fun VerseRunSound(n: Int, from: Int, count: Int) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val verses = from + 1..from + count
    var ready by remember(n, from) { mutableStateOf(verses.all { Audio.file(c, n, it).length() > 0 }) }
    var busy by remember(n, from) { mutableStateOf(false) }
    var playing by remember(n, from) { mutableIntStateOf(-1) }
    fun play(v: Int) { playing = v; Audio.play(Audio.file(c, n, v)) { if (v < verses.last) play(v + 1) else playing = -1 } }
    LaunchedEffect(n, from) { if (ready) play(verses.first) }
    DisposableEffect(n, from) { onDispose { Audio.stop() } }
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
