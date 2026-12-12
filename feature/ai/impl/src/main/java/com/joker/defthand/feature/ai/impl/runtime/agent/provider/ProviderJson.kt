package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Provider 请求与响应中的 JSON 字段读取辅助。
 *
 * 请求构建过程在 [kotlinx.serialization.json.JsonObjectBuilder] 与服务商响应 [JsonObject] 之间往返，
 * 两者同为 `Map<String, JsonElement>`。此处集中提供缺失字段、JSON null 与类型不符时的安全读取，
 * 使协议实现不必重复书写强制类型转换。
 *
 * @author Joker.X
 */

/**
 * 读取字符串字段。
 *
 * @param key 字段名
 * @return 字段文本；缺失、为 JSON null 或非标量时返回 null
 * @author Joker.X
 */
internal fun Map<String, JsonElement>.stringValue(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull

/**
 * 读取整数字段。
 *
 * @param key 字段名
 * @return 字段整数；缺失或无法解析时返回 null
 * @author Joker.X
 */
internal fun Map<String, JsonElement>.intValue(key: String): Int? =
    (this[key] as? JsonPrimitive)?.intOrNull

/**
 * 读取长整数字段。
 *
 * @param key 字段名
 * @return 字段长整数；缺失或无法解析时返回 null
 * @author Joker.X
 */
internal fun Map<String, JsonElement>.longValue(key: String): Long? =
    (this[key] as? JsonPrimitive)?.longOrNull

/**
 * 读取布尔字段。
 *
 * @param key 字段名
 * @return 字段布尔值；缺失或无法解析时返回 null
 * @author Joker.X
 */
internal fun Map<String, JsonElement>.booleanValue(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.booleanOrNull

/**
 * 读取嵌套对象字段。
 *
 * @param key 字段名
 * @return 嵌套对象；缺失或非对象时返回 null
 * @author Joker.X
 */
internal fun Map<String, JsonElement>.objectValue(key: String): JsonObject? =
    this[key] as? JsonObject

/**
 * 读取数组字段。
 *
 * @param key 字段名
 * @return 数组；缺失或非数组时返回 null
 * @author Joker.X
 */
internal fun Map<String, JsonElement>.arrayValue(key: String): JsonArray? =
    this[key] as? JsonArray

/**
 * 判断字段是否缺失或为 JSON null。
 *
 * @param key 字段名
 * @return 缺失或 JSON null 时为 true
 * @author Joker.X
 */
internal fun Map<String, JsonElement>.isMissingOrNull(key: String): Boolean =
    this[key] == null || this[key] is JsonNull

/**
 * 按候选字段顺序读取第一个可解析的整数。
 *
 * 不同兼容端点的同义用量字段命名不一致，按优先级依次尝试即可覆盖，不需要协议分支。
 *
 * @param keys 候选字段名，按优先级排列
 * @return 第一个可解析的整数；全部缺失时返回 null
 * @author Joker.X
 */
internal fun Map<String, JsonElement>.firstIntValue(vararg keys: String): Int? =
    keys.firstNotNullOfOrNull { intValue(it) }

/**
 * 读取嵌套对象中的整数字段。
 *
 * @param parentKeys 候选父字段名，按优先级排列
 * @param childKey 子字段名
 * @return 第一个可解析的整数；全部缺失时返回 null
 * @author Joker.X
 */
internal fun Map<String, JsonElement>.nestedIntValue(
    vararg parentKeys: String,
    childKey: String,
): Int? = parentKeys.firstNotNullOfOrNull { objectValue(it)?.intValue(childKey) }

/**
 * 写入字符串字段。
 *
 * @param key 字段名
 * @param value 字段文本
 * @author Joker.X
 */
internal fun MutableMap<String, JsonElement>.putValue(key: String, value: String) {
    this[key] = JsonPrimitive(value)
}

/**
 * 写入布尔字段。
 *
 * @param key 字段名
 * @param value 字段布尔值
 * @author Joker.X
 */
internal fun MutableMap<String, JsonElement>.putValue(key: String, value: Boolean) {
    this[key] = JsonPrimitive(value)
}

/**
 * 写入数值字段。
 *
 * @param key 字段名
 * @param value 字段数值
 * @author Joker.X
 */
internal fun MutableMap<String, JsonElement>.putValue(key: String, value: Number) {
    this[key] = JsonPrimitive(value)
}

/**
 * 写入 JSON 字段。
 *
 * @param key 字段名
 * @param value 字段值
 * @author Joker.X
 */
internal fun MutableMap<String, JsonElement>.putValue(key: String, value: JsonElement) {
    this[key] = value
}
