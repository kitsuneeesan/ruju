package com.kitsuneeesan.ruju

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** No-op recitation follower for release builds (keeps closed-testing releases free of mic permissions & ONNX). */
object RecitationFollow : RecitationFollower {
    override val supported = false
    override val state: StateFlow<RecitationFollowState> = MutableStateFlow(RecitationFollowState())
    override val level: StateFlow<Float> = MutableStateFlow(0f)
    override fun start(context: Context, targetSurah: Int, fromAyah: Int, toAyah: Int) = Unit
    override fun stop() = Unit
}
