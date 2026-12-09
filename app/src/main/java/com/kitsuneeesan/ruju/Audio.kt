package com.kitsuneeesan.ruju

import android.content.Context
import android.media.MediaPlayer
import kotlinx.coroutines.Dispatchers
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

    /** Downloads the missing verses of surah [n]; [onProgress] gets the number of verses present. False if one failed. */
    suspend fun download(c: Context, n: Int, count: Int, onProgress: (Int) -> Unit): Boolean = withContext(Dispatchers.IO) {
        for (i in 1..count) {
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
