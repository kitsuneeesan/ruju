package com.kitsuneeesan.ruju

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.random.Random

/** How the murottal repeats: not at all (it stops at the end of the queue), the whole queue, or the surah being played. */
enum class Repeat { OFF, QUEUE, SURAH }

/** A place in the murottal queue: the surah at [index] of the queue, at verse [ayah] (0 = the basmala before it). */
data class Pos(val index: Int, val ayah: Int)

/**
 * The murottal queue, worked out without Android: what comes after or before, verse by verse and surah by surah, with
 * the basmala before every surah but Al-Fatihah (whose first verse it is) and At-Tawbah, repeat and shuffle, and, when
 * asked, surahs not fully on the phone left out ([playable]).
 */
object MurottalQueue {
    /** Before more than this of a verse has played, "previous" goes to the verse before; after, it starts this one again. */
    const val RESTART_MS = 3000L

    fun hasBasmala(surah: Int, on: Boolean) = on && surah != 1 && surah != 9

    /** Where a surah starts: its basmala, or verse 1. */
    fun first(surah: Int, basmala: Boolean) = if (hasBasmala(surah, basmala)) 0 else 1

    /** The start of the next playable surah after [index]; with [wrap], round again from the start of the queue. */
    fun nextSurah(queue: List<Int>, index: Int, wrap: Boolean, basmala: Boolean, playable: (Int) -> Boolean = { true }): Pos? {
        val order = (index + 1 until queue.size) + if (wrap) (0..index.coerceAtMost(queue.lastIndex)) else IntRange.EMPTY
        return order.firstOrNull { playable(queue[it]) }?.let { Pos(it, first(queue[it], basmala)) }
    }

    /** The start of the previous playable surah, or of this one at the start of the queue. */
    fun prevSurah(queue: List<Int>, index: Int, basmala: Boolean, playable: (Int) -> Boolean = { true }): Pos =
        (index - 1 downTo 0).firstOrNull { playable(queue[it]) }?.let { Pos(it, first(queue[it], basmala)) } ?: Pos(index, first(queue[index], basmala))

    /** What plays after [p]: the next verse, else (by [repeat]) this surah again, the next surah, or the queue again; null at the end. */
    fun next(queue: List<Int>, p: Pos, repeat: Repeat, basmala: Boolean, count: (Int) -> Int, playable: (Int) -> Boolean = { true }): Pos? {
        val s = queue.getOrNull(p.index) ?: return null
        if (p.ayah < count(s)) return Pos(p.index, p.ayah + 1)
        if (repeat == Repeat.SURAH) return Pos(p.index, first(s, basmala))
        return nextSurah(queue, p.index, repeat == Repeat.QUEUE, basmala, playable)
    }

    /** The verse before [p], or the previous surah's last verse at a surah's start; null at the very start of the queue. */
    fun prev(queue: List<Int>, p: Pos, basmala: Boolean, count: (Int) -> Int, playable: (Int) -> Boolean = { true }): Pos? {
        val s = queue.getOrNull(p.index) ?: return null
        if (p.ayah > first(s, basmala)) return Pos(p.index, p.ayah - 1)
        val i = (p.index - 1 downTo 0).firstOrNull { playable(queue[it]) } ?: return null
        return Pos(i, count(queue[i]))
    }

    /** "Previous" pressed [playedMs] into [p]: start it again after [RESTART_MS], else the verse before (or [p] itself at the start). */
    fun back(queue: List<Int>, p: Pos, playedMs: Long, basmala: Boolean, count: (Int) -> Int, playable: (Int) -> Boolean = { true }): Pos =
        if (playedMs > RESTART_MS) p else prev(queue, p, basmala, count, playable) ?: p

    /** The verses from [p] worth having on the phone: the rest of its surah, then the first [ahead] of what follows. */
    fun upcoming(queue: List<Int>, p: Pos, repeat: Repeat, basmala: Boolean, count: (Int) -> Int, playable: (Int) -> Boolean = { true }, ahead: Int = 3): List<Pos> {
        val out = mutableListOf<Pos>()
        var q: Pos? = p
        while (q != null && q.index == p.index && q !in out) { out += q; q = next(queue, q, repeat, basmala, count, playable) }
        var k = 0
        while (q != null && k < ahead && q !in out) { out += q; k++; q = next(queue, q, repeat, basmala, count, playable) }
        return out
    }

    /** [queue] shuffled, except that the surah at [index] keeps its place. */
    fun shuffle(queue: List<Int>, index: Int, rnd: Random = Random.Default): List<Int> {
        val others = queue.filterIndexed { i, _ -> i != index }.shuffled(rnd)
        return others.take(index) + queue[index] + others.drop(index)
    }

    /** What is kept between runs, as prefs entries. */
    data class Saved(val queue: List<Int>, val original: List<Int>?, val name: String, val pos: Pos, val repeat: Repeat, val shuffle: Boolean)

    fun toPrefs(s: Saved): Map<String, String> = mapOf(
        "queue" to s.queue.joinToString(","), "original" to s.original?.joinToString(",").orEmpty(), "name" to s.name,
        "index" to "${s.pos.index}", "ayah" to "${s.pos.ayah}", "repeat" to s.repeat.name, "shuffle" to "${s.shuffle}",
    )

    fun fromPrefs(m: Map<String, String?>): Saved? {
        val queue = m["queue"].orEmpty().split(",").mapNotNull { it.toIntOrNull() }.filter { it in 1..114 }
        if (queue.isEmpty()) return null
        val index = (m["index"]?.toIntOrNull() ?: 0).coerceIn(0, queue.lastIndex)
        return Saved(
            queue, m["original"].orEmpty().split(",").mapNotNull { it.toIntOrNull() }.takeIf { it.isNotEmpty() }, m["name"].orEmpty(),
            Pos(index, (m["ayah"]?.toIntOrNull() ?: 1).coerceIn(0, Quran.COUNTS[queue[index] - 1])),
            Repeat.entries.firstOrNull { it.name == m["repeat"] } ?: Repeat.OFF, m["shuffle"] == "true",
        )
    }
}

/**
 * The murottal as the app sees it: the queue and where it is, the player's state and its settings (Compose state, set
 * on the main thread by [MurottalService] or by these commands), kept in prefs "murottal" so it comes back, paused,
 * after the app is opened again. Commands that play go to the service, starting it when needed.
 */
object Murottal {
    var queue by mutableStateOf(emptyList<Int>()); internal set
    internal var original: List<Int>? = null
    var name by mutableStateOf(""); internal set
    var pos by mutableStateOf(Pos(0, 1)); internal set
    var repeat by mutableStateOf(Repeat.OFF); internal set
    var shuffle by mutableStateOf(false); internal set
    var playing by mutableStateOf(false); internal set
    /** Playback position within the current verse, from 0 to 1. */
    var audioProgress by mutableFloatStateOf(0f); internal set
    /** Waiting for the next verse to download. */
    var loading by mutableStateOf(false); internal set
    /** Why it stopped (a verse not on the phone, no Wi-Fi), shown until it plays again. */
    var message by mutableStateOf<String?>(null); internal set
    /** Sleep timer: when it stops (epoch ms, 0 = off), or at the end of the surah. */
    var timerEnd by mutableLongStateOf(0L); internal set
    var timerSurahEnd by mutableStateOf(false); internal set
    /** "Download queue" progress (done, total) while it runs. */
    var queueDownload by mutableStateOf<Pair<Int, Int>?>(null); internal set

    var basmala by mutableStateOf(true); private set
    var wifiOnly by mutableStateOf(false); private set
    var onlyDownloaded by mutableStateOf(false); private set
    var showText by mutableStateOf(true); private set

    /** Verse audio elsewhere in the app is about to play: the murottal pauses (set while the service runs). */
    internal var onVerse: (() -> Unit)? = null

    /** A surah's audio was deleted (set while the service runs). */
    internal var onDeleted: ((Int) -> Unit)? = null

    val surah get() = queue.getOrNull(pos.index) ?: 0

    private fun prefs(c: Context) = c.getSharedPreferences("murottal", Context.MODE_PRIVATE)

    /** The queue and settings as they were left, once per process (the service may already hold a newer one). */
    fun restore(c: Context) {
        val p = prefs(c)
        basmala = p.getBoolean("basmala", true); wifiOnly = p.getBoolean("wifi_only", false)
        onlyDownloaded = p.getBoolean("only_downloaded", false); showText = p.getBoolean("show_text", true)
        if (queue.isNotEmpty()) return
        val s = MurottalQueue.fromPrefs(p.all.mapValues { it.value?.toString() }) ?: return
        queue = s.queue; original = s.original; name = s.name; pos = s.pos; repeat = s.repeat; shuffle = s.shuffle
    }

    internal fun save(c: Context) {
        val e = prefs(c).edit()
        if (queue.isEmpty()) listOf("queue", "original", "name", "index", "ayah", "repeat", "shuffle").forEach(e::remove)
        else MurottalQueue.toPrefs(MurottalQueue.Saved(queue, original, name, pos, repeat, shuffle)).forEach { (k, v) -> e.putString(k, v) }
        e.apply()
    }

    fun setBasmala(c: Context, on: Boolean) { basmala = on; prefs(c).edit().putBoolean("basmala", on).apply() }
    fun setWifiOnly(c: Context, on: Boolean) { wifiOnly = on; prefs(c).edit().putBoolean("wifi_only", on).apply() }
    fun setOnlyDownloaded(c: Context, on: Boolean) { onlyDownloaded = on; prefs(c).edit().putBoolean("only_downloaded", on).apply() }
    fun setShowText(c: Context, on: Boolean) { showText = on; prefs(c).edit().putBoolean("show_text", on).apply() }

    /** Runs [block] on the service, starting it first if it isn't running. */
    private fun service(c: Context, block: MurottalService.() -> Unit) {
        MurottalService.instance?.let { it.block(); return }
        MurottalService.pending += block
        c.startService(Intent(c, MurottalService::class.java))
    }

    /** Plays [surahs] (called [title]) from surah [index], at [ayah] or its start. */
    fun play(c: Context, surahs: List<Int>, title: String, index: Int = 0, ayah: Int? = null) {
        if (surahs.isEmpty()) return
        queue = surahs; original = null; shuffle = false; name = title
        val i = index.coerceIn(0, surahs.lastIndex)
        val start = MurottalQueue.first(surahs[i], basmala)
        service(c) { go(Pos(i, (ayah ?: start).coerceIn(start, Quran.COUNTS[surahs[i] - 1])), true) }
    }

    /** Plays the surah at [index] of the queue from its start. */
    fun playAt(c: Context, index: Int) {
        if (index !in queue.indices) return
        val start = MurottalQueue.first(queue[index], basmala)
        service(c) { go(Pos(index, start), true) }
    }

    /** [surah] straight after the one playing (or played now when nothing is queued). */
    fun playNext(c: Context, surah: Int, title: String) {
        if (queue.isEmpty()) return play(c, listOf(surah), title)
        queue = queue.toMutableList().apply { add(pos.index + 1, surah) }
        original = original?.plus(surah)
        changed(c)
    }

    /** [surah] at the end of the queue (a new queue, paused, when nothing is queued). */
    fun add(c: Context, surah: Int, title: String) {
        if (queue.isEmpty()) { queue = listOf(surah); name = title; pos = Pos(0, MurottalQueue.first(surah, basmala)); original = null; shuffle = false }
        else { queue = queue + surah; original = original?.plus(surah) }
        changed(c)
    }

    /** Takes the surah at [index] out of the queue; taking out the one playing moves on to the next. */
    fun remove(c: Context, index: Int) {
        if (index !in queue.indices) return
        if (queue.size == 1) return close(c)
        val playingIt = index == pos.index
        val gone = queue[index]
        queue = queue.filterIndexed { i, _ -> i != index }
        original = original?.let { o -> o.indexOf(gone).let { k -> if (k >= 0) o.filterIndexed { i, _ -> i != k } else o } }
        if (playingIt) {
            val i = index.coerceAtMost(queue.lastIndex)
            pos = Pos(i, MurottalQueue.first(queue[i], basmala))
            MurottalService.instance?.go(pos, playing) ?: save(c)
        } else {
            if (index < pos.index) pos = pos.copy(index = pos.index - 1)
            changed(c)
        }
    }

    /** Moves the surah at [from] to [to] in the queue. */
    fun move(c: Context, from: Int, to: Int) {
        if (from == to || from !in queue.indices || to !in queue.indices) return
        val list = queue.toMutableList().apply { add(to, removeAt(from)) }
        val newIndex = when (pos.index) {
            from -> to
            in (minOf(from, to)..maxOf(from, to)) -> if (from < to) pos.index - 1 else pos.index + 1
            else -> pos.index
        }
        queue = list
        pos = pos.copy(index = newIndex)
        changed(c)
    }

    /** Off → repeat the queue → repeat this surah → off. */
    fun cycleRepeat(c: Context) {
        repeat = Repeat.entries[(repeat.ordinal + 1) % Repeat.entries.size]
        changed(c)
    }

    /** Shuffles the order of the surahs (the one playing keeps its place), or puts it back. */
    fun toggleShuffle(c: Context) {
        if (queue.isEmpty()) return
        val current = queue[pos.index]
        if (!shuffle) {
            original = queue
            queue = MurottalQueue.shuffle(queue, pos.index)
            shuffle = true
        } else {
            val back = original ?: queue
            queue = back
            pos = pos.copy(index = back.indexOf(current).coerceAtLeast(0))
            original = null
            shuffle = false
        }
        changed(c)
    }

    private fun changed(c: Context) {
        save(c)
        MurottalService.instance?.queueChanged()
    }

    fun toggle(c: Context) = service(c) { if (exoPlaying()) pause() else resume() }
    fun next(c: Context) = service(c) { next() }
    fun prev(c: Context) = service(c) { prev() }
    fun nextSurah(c: Context) = service(c) { nextSurah() }
    fun prevSurah(c: Context) = service(c) { prevSurah() }
    fun seekAyah(c: Context, ayah: Int) = service(c) { go(pos.copy(ayah = ayah), exoPlaying() || loading) }
    fun seekPosition(c: Context, ayah: Int, fraction: Float) = service(c) { go(pos.copy(ayah = ayah), exoPlaying() || loading, fraction) }
    /** Sleep timer: [minutes] from now, -1 for the end of this surah, 0 off. */
    fun timer(c: Context, minutes: Int) = service(c) { setTimer(minutes) }
    fun downloadQueue(c: Context) = service(c) { downloadQueue() }

    /** Stops and empties the queue (nothing comes back next time). */
    fun close(c: Context) {
        MurottalService.instance?.close() ?: run { clear(); save(c) }
    }

    internal fun clear() {
        queue = emptyList(); original = null; name = ""; pos = Pos(0, 1); shuffle = false
        playing = false; audioProgress = 0f; loading = false; message = null; timerEnd = 0; timerSurahEnd = false; queueDownload = null
    }
}
