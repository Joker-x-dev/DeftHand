package com.joker.defthand.feature.ai.api.model

import kotlinx.serialization.Serializable

/**
 * 识别模式。
 *
 * 决定 AI 如何感知当前界面：无障碍节点树、截图视觉，或两者按顺序结合。
 *
 * @author Joker.X
 */
@Serializable
enum class RecognitionMode {
    /** 综合：节点优先，节点不足时自动改用视觉兜底。 */
    AUTO,

    /** 节点：只用无障碍节点树，不截图。 */
    NODE,

    /** 视觉：只用截图识别，不读节点树。 */
    VISION,
}