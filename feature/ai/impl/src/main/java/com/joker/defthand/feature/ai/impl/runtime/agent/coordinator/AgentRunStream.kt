package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentRunRequest
import kotlinx.coroutines.flow.Flow
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentLoop

/**
 * 运行事件流入口。
 *
 * 把单次运行输入投影为运行事件流，使协调器只依赖事件序列而不依赖 Agent 主循环的具体实现；
 * 生产装配由 Hilt 模块以 [com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentLoop] 支撑，
 * 测试可注入固定事件流验证快照归约与会话生命周期。
 *
 * @author Joker.X
 */
internal fun interface AgentRunStream {

    /**
     * 启动一次运行。
     *
     * @param request 运行输入
     * @return 运行事件流
     * @author Joker.X
     */
    fun run(request: AgentRunRequest): Flow<AgentEvent>
}
