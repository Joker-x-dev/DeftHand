package com.joker.defthand.feature.ai.impl.runtime.agent.loop
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl

/**
 * 补充指令读取契约。
 *
 * [com.joker.defthand.feature.ai.api.model.agent.AgentRunControl] 只声明补充指令的入队与存在与否，
 * 循环还需要取出指令正文。本契约补齐读取入口：运行控制实现与补充指令队列共用同一份状态，循环在每个
 * 轮次边界取出待处理指令并作为用户消息写入上下文。
 *
 * 取出即出队：返回后该条指令不再重复注入。
 *
 * @author Joker.X
 */
internal fun interface AgentSteeringSource {

    /**
     * 取出下一条待处理的补充指令。
     *
     * @return 补充指令正文，没有待处理指令时为 null
     * @author Joker.X
     */
    fun pollSteering(): String?
}
