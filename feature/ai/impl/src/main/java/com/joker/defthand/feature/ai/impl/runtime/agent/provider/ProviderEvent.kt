package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage

/**
 * Provider 流式事件。
 *
 * 表达单次模型请求内部可观察的进展：请求开始、响应头、助手输出块、用量、服务商托管工具与
 * 检索建议。输出块类型复用 [AgentEvent.AssistantBlockKind]，使 Provider 事件可以直接投影为
 * 上层 Agent 事件，不需要两套枚举互相映射。
 *
 * 与 Eta 一致，仅上层需要持久化或渲染的信息才向 UI 继续下发，请求头的 HTTP 状态码等诊断信息
 * 只在本层消费。
 *
 * @author Joker.X
 */
internal sealed interface ProviderEvent {

    /** 请求已发出，等待服务商响应头。 */
    data object RequestStarted : ProviderEvent

    /**
     * 已收到响应头。
     *
     * @param httpCode HTTP 状态码
     * @author Joker.X
     */
    data class ResponseHeaders(
        val httpCode: Int,
    ) : ProviderEvent

    /**
     * 助手输出块开始。
     *
     * @param kind 输出块类型
     * @param index 输出块序号
     * @param blockId 服务商返回的块标识，无标识时为 null
     * @param name 工具调用块的工具名，非工具块时为 null
     * @author Joker.X
     */
    data class BlockStart(
        val kind: AgentEvent.AssistantBlockKind,
        val index: Int,
        val blockId: String? = null,
        val name: String? = null,
    ) : ProviderEvent

    /**
     * 助手输出块增量。
     *
     * @param kind 输出块类型
     * @param index 输出块序号
     * @param delta 本次增量文本
     * @author Joker.X
     */
    data class BlockDelta(
        val kind: AgentEvent.AssistantBlockKind,
        val index: Int,
        val delta: String,
    ) : ProviderEvent

    /**
     * 助手输出块结束。
     *
     * @param kind 输出块类型
     * @param index 输出块序号
     * @param blockId 服务商返回的块标识，无标识时为 null
     * @param name 工具调用块的工具名，非工具块时为 null
     * @param content 输出块完整文本
     * @param replaceContent 是否以 content 整体替换已渲染内容
     * @author Joker.X
     */
    data class BlockEnd(
        val kind: AgentEvent.AssistantBlockKind,
        val index: Int,
        val blockId: String? = null,
        val name: String? = null,
        val content: String = "",
        val replaceContent: Boolean = false,
    ) : ProviderEvent

    /**
     * 收到 Token 用量。
     *
     * @param usage 用量数据
     * @param contextInputTokens 计入上下文窗口的输入 Token 数
     * @author Joker.X
     */
    data class Usage(
        val usage: AgentTokenUsage,
        val contextInputTokens: Int? = usage.inputTokens,
    ) : ProviderEvent

    /**
     * 服务商托管工具开始执行。
     *
     * @param id 托管工具调用标识
     * @param name 托管工具名
     * @author Joker.X
     */
    data class HostedToolStarted(
        val id: String,
        val name: String,
    ) : ProviderEvent

    /**
     * 服务商托管工具执行完成。
     *
     * @param id 托管工具调用标识
     * @param name 托管工具名
     * @param success 是否执行成功
     * @author Joker.X
     */
    data class HostedToolFinished(
        val id: String,
        val name: String,
        val success: Boolean,
    ) : ProviderEvent

    /**
     * 服务端返回的检索建议。
     *
     * @param index 建议序号
     * @param html 建议内容
     * @author Joker.X
     */
    data class SearchSuggestions(
        val index: Int,
        val html: String,
    ) : ProviderEvent

    /**
     * 本次请求结束。
     *
     * @param reason 服务商返回的结束原因，未知时为 null
     * @author Joker.X
     */
    data class Completed(
        val reason: String?,
    ) : ProviderEvent
}
