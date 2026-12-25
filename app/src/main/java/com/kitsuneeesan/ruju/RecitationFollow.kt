package com.kitsuneeesan.ruju

import android.content.Context
import kotlinx.coroutines.flow.StateFlow

enum class FollowStage { IDLE, PREPARING, LISTENING, ERROR }

/** Live recitation tracking state shown above the Mushaf while Tilawa listens. */
data class RecitationFollowState(
    val stage: FollowStage = FollowStage.IDLE,
    val progress: Float = 0f,
    val activeSurah: Int? = null,
    val activeAyah: Int? = null,   // 1-based
    val activeWord: Int? = null,   // 1-based
    val heard: Int = 0,            // furthest word of the passage's verse actually heard (never the expected next one)
    val searching: Boolean = false,
    val detail: String? = null,
)

/**
 * Smooths live tracking cursor updates: accepts forward progress immediately, allows intentional repeats when
 * [locked] jumps cleanly back (by 2+ words or across ayahs), and suppresses noisy 1-word backward jitter.
 */
internal fun nextTrackedWord(
    current: Pair<Int, Int>?,
    candidate: Pair<Int, Int>,
    locked: Boolean,
): Pair<Int, Int> {
    if (current == null) return candidate
    val (curAyah, curWord) = current
    val (newAyah, newWord) = candidate
    if (newAyah > curAyah || (newAyah == curAyah && newWord >= curWord)) return candidate
    val backJump = if (newAyah < curAyah) 10 else (curWord - newWord)
    return if (locked && backJump >= 2) candidate else current
}

interface RecitationFollower {
    val supported: Boolean
    val state: StateFlow<RecitationFollowState>
    /** Microphone loudness, 0..1, for the waveform. */
    val level: StateFlow<Float>
    fun start(
        context: Context,
        targetSurah: Int,
        fromAyah: Int = 1,
        toAyah: Int = Quran.COUNTS[(targetSurah - 1).coerceIn(0, Quran.COUNTS.lastIndex)],
    )
    fun stop()
}
