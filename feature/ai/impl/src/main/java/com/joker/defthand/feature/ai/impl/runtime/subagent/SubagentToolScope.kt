package com.joker.defthand.feature.ai.impl.runtime.subagent

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.currentCoroutineContext

/**
 * 子智能体工具执行作用域的协程上下文元素。
 *
 * 子智能体运行为自己的一次执行安装该元素；浏览器等共享工具处理器从当前协程上下文读取所属
 * 资源作用域，把页面与会话隔离到该子智能体，不依赖线程局部变量。
 *
 * @param scope 当前子智能体的资源作用域
 */
internal class SubagentToolScope(val scope: SubagentResourceScope) :
    AbstractCoroutineContextElement(SubagentToolScope) {

    /** 上下文键。 */
    companion object Key : CoroutineContext.Key<SubagentToolScope>
}

/**
 * 读取当前协程所属的子智能体资源作用域。
 *
 * @return 子智能体运行中的资源作用域；主运行调用时为 null
 */
internal suspend fun currentSubagentToolScope(): SubagentResourceScope? =
    currentCoroutineContext()[SubagentToolScope]?.scope
