package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

/**
 * 工具执行层的几何类型。
 *
 * 坐标点、尺寸与矩形一律以纯数据表达，不依赖 Android 图形类型，使坐标换算、
 * 手势规划与目标判定可以在 JVM 单元测试中直接构造。
 *
 * @author Joker.X
 */

/**
 * 屏幕坐标点，单位为真实屏幕像素。
 *
 * @param x 横坐标
 * @param y 纵坐标
 * @author Joker.X
 */
internal data class AgentToolPoint(
    val x: Float,
    val y: Float,
)

/**
 * 二维尺寸。
 *
 * 用于描述整块屏幕与最近一次观察截图的像素尺寸。
 *
 * @param width 宽度
 * @param height 高度
 * @author Joker.X
 */
internal data class AgentToolSize(
    val width: Int,
    val height: Int,
) {

    /** 尺寸是否可用于换算。 */
    val valid: Boolean
        get() = width > 0 && height > 0
}

/**
 * 屏幕坐标矩形，右边界与下边界为开区间。
 *
 * @param left 左边界
 * @param top 上边界
 * @param right 右边界
 * @param bottom 下边界
 * @author Joker.X
 */
internal data class AgentToolBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {

    /** 矩形宽度。 */
    val width: Int
        get() = right - left

    /** 矩形高度。 */
    val height: Int
        get() = bottom - top

    /** 中心点横坐标。 */
    val centerX: Float
        get() = (left + right) / 2f

    /** 中心点纵坐标。 */
    val centerY: Float
        get() = (top + bottom) / 2f

    /** 矩形是否具备可交互范围。 */
    val valid: Boolean
        get() = width > 0 && height > 0

    /**
     * 把坐标点收拢到矩形内部。
     *
     * @param point 待收拢的坐标点
     * @return 落在矩形内部的坐标点
     * @author Joker.X
     */
    fun clamp(point: AgentToolPoint): AgentToolPoint = AgentToolPoint(
        x = point.x.coerceIn(left.toFloat(), (right - 1).coerceAtLeast(left).toFloat()),
        y = point.y.coerceIn(top.toFloat(), (bottom - 1).coerceAtLeast(top).toFloat()),
    )

    companion object {

        /**
         * 构造覆盖整个屏幕的矩形。
         *
         * @param size 屏幕尺寸
         * @return 屏幕矩形
         * @author Joker.X
         */
        fun ofSize(size: AgentToolSize): AgentToolBounds = AgentToolBounds(
            left = 0,
            top = 0,
            right = size.width,
            bottom = size.height,
        )
    }
}