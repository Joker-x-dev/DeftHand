package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * tap_element 工具参数。
 *
 * @param index 观察快照中的节点编号
 * @param observationId 与 [index] 来自同一次观察的快照标识
 * @author Joker.X
 */
@Serializable
internal data class TapElementArguments(
    val index: Int,
    @SerialName("observation_id")
    val observationId: String,
)

/**
 * 点击快照节点工具执行器。
 *
 * 解析快照节点后先做执行前校验：目标仍在原位置则按快照中心点击，目标位移则改用校验给出的
 * 新坐标，目标消失或不可用则拒绝执行，避免在过期快照上误操作。
 *
 * @param resolver 节点目标解析器
 * @param verifier 执行前目标校验接口
 * @param gateway 动作执行接口
 * @author Joker.X
 */
internal class TapElementToolHandler(
    private val resolver: AgentNodeTargetResolver,
    private val verifier: AgentToolTargetVerifier,
    private val gateway: AgentToolActionGateway,
) : AgentToolHandler<TapElementArguments>(
    name = NAME,
    argumentsSerializer = TapElementArguments.serializer(),
) {

    /**
     * 执行节点点击。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: TapElementArguments): AgentToolOutcome {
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
        if (!gateway.tap(point)) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACTION_FAILED,
                message = "点击手势未派发成功，确认无障碍服务已连接。",
            )
        }
        val display = gateway.screenSize()
        return AgentToolOutcome.success {
            display?.let { put("screen", it.traceSize()) }
            put("index", target.node.index)
            put("label", target.node.label.take(MAX_LABEL_CHARS))
            put("x", point.x.roundToInt())
            put("y", point.y.roundToInt())
            put("healed", point.x != target.node.centerX || point.y != target.node.centerY)
        }
    }

    /** 工具名与结果字段上限。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "tap_element"

        /** 结果中节点名称的最大字符数。 */
        const val MAX_LABEL_CHARS = 120
    }
}
