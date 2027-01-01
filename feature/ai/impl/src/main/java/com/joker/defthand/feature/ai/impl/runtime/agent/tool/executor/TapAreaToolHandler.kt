package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * tap_area 工具参数。
 *
 * @param x1 矩形第一个角水平坐标
 * @param y1 矩形第一个角垂直坐标
 * @param x2 矩形第二个角水平坐标
 * @param y2 矩形第二个角垂直坐标
 * @param coordinateSpace 坐标空间
 * @author Joker.X
 */
@Serializable
internal data class TapAreaArguments(
    val x1: Int,
    val y1: Int,
    val x2: Int,
    val y2: Int,
    @SerialName("coordinate_space")
    val coordinateSpace: AgentCoordinateSpace,
)

/**
 * 点击矩形区域中心工具执行器。
 *
 * 两个对角坐标先各自换算为屏幕像素，再取屏幕空间中心点击，避免比例空间取整误差累积。
 *
 * @param coordinates 坐标解析器
 * @param gateway 动作执行接口
 * @author Joker.X
 */
internal class TapAreaToolHandler(
    private val coordinates: AgentCoordinateResolver,
    private val gateway: AgentToolActionGateway,
) : AgentToolHandler<TapAreaArguments>(
    name = NAME,
    argumentsSerializer = TapAreaArguments.serializer(),
) {

    /**
     * 执行区域点击。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: TapAreaArguments): AgentToolOutcome {
        val first = when (
            val outcome = coordinates.resolve(
                arguments.x1,
                arguments.y1,
                arguments.coordinateSpace,
            )
        ) {
            is AgentCoordinateOutcome.Resolved -> outcome.point
            is AgentCoordinateOutcome.Rejected ->
                return AgentToolOutcome.failure(outcome.code, outcome.message)
        }
        val second = when (
            val outcome = coordinates.resolve(
                arguments.x2,
                arguments.y2,
                arguments.coordinateSpace,
            )
        ) {
            is AgentCoordinateOutcome.Resolved -> outcome.point
            is AgentCoordinateOutcome.Rejected ->
                return AgentToolOutcome.failure(outcome.code, outcome.message)
        }
        val center = AgentToolPoint(
            x = (first.x + second.x) / 2f,
            y = (first.y + second.y) / 2f,
        )
        if (!gateway.tap(center)) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACTION_FAILED,
                message = "点击手势未派发成功，确认无障碍服务已连接。",
            )
        }
        val display = gateway.screenSize()
        return AgentToolOutcome.success {
            display?.let { put("screen", it.traceSize()) }
            put("x", center.x.roundToInt())
            put("y", center.y.roundToInt())
        }
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "tap_area"
    }
}
