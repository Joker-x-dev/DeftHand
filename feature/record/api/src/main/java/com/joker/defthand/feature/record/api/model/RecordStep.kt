package com.joker.defthand.feature.record.api.model

import kotlinx.serialization.Serializable

/**
 * 录制步骤类型。
 *
 * 决定回放时使用的手势形态与录制时的采集来源。
 *
 * @author Joker.X
 */
@Serializable
enum class RecordStepType {
    /** 单击。 */
    CLICK,

    /** 长按。 */
    LONG_PRESS,

    /** 滑动。 */
    SWIPE,

    /** 文字输入。 */
    INPUT,

    /** 系统返回。 */
    BACK,
}

/**
 * 录制步骤。
 *
 * 坐标以屏幕百分比（0..1）保存，避免分辨率变化后回放落点偏移；
 * 起点用于点击、长按与滑动起点，终点仅滑动使用。
 *
 * @param type 步骤类型
 * @param startX 起点横坐标占屏幕宽度的比例
 * @param startY 起点纵坐标占屏幕高度的比例
 * @param endX 终点横坐标占屏幕宽度的比例
 * @param endY 终点纵坐标占屏幕高度的比例
 * @param durationMs 手势持续时长，长按与滑动使用
 * @param delayMs 距离上一个操作结束的等待时长，用于按时间轴原样回放
 * @param path 滑动完整路径（横纵百分比依次排列），为空时按起终点直线回放
 * @param text 输入的文字内容，仅文字输入使用
 * @author Joker.X
 */
@Serializable
data class RecordStep(
    val type: RecordStepType,
    val startX: Float,
    val startY: Float,
    val endX: Float = 0f,
    val endY: Float = 0f,
    val durationMs: Long = 0L,
    val delayMs: Long = 0L,
    val path: List<Float> = emptyList(),
    val text: String = "",
)
