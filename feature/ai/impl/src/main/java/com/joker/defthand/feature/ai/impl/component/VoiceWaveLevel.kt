package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlin.math.sqrt

/**
 * 语音波形使用的感知音量。
 *
 * 录音器输出的是线性 RMS，正常说话通常只占满量程的一小部分；开方压缩动态范围，
 * 使轻声音节也能驱动波形，同时保留静音与响亮语音之间的差距。
 *
 * @param level 录音器输出的归一化 RMS 音量，0 到 1
 * @return 适合驱动物理波形高度的感知音量，0 到 1
 */
internal fun perceivedVoiceLevel(level: Float): Float = sqrt(level.coerceIn(0f, 1f))

/**
 * 为语音波形提供带快起慢落的感知音量。
 *
 * 输入电平约每 200ms 更新一次；起音用短时收拢保证跟手，回落在帧间平滑衰减，
 * 只对外提供真实音频电平形成的包络，不额外注入固定幅度的动效。
 *
 * @param level 录音器输出的归一化 RMS 音量，0 到 1
 * @return 用于绘制柱高与光晕的平滑感知音量，0 到 1
 */
@Composable
internal fun rememberVoiceWaveLevel(level: Float): Float {
    val target = perceivedVoiceLevel(level)
    val envelope = remember { Animatable(0f) }
    LaunchedEffect(target) {
        val durationMillis = if (target >= envelope.value) {
            VOICE_WAVE_ATTACK_MILLIS
        } else {
            VOICE_WAVE_RELEASE_MILLIS
        }
        envelope.animateTo(target, tween(durationMillis = durationMillis))
    }
    return envelope.value
}

/** 波形起音收拢时间，保证音节开始时柱高及时抬起。 */
private const val VOICE_WAVE_ATTACK_MILLIS = 70

/** 波形回落时间，避免 200ms 采样间隔造成柱高跳变。 */
private const val VOICE_WAVE_RELEASE_MILLIS = 240
