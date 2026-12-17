package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import com.joker.defthand.feature.ai.api.model.agent.ModelImage
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * MCP 工具结果适配。
 *
 * 把 tools/call 的 result 转换为面向模型的结构化 JSON 与真实图片附件：文本、resource 文本与
 * resource_link 渲染进入 content 文本数组，并按 UTF-8 字节上限裁剪；图片在 MIME 为 image 类型且总量
 * 不超过预算时作为 data URL 图片附件真实回传，其余项计入 omitted_items；structuredContent 在预算内
 * 保留，超限时标记 truncated；服务端 isError=true 的结果保留 MCP_TOOL_ERROR 错误码。
 * 现代协议仅接受 resultType=complete，input_required 等类型返回明确的失败码。
 *
 * @author Joker.X
 */
internal object McpToolResultFormatter {

    /** 单次工具结果文本部分的最大字节数。 */
    const val MAX_TEXT_BYTES = 64 * 1024

    /** structuredContent 的最大字节数。 */
    const val MAX_STRUCTURED_BYTES = 64 * 1024

    /** 单次工具结果内图片总字节上限。 */
    const val MAX_IMAGE_BYTES = 2 * 1024 * 1024

    /**
     * 把调用结果转换为文本与图片附件。
     *
     * @param result tools/call 的 result 对象
     * @param modernProtocol 是否来自现代协议，现代协议要求 resultType=complete
     * @return 结构化结果文本、服务端失败标记与图片附件
     * @author Joker.X
     */
    fun format(result: JsonObject, modernProtocol: Boolean = false): McpToolCallResult {
        val resultType = result.stringOrNull("resultType")
        if (resultType == "input_required") {
            return McpToolCallResult(
                text = failurePayload("MCP_INPUT_REQUIRED_UNSUPPORTED", "当前版本暂不支持 MCP 工具在执行中请求补充输入"),
                isError = true,
            )
        }
        if (modernProtocol && resultType != "complete") {
            return McpToolCallResult(
                text = failurePayload("MCP_RESULT_TYPE_UNSUPPORTED", "MCP 工具返回了不支持的结果类型"),
                isError = true,
            )
        }
        val content = result["content"] as? JsonArray ?: JsonArray(emptyList())
        val textItems = mutableListOf<String>()
        val images = mutableListOf<ModelImage>()
        var textBytes = 0
        var imageBytes = 0
        var truncated = false
        var omittedItems = 0
        content.forEach { element ->
            val item = element as? JsonObject ?: return@forEach
            when (item.stringOrNull("type")) {
                "text" -> {
                    val text = item.stringOrNull("text").orEmpty()
                    val remaining = MAX_TEXT_BYTES - textBytes
                    if (remaining > 0) {
                        val bounded = text.takeUtf8Bytes(remaining)
                        textItems += bounded
                        textBytes += bounded.toByteArray(Charsets.UTF_8).size
                        if (bounded.length < text.length) truncated = true
                    } else if (text.isNotEmpty()) {
                        truncated = true
                    }
                }

                "image" -> {
                    val mimeType = item.stringOrNull("mimeType").orEmpty()
                    val data = item.stringOrNull("data").orEmpty()
                    if (!mimeType.startsWith("image/") || data.isBlank()) {
                        omittedItems += 1
                        return@forEach
                    }
                    val bytes = runCatching { java.util.Base64.getMimeDecoder().decode(data).size }.getOrNull()
                    if (bytes == null || bytes <= 0 || imageBytes + bytes > MAX_IMAGE_BYTES) {
                        omittedItems += 1
                        return@forEach
                    }
                    images += ModelImage(
                        reference = "data:$mimeType;base64,$data",
                        mimeType = mimeType,
                        bytes = bytes,
                        source = "mcp",
                    )
                    imageBytes += bytes
                }

                "resource" -> {
                    val resource = item["resource"] as? JsonObject
                    val resourceText = resource?.stringOrNull("text").orEmpty()
                    val remaining = MAX_TEXT_BYTES - textBytes
                    if (resourceText.isNotBlank() && remaining > 0) {
                        val bounded = resourceText.takeUtf8Bytes(remaining)
                        textItems += bounded
                        textBytes += bounded.toByteArray(Charsets.UTF_8).size
                        if (bounded.length < resourceText.length) truncated = true
                    } else if (resource?.containsKey("blob") == true || resourceText.isNotBlank()) {
                        omittedItems += 1
                    }
                }

                "resource_link" -> {
                    val uri = item.stringOrNull("uri").orEmpty()
                    if (uri.isNotBlank()) {
                        val label = item.stringOrNull("name").orEmpty().ifBlank { item.stringOrNull("title").orEmpty() }
                        val rendered = if (label.isBlank()) uri else "$label: $uri"
                        val remaining = MAX_TEXT_BYTES - textBytes
                        if (remaining > 0) {
                            val bounded = rendered.takeUtf8Bytes(remaining)
                            textItems += bounded
                            textBytes += bounded.toByteArray(Charsets.UTF_8).size
                            if (bounded.length < rendered.length) truncated = true
                        } else {
                            truncated = true
                        }
                    } else {
                        omittedItems += 1
                    }
                }

                else -> omittedItems += 1
            }
        }
        val isError = (result["isError"] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.booleanOrNull == true
        val payload = buildJsonObject {
            put("ok", !isError)
            put("content", buildJsonArray { textItems.forEach { add(JsonPrimitive(it)) } })
            result["structuredContent"]?.takeUnless { it is JsonNull }?.let { structured ->
                val encoded = structured.toString()
                if (encoded.toByteArray(Charsets.UTF_8).size <= MAX_STRUCTURED_BYTES) {
                    put("structured_content", structured)
                } else {
                    truncated = true
                }
            }
            if (truncated) put("truncated", true)
            if (omittedItems > 0) put("omitted_items", omittedItems)
            if (isError) {
                put("code", "MCP_TOOL_ERROR")
                put("message", "MCP 工具返回了失败结果")
            }
        }.toString()
        return McpToolCallResult(text = payload, isError = isError, images = images)
    }

    /**
     * 构造统一失败载荷。
     *
     * @param code 稳定错误码
     * @param message 可读说明
     * @return 失败载荷 JSON 文本
     * @author Joker.X
     */
    fun failurePayload(code: String, message: String): String = buildJsonObject {
        put("ok", false)
        put("code", code)
        put("message", message)
    }.toString()

    /** 读取 JSON 对象中指定键的字符串取值，非字符串时为空字符串。 */
    private fun JsonObject.stringOrNull(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
}
