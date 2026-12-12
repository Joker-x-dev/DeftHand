package com.joker.defthand.feature.ai.impl.runtime.browser

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 浏览器结果的载荷闸门。
 *
 * 工具结果最终以 UTF-8 JSON 文本回填给模型，本对象保证单次结果不超过字节上限：
 * 先丢弃可交互元素列表的尾部元素，再按前缀二分截断正文并回填续页偏移，
 * 最后收敛为只保留状态字段的最小载荷。截断只发生在完整 Unicode 字符边界上。
 *
 * @author Joker.X
 */
internal object BrowserPayloadLimiter {

    /** 单次结果字节上限。 */
    const val MAX_BYTES = 12 * 1024

    /** 最小载荷保留的字段。 */
    private val MINIMAL_KEYS = listOf(
        "ok", "tool", "action", "status", "code", "message",
        "url", "display_url", "host", "title", "http_status", "is_loading",
    )

    /**
     * 序列化并限制结果体积。
     *
     * @param envelope 结果载荷
     * @param maxBytes 字节上限
     * @return 不超过上限的 JSON 文本
     * @author Joker.X
     */
    fun serialize(envelope: JsonObject, maxBytes: Int = MAX_BYTES): String {
        require(maxBytes >= 512) { "载荷上限过小" }
        var current = envelope
        if (encodedSize(current) > maxBytes) current = trimElements(current, maxBytes)
        if (encodedSize(current) > maxBytes) current = trimText(current, maxBytes)
        if (encodedSize(current) <= maxBytes) return current.toString()
        val minimal = LinkedHashMap<String, JsonElement>()
        MINIMAL_KEYS.forEach { key ->
            val value = current[key] ?: return@forEach
            minimal[key] = if (value is JsonPrimitive && value.isString) {
                JsonPrimitive(value.content.take(240))
            } else {
                value
            }
        }
        minimal["payload_truncated"] = JsonPrimitive(true)
        return JsonObject(minimal).toString()
    }

    /**
     * 按需丢弃元素列表尾部。
     *
     * @param envelope 结果载荷
     * @param maxBytes 字节上限
     * @return 处理后的载荷
     * @author Joker.X
     */
    private fun trimElements(envelope: JsonObject, maxBytes: Int): JsonObject {
        val elements = envelope["elements"] as? JsonArray ?: return envelope
        var current = envelope
        val items = elements.toMutableList()
        var dropped = false
        while (items.isNotEmpty() && encodedSize(current) > maxBytes) {
            items.removeAt(items.size - 1)
            dropped = true
            current = envelope
                .with("elements", JsonArray(items))
                .with("element_count", JsonPrimitive(items.size))
        }
        if (!dropped) return envelope
        return current
            .with("elements_truncated", JsonPrimitive(true))
            .with("truncated", JsonPrimitive(true))
    }

    /**
     * 按前缀二分截断正文。
     *
     * @param envelope 结果载荷
     * @param maxBytes 字节上限
     * @return 处理后的载荷
     * @author Joker.X
     */
    private fun trimText(envelope: JsonObject, maxBytes: Int): JsonObject {
        val text = (envelope["text"] as? JsonPrimitive)?.takeIf { value -> value.isString }?.content
            ?: return envelope
        val offset = (envelope["offset"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
        var bestEnd = 0
        var low = 0
        var high = text.length
        var candidate = envelope
        while (low <= high) {
            val middle = (low + high) ushr 1
            val end = safePrefixEnd(text, middle)
            val attempt = envelope
                .with("text", JsonPrimitive(text.substring(0, end)))
                .with("returned_chars", JsonPrimitive(end))
                .with("next_offset", JsonPrimitive(offset + end))
                .with("payload_truncated", JsonPrimitive(true))
                .with("truncated", JsonPrimitive(true))
            if (encodedSize(attempt) <= maxBytes) {
                bestEnd = end
                candidate = attempt
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return candidate
            .with("text", JsonPrimitive(text.substring(0, bestEnd)))
            .with("returned_chars", JsonPrimitive(bestEnd))
            .with("next_offset", JsonPrimitive(offset + bestEnd))
    }

    /**
     * 计算不切断代理对的前缀结束位置。
     *
     * @param value 原始文本
     * @param requestedEnd 期望结束位置
     * @return 安全结束位置
     * @author Joker.X
     */
    private fun safePrefixEnd(value: String, requestedEnd: Int): Int {
        var end = requestedEnd.coerceIn(0, value.length)
        if (end in 1 until value.length &&
            Character.isHighSurrogate(value[end - 1]) &&
            Character.isLowSurrogate(value[end])
        ) {
            end--
        }
        return end
    }

    /**
     * 计算载荷的 UTF-8 字节数。
     *
     * @param envelope 结果载荷
     * @return 字节数
     * @author Joker.X
     */
    private fun encodedSize(envelope: JsonObject): Int =
        envelope.toString().toByteArray(Charsets.UTF_8).size

    /**
     * 复制并替换字段。
     *
     * @param key 字段名
     * @param value 字段取值
     * @return 替换后的载荷
     * @author Joker.X
     */
    private fun JsonObject.with(key: String, value: JsonElement): JsonObject =
        JsonObject(this + (key to value))
}
