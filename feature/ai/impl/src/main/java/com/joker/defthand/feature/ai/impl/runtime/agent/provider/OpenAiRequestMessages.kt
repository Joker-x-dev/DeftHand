package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * OpenAI 请求消息投影。
 *
 * 会话消息携带上层运行期标记与多条系统指令，OpenAI 兼容协议要求系统指令以单条消息前置、
 * 且不识别内部标记。此处合并系统指令、剔除内部标记字段，并在请求副本内修复工具调用标识，
 * 使持久会话结构可以保持自洽而不受协议约束。
 *
 * @author Joker.X
 */
internal object OpenAiRequestMessages {

    /**
     * 投影 Chat Completions 请求消息。
     *
     * @param source 会话消息数组
     * @return 请求消息数组，系统指令已合并为单条前置消息
     * @author Joker.X
     */
    fun forChatCompletions(source: JsonArray): JsonArray {
        val system = collectInstructions(source, SYSTEM_ROLES)
        // 合并前保留原始边界，避免把跨消息的工具结果误配为完整批次。
        val repaired = ChatToolCallHistory.repairCompleteBatches(source)
        return buildJsonArray {
            if (system.isNotBlank()) {
                add(
                    buildJsonObject {
                        put("role", AgentMessageRoles.SYSTEM)
                        put("content", system)
                    },
                )
            }
            repaired.forEach { element ->
                val message = element as? JsonObject ?: return@forEach
                if (message.stringValue("role") == AgentMessageRoles.SYSTEM) return@forEach
                add(withoutInternalMarkers(message))
            }
        }
    }

    /**
     * 提取 Responses 请求的系统指令。
     *
     * @param source 会话消息数组
     * @return 合并后的系统指令文本
     * @author Joker.X
     */
    fun responsesInstructions(source: JsonArray): String =
        collectInstructions(source, RESPONSES_INSTRUCTION_ROLES)

    /**
     * 合并指定角色的消息正文。
     *
     * @param source 会话消息数组
     * @param roles 参与合并的角色集合
     * @return 以空行分隔的指令文本
     * @author Joker.X
     */
    private fun collectInstructions(source: JsonArray, roles: Set<String>): String =
        buildList {
            source.forEach { element ->
                val message = element as? JsonObject ?: return@forEach
                val role = message.stringValue("role") ?: return@forEach
                if (role !in roles) return@forEach
                val text = providerMessageText(message["content"]).trim()
                if (text.isNotEmpty()) add(text)
            }
        }.joinToString("\n\n")

    /**
     * 剔除内部标记字段。
     *
     * 运行期标记统一使用下划线前缀，持久层字段不进入请求体，避免服务端把未知字段当作协议扩展解析。
     *
     * @param message 会话消息
     * @return 不含内部标记的消息
     * @author Joker.X
     */
    private fun withoutInternalMarkers(message: JsonObject): JsonObject =
        if (message.keys.none { it.startsWith(INTERNAL_MARKER_PREFIX) }) {
            message
        } else {
            JsonObject(message.filterKeys { !it.startsWith(INTERNAL_MARKER_PREFIX) })
        }

    /** 内部标记字段前缀。 */
    private const val INTERNAL_MARKER_PREFIX = "_"

    /** 参与系统指令合并的角色。 */
    private val SYSTEM_ROLES = setOf(AgentMessageRoles.SYSTEM)

    /** Responses 请求参与指令合并的角色。 */
    private val RESPONSES_INSTRUCTION_ROLES = setOf(AgentMessageRoles.SYSTEM, "developer")
}
