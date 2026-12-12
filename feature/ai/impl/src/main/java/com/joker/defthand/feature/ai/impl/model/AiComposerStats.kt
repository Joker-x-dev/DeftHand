package com.joker.defthand.feature.ai.impl.model

import androidx.compose.runtime.Immutable
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentCompactionPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunCompaction
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunUsage

/**
 * 输入栏统计输入。
 *
 * 把输入栏需要的上下文窗口、运行用量、压缩状态与会话累计统计聚合为一个不可变值，避免输入栏
 * 逐项透传同类参数。
 *
 * @param usage 当前运行用量
 * @param contextWindow 模型上下文窗口，未知时为 null
 * @param compaction 最近一次上下文压缩状态
 * @param session 会话累计统计
 * @author Joker.X
 */
@Immutable
internal data class AiComposerStats(
    val usage: AgentRunUsage = AgentRunUsage(),
    val contextWindow: Int? = null,
    val compaction: AgentRunCompaction? = null,
    val session: AiSessionStats = AiSessionStats(),
) {

    /** 上下文 Token 数：压缩完成后的实测值优先，否则取最近一次服务商上报值。 */
    val contextTokens: Int?
        get() = compaction
            ?.takeIf { it.phase == AgentCompactionPhase.COMPLETED }
            ?.tokensAfter
            ?: usage.contextTokens
}
