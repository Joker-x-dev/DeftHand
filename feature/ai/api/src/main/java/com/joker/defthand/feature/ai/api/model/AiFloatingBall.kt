package com.joker.defthand.feature.ai.api.model

import androidx.compose.runtime.Immutable

/**
 * 悬浮球停靠的屏幕边缘。
 */
enum class AiFloatingBallSide {
    /** 屏幕左侧。 */
    LEFT,

    /** 屏幕右侧。 */
    RIGHT,
}

/**
 * 悬浮球停靠位置。
 *
 * 只记录边缘与竖直比例，屏幕旋转或分辨率变化后仍能还原到相对位置；
 * 竖直比例是球在安全可活动区域内的归一化位置，0 表示靠上、1 表示靠下。
 *
 * @param side 停靠边缘
 * @param verticalFraction 竖直比例
 * @author Joker.X
 */
@Immutable
data class AiFloatingBallPosition(
    val side: AiFloatingBallSide = AiFloatingBallSide.RIGHT,
    val verticalFraction: Float = DEFAULT_VERTICAL_FRACTION,
) {

    /**
     * 收敛非法比例值。
     *
     * 持久化内容可能来自旧版本或被外部改写，非有限值回退默认比例，其余收敛到 0..1。
     *
     * @return 收敛后的位置
     * @author Joker.X
     */
    fun normalized(): AiFloatingBallPosition = copy(
        verticalFraction = if (verticalFraction.isFinite()) {
            verticalFraction.coerceIn(0f, 1f)
        } else {
            DEFAULT_VERTICAL_FRACTION
        },
    )

    companion object {
        /** 默认竖直比例：屏幕中上部，避开底部手势区。 */
        const val DEFAULT_VERTICAL_FRACTION = 0.42f
    }
}
