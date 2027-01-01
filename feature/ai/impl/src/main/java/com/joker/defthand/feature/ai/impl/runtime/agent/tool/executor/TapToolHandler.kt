package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * tap 工具参数。
 *
 * @param x 水平坐标，取值含义由 [coordinateSpace] 决定
 * @param y 垂直坐标，取值含义由 [coordinateSpace] 决定
 * @param coordinateSpace 坐标空间
 * @author Joker.X
 */
@Serializable
internal data class TapArguments(
    val x: Int,
    val y: Int,
    @SerialName("coordinate_space")
    val coordinateSpace: AgentCoordinateSpace,
)

/**
 * 点击坐标工具执行器。
 *
 * 按 coordinate_space 换算屏幕像素后派发点击手势，换算失败与手势拒绝都转换为结构化失败结果。
 *
 * @param coordinates 坐标解析器
 * @param gateway 动作执行接口
 * @author Joker.X
 */
internal class TapToolHandler(
    private val coordinates: AgentCoordinateResolver,
    private val gateway: AgentToolActionGateway,
) : AgentToolHandler<TapArguments>(
    name = NAME,
    argumentsSerializer = TapArguments.serializer(),
) {

    /**
     * 执行点击。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: TapArguments): AgentToolOutcome {
        val point = when (
            val outcome = coordinates.resolve(arguments.x, arguments.y, arguments.coordinateSpace)
        ) {
            is AgentCoordinateOutcome.Resolved -> outcome.point
            is AgentCoordinateOutcome.Rejected ->
                return AgentToolOutcome.failure(outcome.code, outcome.message)
        }
        if (!gateway.tap(point)) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACTION_FAILED,
                message = "点击手势未派发成功，确认无障碍服务已连接。",
            )
        }
        val display = gateway.screenSize()
        return AgentToolOutcome.success {
            display?.let { put("screen", it.traceSize()) }
            put("x", point.x.roundToInt())
            put("y", point.y.roundToInt())
        }
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "tap"
    }
}
