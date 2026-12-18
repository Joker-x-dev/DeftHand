package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.currentCoroutineContext

/**
 * 单次工具调用的协程上下文作用域。
 *
 * 工具批次执行器在调用工具前安装该元素，使需要知道父工具调用标识与轮次的工具能够把进度
 * 回传到父运行事件流，而不扩展工具参数 Schema 或使用线程局部状态。
 *
 * @param round 发起调用的父轮次
 * @param toolCallId 父工具调用标识
 * @param toolName 工具名
 * @param emit 父运行事件出口
 */
internal class ToolInvocationScope(
    val round: Int,
    val toolCallId: String,
    val toolName: String,
    val emit: (AgentEvent) -> Unit,
) : AbstractCoroutineContextElement(ToolInvocationScope) {

    /** 上下文键。 */
    companion object Key : CoroutineContext.Key<ToolInvocationScope>
}

/**
 * 读取当前协程的工具调用作用域。
 *
 * @return 工具调用作用域，直接调用工具而非由工具批次执行时为 null
 */
internal suspend fun currentToolInvocationScope(): ToolInvocationScope? =
    currentCoroutineContext()[ToolInvocationScope]
