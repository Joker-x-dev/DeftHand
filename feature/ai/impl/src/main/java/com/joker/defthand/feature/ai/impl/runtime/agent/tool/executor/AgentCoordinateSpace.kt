package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 坐标空间。
 *
 * 取值与工具 Schema 的 coordinate_space 枚举一一对应：normalized 为 0 到 999 的屏幕比例，
 * screen 为真实屏幕像素，screenshot 为最近一次观察附图的原始像素。
 *
 * @author Joker.X
 */
@Serializable
internal enum class AgentCoordinateSpace {

    /** 0 到 999 的屏幕比例，按整块屏幕换算。 */
    @SerialName("normalized")
    NORMALIZED,

    /** 真实屏幕像素。 */
    @SerialName("screen")
    SCREEN,

    /** 最近一次观察附图的原始像素。 */
    @SerialName("screenshot")
    SCREENSHOT,
}

/**
 * 坐标换算结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentCoordinateOutcome {

    /**
     * 换算完成。
     *
     * @param point 屏幕像素坐标
     * @author Joker.X
     */
    data class Resolved(val point: AgentToolPoint) : AgentCoordinateOutcome

    /**
     * 换算失败。
     *
     * @param code 失败原因码，取值见 [AgentToolErrorCodes]
     * @param message 面向模型的失败说明
     * @author Joker.X
     */
    data class Rejected(
        val code: String,
        val message: String,
    ) : AgentCoordinateOutcome
}

/**
 * 坐标空间换算器。
 *
 * 三种坐标空间分别换算并统一收拢到屏幕像素范围：normalized 以 0 到 999 的满量程映射到
 * 屏幕两端，screen 直接采用真实像素，screenshot 先按附图尺寸还原到屏幕像素。
 *
 * @param screen 当前屏幕尺寸
 * @throws IllegalArgumentException 屏幕尺寸不可用时
 * @author Joker.X
 */
internal class AgentCoordinateMapper(private val screen: AgentToolSize) {

    init {
        require(screen.valid) { "屏幕尺寸不可用：宽 " + screen.width + "，高 " + screen.height }
    }

    /**
     * 换算坐标。
     *
     * @param x 水平坐标
     * @param y 垂直坐标
     * @param space 坐标空间
     * @param screenshot 最近一次观察附图的像素尺寸，坐标空间为 screenshot 时必需
     * @return 换算结果
     * @author Joker.X
     */
    fun map(
        x: Int,
        y: Int,
        space: AgentCoordinateSpace,
        screenshot: AgentToolSize?,
    ): AgentCoordinateOutcome = when (space) {
        AgentCoordinateSpace.NORMALIZED -> AgentCoordinateOutcome.Resolved(
            AgentToolPoint(
                x = normalizedAxis(x, screen.width),
                y = normalizedAxis(y, screen.height),
            ),
        )

        AgentCoordinateSpace.SCREEN -> AgentCoordinateOutcome.Resolved(
            AgentToolPoint(
                x = screenAxis(x, screen.width),
                y = screenAxis(y, screen.height),
            ),
        )

        AgentCoordinateSpace.SCREENSHOT -> {
            if (screenshot == null || !screenshot.valid) {
                AgentCoordinateOutcome.Rejected(
                    code = AgentToolErrorCodes.SCREENSHOT_GEOMETRY_UNAVAILABLE,
                    message = "coordinate_space=screenshot 需要最近一次观察携带截图尺寸；" +
                        "改用 normalized 或 screen 重新调用。",
                )
            } else {
                AgentCoordinateOutcome.Resolved(
                    AgentToolPoint(
                        x = screenshotAxis(x, screenshot.width, screen.width),
                        y = screenshotAxis(y, screenshot.height, screen.height),
                    ),
                )
            }
        }
    }

    /**
     * 把 0 到 999 的比例值换算为屏幕像素。
     *
     * @param value 比例值
     * @param extent 该轴屏幕像素长度
     * @return 屏幕像素坐标
     * @author Joker.X
     */
    private fun normalizedAxis(value: Int, extent: Int): Float {
        val ratio = value.coerceIn(0, NORMALIZED_MAX).toFloat() / NORMALIZED_MAX
        return (ratio * (extent - 1)).roundToInt().coerceIn(0, extent - 1).toFloat()
    }

    /**
     * 把屏幕像素坐标收拢到有效范围。
     *
     * @param value 屏幕像素坐标
     * @param extent 该轴屏幕像素长度
     * @return 有效屏幕像素坐标
     * @author Joker.X
     */
    private fun screenAxis(value: Int, extent: Int): Float =
        value.coerceIn(0, extent - 1).toFloat()

    /**
     * 把截图像素坐标还原为屏幕像素坐标。
     *
     * @param value 截图像素坐标
     * @param from 截图该轴像素长度
     * @param to 屏幕该轴像素长度
     * @return 屏幕像素坐标
     * @author Joker.X
     */
    private fun screenshotAxis(value: Int, from: Int, to: Int): Float {
        val scaled = value.toFloat() / from * to
        return scaled.roundToInt().coerceIn(0, to - 1).toFloat()
    }

    companion object {

        /** normalized 坐标空间的最大取值。 */
        const val NORMALIZED_MAX: Int = 999
    }
}
