package com.joker.defthand.feature.ai.impl.runtime.voice

import android.os.SystemClock

/**
 * 本地停顿判定。
 *
 * 整段识别与系统识别没有服务端断句能力，按输入音量判定用户是否说完：音量持续低于阈值达到设定时长
 * 即触发一次结束回调。[disable] 在用户主动结束或服务端已断句后调用，避免重复触发。
 *
 * @param silenceMs 静音判定时长，单位毫秒
 * @param onSilence 判定为停顿时的回调
 * @author Joker.X
 */
internal class AiSpeechSilenceGate(
    private val silenceMs: Int,
    private val onSilence: () -> Unit,
) {

    /** 最近一次有效音量的时间点。 */
    private var activeAt = SystemClock.elapsedRealtime()

    /** 是否已触发或禁用。 */
    private var disabled = false

    /**
     * 输入一次音量。
     *
     * @param level 归一化音量，0 到 1
     * @author Joker.X
     */
    fun onLevel(level: Float) {
        if (disabled) return
        val now = SystemClock.elapsedRealtime()
        if (level >= THRESHOLD) {
            activeAt = now
            return
        }
        if (now - activeAt >= silenceMs) {
            disabled = true
            onSilence()
        }
    }

    /** 禁用判定。 */
    fun disable() {
        disabled = true
    }

    private companion object {

        /** 音量阈值，低于该值视为静音。 */
        const val THRESHOLD = 0.04f
    }
}
