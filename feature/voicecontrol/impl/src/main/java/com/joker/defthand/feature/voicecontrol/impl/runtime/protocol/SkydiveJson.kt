package com.joker.defthand.feature.voicecontrol.impl.runtime.protocol

import org.json.JSONArray
import org.json.JSONObject

/**
 * 协议字段缺失哨兵，用于区分字段缺失与 JSON null。
 * @author Joker.X
 */
internal object JsUndefined

/** JavaScript 安全整数上限。 */
private const val MAX_SAFE_INTEGER = 9_007_199_254_740_991.0

/** JavaScript 安全整数下限。 */
private const val MIN_SAFE_INTEGER = -9_007_199_254_740_991L

/** JavaScript 安全整数上限整数值。 */
private const val MAX_SAFE_INTEGER_LONG = 9_007_199_254_740_991L

/**
 * 读取 JSON 字段并保留缺失与 null 的区别。
 * @param key 字段名
 * @return 字段缺失返回 [JsUndefined]，JSON null 返回 null，其余返回原始值
 */
internal fun JSONObject.raw(key: String): Any? {
    if (!has(key)) return JsUndefined
    val value = opt(key)
    return if (value === JSONObject.NULL) null else value
}

/**
 * 按 JavaScript 空值判断读取字段。
 * @param key 字段名
 * @return 字段缺失或为 JSON null 时返回 null
 */
internal fun JSONObject.nullable(key: String): Any? {
    val value = raw(key)
    return if (value === JsUndefined || value == null) null else value
}

/**
 * 判断值是否为 JavaScript 安全整数并转换为 Long。
 * @param value 待判断值
 * @return 安全整数对应的 Long，不符合时返回 null
 */
internal fun jsSafeLong(value: Any?): Long? {
    return when (value) {
        is Int -> value.toLong()
        is Short -> value.toLong()
        is Byte -> value.toLong()
        is Long -> if (value in -MAX_SAFE_INTEGER_LONG..MAX_SAFE_INTEGER_LONG) value else null
        is Number -> {
            val number = value.toDouble()
            if (!number.isFinite() || number != Math.floor(number) || Math.abs(number) > MAX_SAFE_INTEGER) {
                null
            } else {
                number.toLong()
            }
        }
        else -> null
    }
}

/**
 * 判断值是否为有限数值并返回 Double。
 * @param value 待判断值
 * @return 数值对应的 Double，非数值返回 null
 */
internal fun jsNumber(value: Any?): Double? {
    val number = value as? Number ?: return null
    return number.toDouble()
}

/**
 * 判断值是否为有限数值。
 * @param value 待判断值
 * @return 有限数值返回 true
 */
internal fun jsFinite(value: Any?): Boolean {
    val number = value as? Number ?: return false
    return number.toDouble().isFinite()
}

/**
 * 判断值是否为 JavaScript 意义的整数。
 * @param value 待判断值
 * @return 有限整数返回 true
 */
internal fun jsInteger(value: Any?): Boolean {
    val number = jsNumber(value) ?: return false
    return number.isFinite() && number == Math.floor(number)
}

/**
 * 判断值在 JavaScript 布尔上下文中的真假。
 * @param value 待判断值
 * @return JavaScript 真值语义结果
 */
internal fun jsTruthy(value: Any?): Boolean = when (value) {
    null, JsUndefined -> false
    is Boolean -> value
    is String -> value.isNotEmpty()
    is Number -> {
        val number = value.toDouble()
        number != 0.0 && !number.isNaN()
    }
    else -> true
}

/**
 * 按 JavaScript 严格相等语义比较两个值，数值按大小比较。
 * @param left 左值
 * @param right 右值
 * @return 严格相等返回 true
 */
internal fun jsStrictEquals(left: Any?, right: Any?): Boolean {
    if (left === JsUndefined || right === JsUndefined) return left === right
    if (left == null || right == null) return left == right
    if (left is Number && right is Number) return left.toDouble() == right.toDouble()
    return left == right
}

/**
 * 将 Double 归一化为可写入 JSON 的数值，整数值输出 Long。
 * @param value 数值
 * @return Long 或 Double
 */
internal fun jsNumberValue(value: Double): Any {
    return if (value.isFinite() && value == Math.floor(value) && Math.abs(value) <= MAX_SAFE_INTEGER) {
        value.toLong()
    } else {
        value
    }
}

/**
 * 浅合并多个 JSON 对象，后出现的键覆盖先出现的键。
 * @param parts 待合并对象
 * @return 合并后的新对象
 */
internal fun mergeJson(vararg parts: JSONObject?): JSONObject {
    val result = JSONObject()
    for (part in parts) {
        if (part == null) continue
        for (key in part.keys()) {
            val value = part.opt(key)
            when {
                value === JSONObject.NULL -> result.put(key, JSONObject.NULL)
                value != null -> result.put(key, value)
            }
        }
    }
    return result
}

/**
 * 写入字段并省略 undefined 值，JSON null 保持为 null。
 * @param key 字段名
 * @param value 字段值
 * @return 当前对象
 */
internal fun JSONObject.putRaw(key: String, value: Any?): JSONObject {
    when {
        value === JsUndefined -> Unit
        value == null || value === JSONObject.NULL -> put(key, JSONObject.NULL)
        else -> put(key, value)
    }
    return this
}

/**
 * 复制 JSON 对象内容，避免共享顶层引用。
 * @return 新对象
 */
internal fun JSONObject.copyJson(): JSONObject = mergeJson(this)

/**
 * 判断字段是否为字符串。
 * @param value 字段值
 * @return 字符串返回 true
 */
internal fun isJsString(value: Any?): Boolean = value is String

/**
 * 判断字段是否为 JSON 数组。
 * @param value 字段值
 * @return JSON 数组返回 true
 */
internal fun isJsArray(value: Any?): Boolean = value is JSONArray
