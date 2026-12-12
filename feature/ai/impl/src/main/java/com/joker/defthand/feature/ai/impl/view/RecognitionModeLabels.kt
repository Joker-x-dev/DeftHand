package com.joker.defthand.feature.ai.impl.view

import androidx.annotation.StringRes
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.model.RecognitionMode

/**
 * 识别模式标题文案资源。
 *
 * @param mode 识别模式
 * @return 字符串资源 id
 * @author Joker.X
 */
@StringRes
internal fun recognitionModeTitle(mode: RecognitionMode): Int = when (mode) {
    RecognitionMode.AUTO -> AiRes.string.ai_recognition_auto
    RecognitionMode.NODE -> AiRes.string.ai_recognition_node
    RecognitionMode.VISION -> AiRes.string.ai_recognition_vision
}

/**
 * 识别模式说明文案资源。
 *
 * @param mode 识别模式
 * @return 字符串资源 id
 * @author Joker.X
 */
@StringRes
internal fun recognitionModeSummary(mode: RecognitionMode): Int = when (mode) {
    RecognitionMode.AUTO -> AiRes.string.ai_recognition_auto_summary
    RecognitionMode.NODE -> AiRes.string.ai_recognition_node_summary
    RecognitionMode.VISION -> AiRes.string.ai_recognition_vision_summary
}
