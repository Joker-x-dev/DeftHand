package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * long_press_element 工具参数。
 *
 * @param index 观察快照中的节点编号
 * @param observationId 与 [index] 来自同一次观察的快照标识
 * @param durationMs 按压时长，取值 300 到 3000
 * @author Joker.X
 */
@Serializable
internal data class LongPressElementArguments(
    val index: Int,
    @SerialName("observation_id")
    val observationId: String,
    @SerialName("duration_ms")
    val durationMs: Int = DEFAULT_DURATION_MS,
) {

    /** 默认按压时长。 */
    companion object {

        /** 按压时长默认值（毫秒）。 */
        const val DEFAULT_DURATION_MS = 800
    }
}

/**
 * 长按快照节点工具执行器。
 *
 * 节点定位与执行前校验与点击节点一致，区别只在派发长按时长；目标位移时按校验给出的新坐标长按。
 *
 * @param resolver 节点目标解析器
 * @param verifier 执行前目标校验接口
 * @param gateway 动作执行接口
 * @author Joker.X
 */
internal class LongPressElementToolHandler(
    private val resolver: AgentNodeTargetResolver,
    private val verifier: AgentToolTargetVerifier,
    private val gateway: AgentToolActionGateway,
) : AgentToolHandler<LongPressElementArguments>(
    name = NAME,
    argumentsSerializer = LongPressElementArguments.serializer(),
) {

    /**
     * 执行节点长按。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: LongPressElementArguments): AgentToolOutcome {
        val target = when (val outcome = resolver.resolve(arguments.index, arguments.observationId)) {
            is AgentNodeTargetOutcome.Found -> outcome
            is AgentNodeTargetOutcome.Missing ->
                return AgentToolOutcome.failure(outcome.code, outcome.message)
        }
        val point = when (val verdict = verifier.verify(target.node, target.observation.nodes)) {
            AgentToolTargetVerdict.Proceed -> AgentToolPoint(target.node.centerX, target.node.centerY)
            is AgentToolTargetVerdict.Heal -> verdict.point
            is AgentToolTargetVerdict.Reject -> return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.TARGET_LOST,
                message = verdict.reason,
            )
        }
        val duration = arguments.durationMs.coerceIn(
            LongPressToolHandler.MIN_DURATION_MS,
            LongPressToolHandler.MAX_DURATION_MS,
        )
        if (!gateway.longPress(point, duration.toLong())) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACTION_FAILED,
                message = "长按手势未派发成功，确认无障碍服务已连接。",
            )
        }
        val display = gateway.screenSize()
        return AgentToolOutcome.success {
            display?.let { put("screen", it.traceSize()) }
            put("index", target.node.index)
            put("label", target.node.label.take(TapElementToolHandler.MAX_LABEL_CHARS))
            put("x", point.x.roundToInt())
            put("y", point.y.roundToInt())
            put("duration_ms", duration)
            put("healed", point.x != target.node.centerX || point.y != target.node.centerY)
        }
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "long_press_element"
    }
}
