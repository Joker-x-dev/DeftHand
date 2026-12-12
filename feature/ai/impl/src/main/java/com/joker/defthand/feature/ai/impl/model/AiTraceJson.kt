package com.joker.defthand.feature.ai.impl.model

import java.net.URI
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/**
 * 工具轨迹解析工具。
 *
 * 统一工具参数与结果的宽松 JSON 读取：解析失败、字段缺失都返回 null，调用方回落到通用文案，
 * 不把解析异常或原始 JSON 暴露到界面。
 *
 * @author Joker.X
 */
internal object AiTraceJson {

    /**
     * 解析 JSON 对象。
     *
     * @param raw 原始文本
     * @return 对象，非对象或格式错误时为 null
     * @author Joker.X
     */
    fun parseObject(raw: String?): JsonObject? {
        val text = raw?.trim().orEmpty()
        if (!text.startsWith("{")) return null
        return runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()
    }

    /**
     * 读取字符串字段。
     *
     * @param key 键名
     * @return 字符串值
     * @author Joker.X
     */
    fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }

    /**
     * 读取整数字段。
     *
     * @param key 键名
     * @return 整数值
     * @author Joker.X
     */
    fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

    /**
     * 读取长整数字段。
     *
     * @param key 键名
     * @return 长整数值
     * @author Joker.X
     */
    fun JsonObject.longValue(key: String): Long? =
        (this[key] as? JsonPrimitive)?.content?.toLongOrNull()

    /**
     * 读取布尔字段。
     *
     * @param key 键名
     * @return 布尔值
     * @author Joker.X
     */
    fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

    /**
     * 读取数组长度。
     *
     * @param key 键名
     * @return 数组长度
     * @author Joker.X
     */
    fun JsonObject.countOf(key: String): Int? = (this[key] as? JsonArray)?.size

    /**
     * 提取 URL 域名。
     *
     * @param raw URL
     * @return 域名，非 HTTP(S) 时为 null
     * @author Joker.X
     */
    fun displayHost(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        return runCatching {
            val uri = URI(text)
            val scheme = uri.scheme?.lowercase(Locale.US)
            if (scheme != "http" && scheme != "https") return@runCatching null
            // 标题里的参数摘要保留 www 前缀，与用户输入的地址一致。
            uri.host?.lowercase(Locale.US)
        }.getOrNull()
    }

    /**
     * 提取可展示域名。
     *
     * @param raw URL
     * @return 域名
     * @author Joker.X
     */
    fun safeHost(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        return runCatching {
            val uri = URI(text)
            val scheme = uri.scheme?.lowercase(Locale.US)
            if (scheme != "http" && scheme != "https") return@runCatching null
            uri.host?.lowercase(Locale.US)?.removePrefix("www.")
        }.getOrNull()
    }

    /**
     * 提取 URL 协议。
     *
     * @param raw URL
     * @return 协议
     * @author Joker.X
     */
    fun schemeOf(raw: String): String? = runCatching {
        URI(raw).scheme?.lowercase(Locale.US)?.take(16)
    }.getOrNull()

    /**
     * 判断文本是否含中文。
     *
     * @param text 文本
     * @return 含中文为 true
     * @author Joker.X
     */
    fun containsChinese(text: String): Boolean = text.any { char -> char.code in 0x4E00..0x9FFF }
}
