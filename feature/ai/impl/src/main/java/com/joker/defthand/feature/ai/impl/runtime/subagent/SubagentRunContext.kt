package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.subagent.SubagentSettings
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentPromptExtensions
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 主运行向子智能体工具传递的运行上下文。
 *
 * 上下文在受理主运行时冻结一次：主模型配置、能力快照、目录开关、系统提示扩展与父历史提供者
 * 都来自同一份运行输入；独立模型解析在派发时按最新启用配置完成，仍收窄到主运行的权限与目录开关。
 *
 * @param parentRunId 父运行标识
 * @param parentControl 父运行控制，用于取消传播
 * @param sessionScopeKey 会话作用域键，同时作为子智能体续接存储与浏览器隔离的命名空间
 * @param conversationId 对话标识，可为空
 * @param sessionId 父 Provider 会话标识
 * @param config 主运行模型配置
 * @param capabilities 主运行设备能力快照
 * @param catalogOptions 主运行工具目录开关
 * @param extensions 主运行系统提示扩展段落
 * @param capabilitiesProvider 设备能力刷新入口
 * @param resolveConfig 按当前设置与是否为继承上下文解析子智能体模型配置
 * @param forkHistoryProvider 读取父运行当前已完成历史的入口
 */
internal data class SubagentRunContext(
    val parentRunId: String,
    val parentControl: AgentRunControl,
    val sessionScopeKey: String,
    val conversationId: String?,
    val sessionId: String,
    val config: ModelConfig,
    val capabilities: AgentToolCapabilities,
    val catalogOptions: AgentToolCatalogOptions,
    val extensions: AgentPromptExtensions,
    val capabilitiesProvider: (() -> AgentToolCapabilities)?,
    val resolveConfig: (SubagentSettings, Boolean) -> ModelConfig,
    val forkHistoryProvider: () -> List<ConversationMessage>,
)

/**
 * 运行上下文持有者。
 *
 * 主运行受理时发布上下文，运行结束或启动失败时清空；子智能体派发按当前快照构造子运行。
 */
@Singleton
internal class SubagentRunContextHolder @Inject constructor() {

    /** 上下文状态源。 */
    private val _current = MutableStateFlow<SubagentRunContext?>(null)

    /** 对外暴露的当前上下文。 */
    val current: StateFlow<SubagentRunContext?> = _current.asStateFlow()

    /**
     * 发布运行上下文。
     *
     * @param context 运行上下文，null 表示当前没有活动主运行
     */
    fun publish(context: SubagentRunContext?) {
        _current.value = context
    }

    /**
     * 判断当前上下文是否仍属于指定父运行。
     *
     * @param parentRunId 发起调用的父运行标识
     * @return 属于该父运行时返回上下文，否则为 null
     */
    fun contextFor(parentRunId: String): SubagentRunContext? {
        val context = _current.value ?: return null
        return context.takeIf { parentRunId.isBlank() || it.parentRunId == parentRunId }
    }
}
