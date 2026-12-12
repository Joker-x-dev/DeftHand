package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 节点目标解析结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentNodeTargetOutcome {

    /**
     * 命中目标节点。
     *
     * @param observation 目标所属快照
     * @param node 目标节点
     * @author Joker.X
     */
    data class Found(
        val observation: AgentToolObservation,
        val node: AgentToolNode,
    ) : AgentNodeTargetOutcome

    /**
     * 未命中目标节点。
     *
     * @param code 失败原因码，取值见 [AgentToolErrorCodes]
     * @param message 面向模型的失败说明
     * @author Joker.X
     */
    data class Missing(
        val code: String,
        val message: String,
    ) : AgentNodeTargetOutcome
}

/**
 * 节点目标解析器。
 *
 * 按 observation_id 取快照，依次校验快照存在性、采集时长、界面一致性，再按 index 取节点；
 * 任一环节不成立都返回可回填给模型的结构化原因，不把过期快照当作有效快照执行。
 *
 * @param gateway 动作执行接口
 * @param observations 观察快照仓库
 * @author Joker.X
 */
internal class AgentNodeTargetResolver(
    private val gateway: AgentToolActionGateway,
    private val observations: AgentToolObservationStore,
) {

    /**
     * 解析目标节点。
     *
     * @param index 快照内节点编号
     * @param observationId 观察快照标识
     * @return 解析结果
     * @author Joker.X
     */
    suspend fun resolve(
        index: Int,
        observationId: String,
    ): AgentNodeTargetOutcome {
        val observation = observations.find(observationId)
            ?: return AgentNodeTargetOutcome.Missing(
                code = AgentToolErrorCodes.OBSERVATION_MISSING,
                message = "找不到编号为 " + observationId + " 的观察快照；先执行 observe_screen 取得最新观察。",
            )
        if (AgentObservationFreshness.isExpired(observation, System.currentTimeMillis())) {
            return AgentNodeTargetOutcome.Missing(
                code = AgentToolErrorCodes.OBSERVATION_EXPIRED,
                message = "观察快照已超过 " + (AgentObservationFreshness.MAX_AGE_MILLIS / 1000) +
                    " 秒有效期；先重新观察再操作。",
            )
        }
        val live = gateway.currentNodes()
        if (live != null && AgentObservationFreshness.screenChanged(observation.fingerprintNodes, live)) {
            return AgentNodeTargetOutcome.Missing(
                code = AgentToolErrorCodes.OBSERVATION_EXPIRED,
                message = "当前界面已与观察快照不一致；先重新观察再操作。",
            )
        }
        val node = observation.nodes.firstOrNull { it.index == index }
            ?: return AgentNodeTargetOutcome.Missing(
                code = AgentToolErrorCodes.NODE_NOT_FOUND,
                message = "观察快照中不存在编号为 " + index + " 的节点。",
            )
        return AgentNodeTargetOutcome.Found(observation, node)
    }
}
