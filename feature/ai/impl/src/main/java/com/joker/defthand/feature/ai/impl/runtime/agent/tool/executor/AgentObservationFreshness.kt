package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

/**
 * 观察快照新鲜度判定。
 *
 * 快照超过有效时长，或当前界面节点指纹与快照不一致时视为过期；指纹只由节点顺序与名称构成，
 * 界面内元素位移不触发过期，位移由执行前目标校验处理。判定保持纯函数，便于单独验证。
 *
 * @author Joker.X
 */
internal object AgentObservationFreshness {

    /** 快照有效时长上限（毫秒）。 */
    const val MAX_AGE_MILLIS: Long = 30_000L

    /**
     * 判断快照是否超过有效时长。
     *
     * @param observation 观察快照
     * @param nowMillis 当前时刻
     * @return 超过有效时长时为 true
     * @author Joker.X
     */
    fun isExpired(
        observation: AgentToolObservation,
        nowMillis: Long,
    ): Boolean = nowMillis - observation.capturedAtMillis > MAX_AGE_MILLIS

    /**
     * 判断当前界面是否已与快照不一致。
     *
     * 只比较快照覆盖到的前缀：观察受节点上限裁剪时，实时采集通常比快照多出尾部节点，
     * 这些新增节点不影响快照中已有编号的指向，因此不判为界面变化。实时节点少于快照，
     * 或前缀内任一编号与名称发生变化时判为变化。
     *
     * @param observed 用于比对的快照节点列表
     * @param live 当前节点列表
     * @return 节点指纹不一致时为 true
     * @author Joker.X
     */
    fun screenChanged(
        observed: List<AgentToolNode>,
        live: List<AgentToolNode>,
    ): Boolean {
        if (live.size < observed.size) return true
        return fingerprint(observed) != fingerprint(live.take(observed.size))
    }

    /**
     * 计算节点指纹。
     *
     * 指纹由编号与名称序列构成，用于低成本判断两次采集是否落在同一界面。
     *
     * @param nodes 节点列表
     * @return 节点指纹
     * @author Joker.X
     */
    fun fingerprint(nodes: List<AgentToolNode>): String =
        nodes.joinToString(separator = "|") { node -> node.index.toString() + ":" + node.label }
}
