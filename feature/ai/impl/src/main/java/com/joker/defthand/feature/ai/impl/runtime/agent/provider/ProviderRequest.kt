package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import java.util.UUID
import kotlinx.serialization.json.JsonArray

/**
 * 模型请求用途。
 *
 * 用途决定是否发布工具声明与联网能力：只有对话需要工具，上下文压缩需要工具声明但禁止调用，
 * 其余用途都是纯文本改写，必须关闭工具与联网，避免模型在改写任务里触发副作用。
 *
 * @author Joker.X
 */
internal enum class ProviderRequestPurpose {

    /** 对话主流程。 */
    CHAT,

    /** 上下文压缩摘要。 */
    COMPACTION,

    /** 回复改写。 */
    REPLY_REWRITE,

    /** 会话文本润色。 */
    TRANSCRIPT_REFINE,

    /** 会话标题生成。 */
    TITLE_GENERATION,

    /** 对话推荐回复生成。 */
    SUGGESTION_GENERATION,
    ;

    /** 是否允许发布并调用工具。 */
    val allowsTools: Boolean
        get() = this == CHAT
}

/**
 * 一次模型请求的协议无关描述。
 *
 * 消息与工具声明由上层按已冻结的会话模型投影成 JSON，Provider 只负责按服务商协议编码、
 * 发送与解析；同一份请求可在不同协议实现之间复用。
 *
 * @param config 本次请求的模型配置
 * @param messages 已投影的对话消息数组
 * @param tools 已投影的工具声明数组，无工具时为空数组
 * @param sessionId 会话标识，用于服务商侧的路由与去重请求头
 * @param purpose 请求用途
 * @author Joker.X
 */
internal data class ProviderRequest(
    val config: ModelConfig,
    val messages: JsonArray,
    val tools: JsonArray,
    val sessionId: String = UUID.randomUUID().toString(),
    val purpose: ProviderRequestPurpose = ProviderRequestPurpose.CHAT,
) {

    /**
     * 按用途收敛后的模型配置。
     *
     * 非工具类请求关闭托管联网与自定义请求体覆盖，防止改写类请求被额外字段改变语义。
     *
     * @return 用于编码请求体的模型配置
     * @author Joker.X
     */
    val effectiveConfig: ModelConfig
        get() = if (purpose.allowsTools || purpose == ProviderRequestPurpose.COMPACTION) {
            config
        } else {
            config.copy(
                hostedWebSearchEnabled = false,
                extraBodyJson = "",
                customBody = emptyList(),
            )
        }

    /**
     * 按用途收敛后的工具声明。
     *
     * 上下文压缩保留工具声明但由协议实现禁止调用，其余用途不发布任何工具。
     *
     * @return 用于编码请求体的工具声明数组
     * @author Joker.X
     */
    val effectiveTools: JsonArray
        get() = if (purpose.allowsTools || purpose == ProviderRequestPurpose.COMPACTION) {
            tools
        } else {
            JsonArray(emptyList())
        }
}
