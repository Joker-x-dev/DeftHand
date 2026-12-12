package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.runtime.AiRole
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.local.LocalToolProtocol
import com.joker.defthand.feature.ai.api.runtime.AiMessage

/**
 * 端侧引擎的消息投影。
 *
 * 把协议无关的请求消息折算为端侧引擎接受的角色与正文：系统提示合并为单条系统指令，并把本轮
 * 工具声明追加为调用格式与参数清单；工具结果与历史工具调用按 [LocalToolProtocol] 的文本形态回放，
 * 多模态内容只保留文本片段，本轮截图单独提取为引擎入参。
 *
 * 转换只做结构折算，不执行工具，也不改写工具名与参数。
 *
 * @author Joker.X
 */
internal object LocalProviderMessages {

    /** 多条系统提示的合并分隔符。 */
    private const val SYSTEM_SEPARATOR = "\n\n"

    /** 多模态内容中的图片片段类型。 */
    private const val IMAGE_PART_TYPE = "image_url"

    /** Base64 内联图片的数据 URL 前缀。 */
    private const val BASE64_DATA_URL_PREFIX = "data:"

    /** Base64 编码声明。 */
    private const val BASE64_MARKER = ";base64"

    /**
     * 把请求消息投影为端侧引擎的对话历史。
     *
     * 系统消息合并为一条并置于首位，空白消息直接丢弃：引擎会把第一条系统消息作为系统指令，
     * 其余系统消息不参与推理。
     *
     * @param messages 请求消息数组
     * @return 端侧引擎对话历史
     * @author Joker.X
     */
    fun toAiMessages(messages: JsonArray): List<AiMessage> {
        val systemTexts = mutableListOf<String>()
        val turns = mutableListOf<AiMessage>()
        val toolNames = mutableMapOf<String, String>()
        messages.forEach { element ->
            val message = element as? JsonObject ?: return@forEach
            val text = providerMessageText(message["content"]).trim()
            when (message.stringValue("role")) {
                AgentMessageRoles.SYSTEM -> if (text.isNotEmpty()) systemTexts += text
                AgentMessageRoles.USER -> if (text.isNotEmpty()) turns += AiMessage(AiRole.User, text)
                AgentMessageRoles.ASSISTANT -> {
                    val calls = message.arrayValue("tool_calls") ?: JsonArray(emptyList())
                    toolNames += LocalToolProtocol.toolNames(calls)
                    when {
                        text.isNotEmpty() -> turns += AiMessage(AiRole.Assistant, text)
                        // 纯工具调用轮次按模型自己输出的格式回放，保证历史可读且格式一致。
                        calls.isNotEmpty() -> turns += AiMessage(
                            AiRole.Assistant,
                            LocalToolProtocol.renderToolCallsJson(calls),
                        )
                    }
                }
                // 端侧引擎没有工具角色，工具结果按用户消息并入历史，保持观察结果与提问顺序一致。
                AgentMessageRoles.TOOL -> if (text.isNotEmpty()) {
                    val callId = message.stringValue("tool_call_id").orEmpty()
                    turns += AiMessage(
                        AiRole.User,
                        LocalToolProtocol.renderToolResult(toolNames[callId], text),
                    )
                }
            }
        }
        val system = systemTexts.joinToString(SYSTEM_SEPARATOR).takeIf { it.isNotBlank() }
            ?: return turns
        return buildList {
            add(AiMessage(AiRole.System, system))
            addAll(turns)
        }
    }

    /**
     * 提取本轮用户消息附带的 Base64 图片。
     *
     * 只有消息数组最后一条是用户消息时才提取：图片只属于当前轮，历史轮次的截图不重复回传。
     * 远程图片地址端侧引擎无法访问，按无图片处理。
     *
     * @param messages 请求消息数组
     * @return Base64 图片文本，无可内联图片时为 null
     * @author Joker.X
     */
    fun lastUserImageBase64(messages: JsonArray): String? {
        val last = messages.lastOrNull() as? JsonObject ?: return null
        if (last.stringValue("role") != AgentMessageRoles.USER) return null
        val parts = last["content"] as? JsonArray ?: return null
        return parts.firstNotNullOfOrNull { part ->
            val item = part as? JsonObject ?: return@firstNotNullOfOrNull null
            if (item.stringValue("type") != IMAGE_PART_TYPE) return@firstNotNullOfOrNull null
            val url = item.objectValue("image_url")?.stringValue("url")
                ?: return@firstNotNullOfOrNull null
            inlineImageBase64(url)
        }
    }

    /**
     * 解析内联图片数据 URL 中的 Base64 文本。
     *
     * @param url 图片来源地址
     * @return Base64 文本，非内联 Base64 图片时为 null
     * @author Joker.X
     */
    private fun inlineImageBase64(url: String): String? {
        if (!url.startsWith(BASE64_DATA_URL_PREFIX, ignoreCase = true)) return null
        val comma = url.indexOf(',')
        if (comma <= 0) return null
        if (!url.substring(0, comma).endsWith(BASE64_MARKER, ignoreCase = true)) return null
        return url.substring(comma + 1).takeIf { it.isNotBlank() }
    }
}
