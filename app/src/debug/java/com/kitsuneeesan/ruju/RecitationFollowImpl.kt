package com.kitsuneeesan.ruju

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import dev.tilawa.Passage
import dev.tilawa.SessionPolicy
import dev.tilawa.Tilawa
import dev.tilawa.TilawaEvent
import dev.tilawa.TilawaOptions
import dev.tilawa.TilawaSession
import dev.tilawa.WordRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.sqrt

/**
 * Debug-only on-device Quran recitation tracker backed by `dev.tilawa:tilawa-android` (ONNX Runtime).
 * Constrains matching strictly to the active Mushaf surah/passage ([Passage]) so it never jumps to other surahs.
 */
object RecitationFollow : RecitationFollower {
    override val supported = true

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(RecitationFollowState())
    override val state: StateFlow<RecitationFollowState> = _state.asStateFlow()

    @Volatile private var tilawa: Tilawa? = null
    @Volatile private var session: TilawaSession? = null
    private val _level = MutableStateFlow(0f)
    override val level: StateFlow<Float> = _level.asStateFlow()
    private var activeJob: Job? = null
    private var runToken = 0L

    override fun start(context: Context, targetSurah: Int, fromAyah: Int, toAyah: Int) {
        val appContext = context.applicationContext
        val maxAyah = Quran.COUNTS[(targetSurah - 1).coerceIn(0, Quran.COUNTS.lastIndex)]
        val startAyah = fromAyah.coerceIn(1, maxAyah)
        val endAyah = toAyah.coerceIn(startAyah, maxAyah)
        val token = ++runToken
        teardownActive()
        _state.value = RecitationFollowState(stage = FollowStage.PREPARING, progress = 0f)

        activeJob = scope.launch {
            try {
                val engine = tilawa ?: withContext(Dispatchers.IO) {
                    val fileTotals = ConcurrentHashMap<String, Pair<Long, Long>>()
                    Tilawa.create(
                        context = appContext,
                        options = TilawaOptions(
                            tier = "auto",
                            telemetry = false,
                            onProgress = { dp ->
                                if (runToken == token) {
                                    fileTotals[dp.key] = dp.loaded to dp.total
                                    val totalBytes = fileTotals.values.sumOf { it.second }.coerceAtLeast(1L)
                                    val loadedBytes = fileTotals.values.sumOf { it.first }
                                    val frac = (loadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    _state.value = _state.value.copy(
                                        stage = FollowStage.PREPARING,
                                        progress = frac,
                                        detail = dp.key,
                                    )
                                }
                            },
                        ),
                    ).also { tilawa = it }
                }
                if (runToken != token) return@launch

                // passageWindow keeps acoustic matching inside this surah/passage; declaredStart=false lets the user
                // begin from any visible ayah without failing on Bismillah or starting mid-page.
                val policy = SessionPolicy(
                    extra = mapOf(
                        "refinements" to mapOf(
                            "declaredStart" to false,
                            "passageWindow" to true,
                        ),
                    ),
                )
                val s = withContext(Dispatchers.IO) {
                    engine.startMemorization(Passage(targetSurah, startAyah, endAyah), policy)
                }
                if (runToken != token) {
                    withContext(NonCancellable + Dispatchers.IO) { runCatching { s.dispose() } }
                    return@launch
                }
                session = s

                fun WordRef?.inScreenPassage(): Boolean =
                    this != null && surah == targetSurah && ayah in startAyah..endAyah

                fun handle(event: TilawaEvent) {
                    if (runToken != token) return
                if (event is TilawaEvent.Position) {
                    val isLocked = event.state == "locked"
                    val heard = event.observed.filter { it.word.inScreenPassage() }.maxOfOrNull { it.word.word } ?: 0
                    if (heard > _state.value.heard) _state.value = _state.value.copy(heard = heard)
                    val ref = event.observed.firstOrNull { it.word.inScreenPassage() }?.word
                        ?: event.expected?.takeIf { it.inScreenPassage() }
                        ?: if (isLocked) event.hypotheses.firstOrNull { it.word.inScreenPassage() }?.word else null
                    if (ref != null) {
                        val prev = _state.value
                        val curPair = if (prev.activeSurah == ref.surah && prev.activeAyah != null && prev.activeWord != null) {
                            prev.activeAyah to prev.activeWord
                        } else null
                        val next = nextTrackedWord(curPair, ref.ayah to ref.word, locked = isLocked)
                        _state.value = prev.copy(
                            activeSurah = ref.surah,
                            activeAyah = next.first,
                            activeWord = next.second,
                            searching = !isLocked,
                        )
                    } else if (event.state == "searching") {
                        _state.value = _state.value.copy(searching = true)
                    }
                }
                }
                launch { s.events.collect { handle(it) } }

                // We record ourselves (same source and format as Tilawa's own Microphone) to also measure loudness.
                val recorder = openRecorder()
                val chunks = Channel<FloatArray>(Channel.UNLIMITED)  // so a slow model never stalls the mic
                launch(Dispatchers.IO) {
                    try {
                        recorder.startRecording()
                        val buffer = ShortArray(RATE / 10)
                        while (isActive) {
                            val n = recorder.read(buffer, 0, buffer.size)
                            if (n < 0) break
                            val pcm = FloatArray(n) { buffer[it] / 32768f }
                            chunks.trySend(pcm)
                            _level.value = loudness(pcm)
                        }
                    } finally {
                        chunks.close()
                        runCatching { recorder.stop() }
                        recorder.release()
                    }
                }
                // Handling an event twice (returned here and on the flow) is harmless: the cursor only moves forward.
                launch { for (pcm in chunks) withContext(Dispatchers.Default) { s.pushAudio(pcm, RATE) }.forEach { handle(it) } }
                _state.value = RecitationFollowState(stage = FollowStage.LISTENING)
            } catch (_: CancellationException) {
                // Normal stop/teardown.
            } catch (t: Throwable) {
                if (runToken == token) {
                    _state.value = RecitationFollowState(
                        stage = FollowStage.ERROR,
                        detail = t.localizedMessage ?: t::class.simpleName ?: "Tilawa error",
                    )
                }
            }
        }
    }

    override fun stop() {
        runToken++
        teardownActive()
        _state.value = RecitationFollowState()
    }

    private fun teardownActive() {
        val job = activeJob.also { activeJob = null }
        job?.cancel()
        _level.value = 0f
        val s = session.also { session = null }
        if (s != null) {
            scope.launch(NonCancellable + Dispatchers.IO) {
                job?.join()  // the recorder is released and no audio is in flight
                runCatching { s.dispose() }
            }
        }
    }

    @SuppressLint("MissingPermission")  // the Mushaf asks for RECORD_AUDIO before it calls start
    private fun openRecorder(): AudioRecord {
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val recorder = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE))
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            error("Could not open the microphone")
        }
        return recorder
    }

    private const val RATE = 16000
}

/** Root mean square of [pcm], curved so ordinary speech fills most of 0..1. */
private fun loudness(pcm: FloatArray): Float {
    var sum = 0f
    for (v in pcm) sum += v * v
    return if (pcm.isEmpty()) 0f else (sqrt(sqrt(sum / pcm.size)) * 3f - .25f).coerceIn(0f, 1f)
}
