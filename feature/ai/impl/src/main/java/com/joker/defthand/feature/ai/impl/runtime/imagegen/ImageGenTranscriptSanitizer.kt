package com.joker.defthand.feature.ai.impl.runtime.imagegen

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * 生图工具参数的持久化脱敏。
 *
 * 聊天记录保留提示词、比例、张数与引用语义，但不保存内联图片数据与本地绝对路径，避免会话导出泄露图片内容或设备目录。
 *
 * @author Joker.X
 */
internal object ImageGenTranscriptSanitizer {

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 脱敏 generate_image 工具参数。
     *
     * @param argumentsJson 原始参数 JSON
     * @return 脱敏后的 JSON；非对象参数原样返回
     * @author Joker.X
     */
    fun sanitize(argumentsJson: String?): String? {
        val raw = argumentsJson ?: return null
        val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return raw
        val refs = obj["reference_images"] as? JsonArray ?: return raw
        val sanitizedRefs = buildJsonArray {
            refs.forEach { element ->
                val text = (element as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                val placeholder = when {
                    text.isEmpty() -> text
                    text.startsWith("data:", ignoreCase = true) -> "<inline-image>"
                    text == "latest_user_image" || text == "latest_generated_image" || text.startsWith("img_") -> text
                    text.contains('/') || text.contains('\\') -> "<local-image>"
                    else -> text
                }
                add(JsonPrimitive(placeholder))
            }
        }
        val sanitized = buildJsonObject {
            obj.forEach { (key, value) -> if (key == "reference_images") put(key, sanitizedRefs) else put(key, value) }
        }
        return sanitized.toString()
    }
}
