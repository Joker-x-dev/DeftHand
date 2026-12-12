package com.joker.defthand.feature.ai.impl.runtime.voice

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 语音实现共用的 JSON 解析器。
 *
 * 服务商报文结构差异大且会新增字段，统一使用宽松解析，并把字段读取收敛为安全取值：
 * 缺失或类型不符时返回 null，由各服务商实现决定是否判为协议错误。
 *
 * @author Joker.X
 */
internal object AiSpeechJson {

    /** 宽松解析器。 */
    val LENIENT: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /**
     * 解析 JSON 对象，结构不符时抛协议异常。
     *
     * @param text JSON 文本
     * @return JSON 对象
     * @author Joker.X
     */
    fun parse(text: String): JsonObject = runCatching {
        LENIENT.parseToJsonElement(text) as JsonObject
    }.getOrElse { throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, detail = "invalid_json") }
}

/**
 * 读取字符串字段。
 *
 * @param name 字段名
 * @return 字符串值，缺失或空值时为 null
 * @author Joker.X
 */
internal fun JsonObject.str(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

/**
 * 读取对象字段。
 *
 * @param name 字段名
 * @return 对象值，缺失或类型不符时为 null
 * @author Joker.X
 */
internal fun JsonObject.obj(name: String): JsonObject? = this[name] as? JsonObject

/**
 * 读取数组字段。
 *
 * @param name 字段名
 * @return 数组值，缺失或类型不符时为 null
 * @author Joker.X
 */
internal fun JsonObject.arr(name: String): JsonArray? = this[name] as? JsonArray

/**
 * 读取整数字段。
 *
 * @param name 字段名
 * @return 整数值，缺失或非数字时为 null
 * @author Joker.X
 */
internal fun JsonObject.int(name: String): Int? = str(name)?.trim()?.toIntOrNull()

/**
 * 读取布尔字段。
 *
 * @param name 字段名
 * @return 布尔值，缺失或非布尔时为 null
 * @author Joker.X
 */
internal fun JsonObject.bool(name: String): Boolean? = str(name)?.trim()?.toBooleanStrictOrNull()

/**
 * 读取对象数组中的指定对象。
 *
 * @param index 下标
 * @return 对象值，缺失或类型不符时为 null
 * @author Joker.X
 */
internal fun JsonArray.objAt(index: Int): JsonObject? = getOrNull(index) as? JsonObject
