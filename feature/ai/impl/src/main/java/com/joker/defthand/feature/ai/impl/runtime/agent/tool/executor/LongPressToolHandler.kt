package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * long_press 工具参数。
 *
 * @param x 水平坐标，取值含义由 [coordinateSpace] 决定
 * @param y 垂直坐标，取值含义由 [coordinateSpace] 决定
 * @param durationMs 按压时长，取值 300 到 3000
 * @param coordinateSpace 坐标空间
 * @author Joker.X
 */
@Serializable
internal data class LongPressArguments(
    val x: Int,
    val y: Int,
    @SerialName("duration_ms")
    val durationMs: Int = DEFAULT_DURATION_MS,
    @SerialName("coordinate_space")
    val coordinateSpace: AgentCoordinateSpace,
) {

    /** 默认按压时长。 */
    companion object {

        /** 按压时长默认值（毫秒）。 */
        const val DEFAULT_DURATION_MS = 800
    }
}

/**
 * 长按坐标工具执行器。
 *
 * 按压时长按工具 Schema 声明的上下界收拢，避免模型给出过短或过长的按压导致手势被系统忽略。
 *
 * @param coordinates 坐标解析器
 * @param gateway 动作执行接口
 * @author Joker.X
 */
internal class LongPressToolHandler(
    private val coordinates: AgentCoordinateResolver,
    private val gateway: AgentToolActionGateway,
) : AgentToolHandler<LongPressArguments>(
    name = NAME,
    argumentsSerializer = LongPressArguments.serializer(),
) {

    /**
     * 执行长按。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: LongPressArguments): AgentToolOutcome {
        val point = when (
            val outcome = coordinates.resolve(arguments.x, arguments.y, arguments.coordinateSpace)
        ) {
            is AgentCoordinateOutcome.Resolved -> outcome.point
            is AgentCoordinateOutcome.Rejected ->
                return AgentToolOutcome.failure(outcome.code, outcome.message)
        }
        val duration = arguments.durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
        if (!gateway.longPress(point, duration.toLong())) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACTION_FAILED,
                message = "长按手势未派发成功，确认无障碍服务已连接。",
            )
        }
        val display = gateway.screenSize()
        return AgentToolOutcome.success {
            display?.let { put("screen", it.traceSize()) }
            put("x", point.x.roundToInt())
            put("y", point.y.roundToInt())
            put("duration_ms", duration)
        }
    }

    /** 工具名与时长边界。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "long_press"

        /** 允许的最短按压时长（毫秒）。 */
        const val MIN_DURATION_MS = 300

        /** 允许的最长按压时长（毫秒）。 */
        const val MAX_DURATION_MS = 3000
    }
}
