package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * swipe 工具参数。
 *
 * @param x1 起点水平坐标
 * @param y1 起点垂直坐标
 * @param x2 终点水平坐标
 * @param y2 终点垂直坐标
 * @param durationMs 滑动时长，取值 100 到 2000
 * @param coordinateSpace 坐标空间
 * @author Joker.X
 */
@Serializable
internal data class SwipeArguments(
    val x1: Int,
    val y1: Int,
    val x2: Int,
    val y2: Int,
    @SerialName("duration_ms")
    val durationMs: Int = DEFAULT_DURATION_MS,
    @SerialName("coordinate_space")
    val coordinateSpace: AgentCoordinateSpace,
) {

    /** 默认滑动时长。 */
    companion object {

        /** 滑动时长默认值（毫秒）。 */
        const val DEFAULT_DURATION_MS = 500
    }
}

/**
 * 滑动手势工具执行器。
 *
 * 起终点分别换算为屏幕像素，重合的起终点没有位移语义，按参数错误返回。
 *
 * @param coordinates 坐标解析器
 * @param gateway 动作执行接口
 * @author Joker.X
 */
internal class SwipeToolHandler(
    private val coordinates: AgentCoordinateResolver,
    private val gateway: AgentToolActionGateway,
) : AgentToolHandler<SwipeArguments>(
    name = NAME,
    argumentsSerializer = SwipeArguments.serializer(),
) {

    /**
     * 执行滑动。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SwipeArguments): AgentToolOutcome {
        val from = when (
            val outcome = coordinates.resolve(arguments.x1, arguments.y1, arguments.coordinateSpace)
        ) {
            is AgentCoordinateOutcome.Resolved -> outcome.point
            is AgentCoordinateOutcome.Rejected ->
                return AgentToolOutcome.failure(outcome.code, outcome.message)
        }
        val to = when (
            val outcome = coordinates.resolve(arguments.x2, arguments.y2, arguments.coordinateSpace)
        ) {
            is AgentCoordinateOutcome.Resolved -> outcome.point
            is AgentCoordinateOutcome.Rejected ->
                return AgentToolOutcome.failure(outcome.code, outcome.message)
        }
        if (from.x == to.x && from.y == to.y) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "滑动起点与终点重合，没有位移；给出不同的终点坐标。",
            )
        }
        val duration = arguments.durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
        if (!gateway.swipe(from, to, duration.toLong())) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACTION_FAILED,
                message = "滑动手势未派发成功，确认无障碍服务已连接。",
            )
        }
        val display = gateway.screenSize()
        return AgentToolOutcome.success {
            display?.let { put("screen", it.traceSize()) }
            put("from_x", from.x.roundToInt())
            put("from_y", from.y.roundToInt())
            put("to_x", to.x.roundToInt())
            put("to_y", to.y.roundToInt())
            put("duration_ms", duration)
        }
    }

    /** 工具名与时长边界。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "swipe"

        /** 允许的最短滑动时长（毫秒）。 */
        const val MIN_DURATION_MS = 100

        /** 允许的最长滑动时长（毫秒）。 */
        const val MAX_DURATION_MS = 2000
    }
}
