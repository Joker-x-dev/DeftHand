package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import kotlinx.serialization.json.JsonObject

/**
 * 模型响应的结束原因。
 *
 * 各协议以不同字面量表达同一语义，统一映射后再交给上层判断是否需要继续工具轮次。
 *
 * @author Joker.X
 */
internal enum class AssistantStopReason {

    /** 模型自然结束本轮回答。 */
    END_TURN,

    /** 模型要求调用工具。 */
    TOOL_USE,

    /** 达到输出长度上限。 */
    OUTPUT_LIMIT,

    /** 内容被服务商过滤或拒答。 */
    CONTENT_FILTER,

    /** 服务商未返回可识别的原因。 */
    UNKNOWN,
    ;

    companion object {

        /**
         * 按服务商字段取值解析结束原因。
         *
         * @param value 服务商返回的结束原因字段取值
         * @return 归一化后的结束原因，无法识别时为 [UNKNOWN]
         * @author Joker.X
         */
        fun fromWireValue(value: String?): AssistantStopReason =
            when (value?.trim()?.lowercase()) {
                "stop", "end_turn" -> END_TURN
                "tool_calls", "tool_use" -> TOOL_USE
                "length", "max_tokens" -> OUTPUT_LIMIT
                "content_filter", "refusal" -> CONTENT_FILTER
                else -> UNKNOWN
            }
    }
}

/**
 * 一次模型请求的最终响应。
 *
 * 助手消息采用各协议归一化后的统一结构：`role`、`content`、`reasoning_content`、
 * `finish_reason`，工具调用以 `tool_calls` 数组表达，用量以 `usage` 对象表达。
 * 失败通过异常上抛，不占用响应分支。
 *
 * @param assistantMessage 归一化后的助手消息
 * @author Joker.X
 */
internal data class ProviderResponse(
    val assistantMessage: JsonObject,
) {

    /**
     * 本轮响应的结束原因。
     *
     * @return 归一化后的结束原因
     * @author Joker.X
     */
    val stopReason: AssistantStopReason
        get() = AssistantStopReason.fromWireValue(assistantMessage.stringValue("finish_reason"))
}
