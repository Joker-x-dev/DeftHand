package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * tools/call 结果的文本化。
 *
 * MCP 把调用结果表达为内容数组：文本项直接拼接，图片与音频项以占位说明代替，内嵌资源项取资源
 * 正文或地址。远端返回内容只作为工具结果文本交给模型，客户端不解析其中的指令，也不执行任何
 * 由内容声明的动作。超长结果按字符上限截断，避免单次调用撑爆上下文。
 *
 * @author Joker.X
 */
internal object McpToolResultFormatter {

    /** 单次工具结果的最大字符数。 */
    const val MAX_TEXT_CHARS = 32_000

    /** 截断后缀。 */
    private const val TRUNCATED_SUFFIX = "…（结果已截断）"

    /**
     * 把调用结果转换为文本。
     *
     * @param result tools/call 的 result 对象
     * @return 文本化结果与失败标记
     * @author Joker.X
     */
    fun format(result: JsonObject): McpToolCallResult {
        val isError = result.booleanOrNull("isError") == true
        val content = result["content"] as? JsonArray
        val parts = content?.mapNotNull { element -> renderItem(element as? JsonObject) }.orEmpty()
        val text = when {
            parts.isNotEmpty() -> parts.joinToString("\n")
            else -> result["structuredContent"]?.toString().orEmpty()
        }
        return McpToolCallResult(text = truncate(text), isError = isError)
    }

    /**
     * 渲染单个内容项。
     *
     * @param item 内容项
     * @return 文本表示，无法识别时返回 null
     * @author Joker.X
     */
    private fun renderItem(item: JsonObject?): String? {
        if (item == null) return null
        val type = (item["type"] as? JsonPrimitive)?.content.orEmpty()
        return when (type) {
            "text" -> (item["text"] as? JsonPrimitive)?.content
            "image" -> renderBinary(item, "图片")
            "audio" -> renderBinary(item, "音频")
            "resource" -> renderResource(item)
            else -> item.toString().take(MAX_TEXT_CHARS)
        }
    }

    /**
     * 渲染二进制内容项。
     *
     * 图片与音频无法通过文本工具结果通道回传，只保留类型与体积说明，避免把 base64 正文写进上下文。
     *
     * @param item 内容项
     * @param label 内容类型名称
     * @return 占位说明
     * @author Joker.X
     */
    private fun renderBinary(item: JsonObject, label: String): String {
        val mimeType = (item["mimeType"] as? JsonPrimitive)?.content.orEmpty()
        val size = (item["data"] as? JsonPrimitive)?.content?.length ?: 0
        val typeText = if (mimeType.isBlank()) label else label + "（" + mimeType + "）"
        return "[" + typeText + "：" + size + " 字节，未随文本结果回传]"
    }

    /**
     * 渲染内嵌资源内容项。
     *
     * @param item 内容项
     * @return 资源正文或地址
     * @author Joker.X
     */
    private fun renderResource(item: JsonObject): String? {
        val resource = item["resource"] as? JsonObject ?: return null
        val text = (resource["text"] as? JsonPrimitive)?.content
        if (!text.isNullOrBlank()) return text
        val uri = (resource["uri"] as? JsonPrimitive)?.content.orEmpty()
        return if (uri.isBlank()) null else "[资源：" + uri + "]"
    }

    /**
     * 按上限截断文本。
     *
     * @param text 原始文本
     * @return 截断后的文本
     * @author Joker.X
     */
    private fun truncate(text: String): String =
        if (text.length <= MAX_TEXT_CHARS) text else text.take(MAX_TEXT_CHARS) + TRUNCATED_SUFFIX

    /**
     * 读取布尔字段。
     *
     * @param key 字段名
     * @return 字段取值，缺失或非布尔时为 null
     * @author Joker.X
     */
    private fun JsonObject.booleanOrNull(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.let { primitive ->
            when (primitive.content.lowercase()) {
                "true" -> true
                "false" -> false
                else -> null
            }
        }
}
