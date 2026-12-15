package com.joker.defthand.feature.ai.impl.runtime.local

import java.util.UUID
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * 端侧文本工具协议。
 *
 * 端侧引擎没有原生 function calling 通道，本协议把云端同款工具声明渲染成系统提示里的参数清单，
 * 再把模型输出的 JSON 还原成与云端一致的 tool_calls 结构，使 Agent 主循环、工具执行、审批、
 * 转录与上下文压缩完全复用云端链路。
 *
 * 只负责文本与 JSON 的互转，不判断工具可用性，也不执行工具。
 *
 * @author Joker.X
 */
internal object LocalToolProtocol {

    /** 解析用序列化配置，容忍模型输出里的未知字段与宽松 JSON。 */
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /** 工具调用 JSON 的根字段名。 */
    private const val TOOL_CALLS_KEY = "tool_calls"

    /** 函数调用对象的字段名。 */
    private const val FUNCTION_KEY = "function"

    /** 函数名的字段名。 */
    private const val NAME_KEY = "name"

    /** 函数参数的字段名。 */
    private const val ARGUMENTS_KEY = "arguments"

    /** Gemma 原生工具调用起始标记。 */
    private const val NATIVE_CALL_OPEN = "<|tool_call>"

    /** 兼容不带竖线的原生工具调用起始标记。 */
    private const val NATIVE_CALL_OPEN_ALT = "<tool_call>"

    /** 原生调用的函数前缀。 */
    private const val NATIVE_CALL_PREFIX = "call:"

    /** 原生工具调用起始标记集合。 */
    private val NATIVE_MARKERS = listOf(NATIVE_CALL_OPEN, NATIVE_CALL_OPEN_ALT)

    /**
     * 判断当前已生成文本是否可能是一次工具调用。
     *
     * 模型开始输出 JSON 或代码块时才需要缓冲到输出结束再判定；其余内容按正文流式展示。
     *
     * @param text 已生成文本
     * @return 可能为工具调用时为 true
     * @author Joker.X
     */
    fun isToolCallCandidate(text: String): Boolean {
        val trimmed = text.trimStart()
        if (trimmed.isEmpty()) return false
        if (trimmed.startsWith("{") || trimmed.startsWith("[") || trimmed.startsWith("```")) {
            return true
        }
        // 原生标记可能分片到达：前缀阶段也需要继续缓冲。
        return NATIVE_MARKERS.any { marker ->
            marker.startsWith(trimmed) || trimmed.startsWith(marker)
        }
    }

    /**
     * 判断文本里是否包含原生工具调用标记。
     *
     * 用于模型在调用前后附带说明文字、已按正文流式下发时的收尾解析。
     *
     * @param text 模型输出
     * @return 包含原生标记时为 true
     * @author Joker.X
     */
    fun hasNativeToolCall(text: String): Boolean = NATIVE_MARKERS.any { marker -> text.contains(marker) }

    /**
     * 解析模型输出中的工具调用。
     *
     * 兼容三种写法：`{"tool_calls":[...]}`、顶层数组、单个 `{"name":..,"arguments":..}`；
     * 每个调用同时兼容 OpenAI 的 `function` 包装。无法解析为工具调用时返回 null，调用方按最终正文处理。
     *
     * @param text 模型输出
     * @return 工具调用列表，非工具调用时为 null
     * @author Joker.X
     */
    fun parse(text: String): List<LocalToolCall>? {
        // Gemma 4 会按训练格式输出 <|tool_call>call:name{...}，优先按原生格式解析。
        nativeCalls(text)?.let { return it }
        val payload = extractJson(text) ?: return truncatedCalls(text)
        val element = runCatching { json.parseToJsonElement(payload) }.getOrNull()
            ?: return truncatedCalls(text)
        val batchId = UUID.randomUUID().toString().take(8)
        val calls = when (element) {
            is JsonArray -> element.mapIndexedNotNull { index, item ->
                toCall(item, batchId, index)
            }

            is JsonObject -> {
                val array = element[TOOL_CALLS_KEY] as? JsonArray
                when {
                    array != null -> array.mapIndexedNotNull { index, item ->
                        toCall(item, batchId, index)
                    }

                    element.containsKey(NAME_KEY) || element.containsKey(FUNCTION_KEY) ->
                        listOfNotNull(toCall(element, batchId, 0))

                    else -> return null
                }
            }

            else -> return null
        }
        return calls.takeIf { it.isNotEmpty() } ?: truncatedCalls(text)
    }

    /**
     * 从被截断的 tool_calls 数组里恢复已经完整的调用。
     *
     * 输出上限偏小时，模型会写出 `{"tool_calls":[{完整调用},{截断调用` 这种非法 JSON；
     * 这里逐个解析数组里已经闭合的对象，先执行能执行的调用，避免整轮结果直接作废。
     *
     * @param text 模型输出
     * @return 已完整的工具调用列表，未找到时为 null
     * @author Joker.X
     */
    private fun truncatedCalls(text: String): List<LocalToolCall>? {
        val keyIndex = text.indexOf("\"" + TOOL_CALLS_KEY + "\"")
        if (keyIndex < 0) return null
        val arrayStart = text.indexOf('[', keyIndex)
        if (arrayStart < 0) return null
        val batchId = UUID.randomUUID().toString().take(8)
        val calls = mutableListOf<LocalToolCall>()
        var cursor = arrayStart + 1
        while (cursor < text.length) {
            while (cursor < text.length && (text[cursor].isWhitespace() || text[cursor] == ',')) {
                cursor++
            }
            if (cursor >= text.length || text[cursor] != '{') break
            val end = matchJsonEnd(text, cursor)
            // 截断对象无法配平时结束恢复，避免下标回退造成死循环
            if (end < 0) break
            val element = runCatching {
                json.parseToJsonElement(text.substring(cursor, end + 1))
            }.getOrNull()
            if (element != null) {
                toCall(element, batchId, calls.size)?.let { calls += it }
            }
            cursor = end + 1
        }
        return calls.takeIf { it.isNotEmpty() }
    }

    /**
     * 把工具调用转换为云端一致的 assistant `tool_calls` 数组。
     *
     * @param calls 工具调用列表
     * @return OpenAI function 形态的调用数组
     * @author Joker.X
     */
    fun toolCallsJson(calls: List<LocalToolCall>): JsonArray = buildJsonArray {
        calls.forEach { call ->
            add(
                buildJsonObject {
                    put("id", call.id)
                    put("type", "function")
                    putJsonObject(FUNCTION_KEY) {
                        put(NAME_KEY, call.name)
                        put(ARGUMENTS_KEY, call.arguments.toString())
                    }
                },
            )
        }
    }

    /**
     * 把历史中的工具调用渲染成模型可读的文本轮次。
     *
     * 与模型自己输出的格式保持一致，使下一轮请求里能看出此前调用过什么。
     *
     * @param calls 历史工具调用
     * @return 工具调用文本
     * @author Joker.X
     */
    fun renderToolCalls(calls: List<LocalToolCall>): String {
        val rendered = calls.joinToString(separator = ",") { call ->
            "{\"name\":\"" + call.name + "\",\"arguments\":" + call.arguments.toString() + "}"
        }
        return "{\"tool_calls\":[" + rendered + "]}"
    }

    /**
     * 把历史 assistant 的 `tool_calls` 数组渲染成与模型输出一致的文本。
     *
     * @param calls OpenAI function 形态的调用数组
     * @return 工具调用文本，数组为空时为空字符串
     * @author Joker.X
     */
    fun renderToolCallsJson(calls: JsonArray): String {
        val rendered = calls.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val function = obj[FUNCTION_KEY] as? JsonObject ?: return@mapNotNull null
            val name = function.stringValue(NAME_KEY) ?: return@mapNotNull null
            val arguments = function[ARGUMENTS_KEY]?.let { raw ->
                if (raw is JsonPrimitive) raw.contentOrNull else raw.toString()
            } ?: "{}"
            "{\"name\":\"" + name + "\",\"arguments\":" + arguments + "}"
        }
        if (rendered.isEmpty()) return ""
        return "{\"tool_calls\":[" + rendered.joinToString(separator = ",") + "]}"
    }

    /**
     * 读取工具调用数组里的调用标识与工具名映射。
     *
     * 工具结果消息只携带调用标识，渲染结果文本时需要据此还原工具名。
     *
     * @param calls OpenAI function 形态的调用数组
     * @return 调用标识到工具名的映射
     * @author Joker.X
     */
    fun toolNames(calls: JsonArray): Map<String, String> = buildMap {
        calls.forEach { element ->
            val obj = element as? JsonObject ?: return@forEach
            val id = obj.stringValue("id") ?: return@forEach
            val name = (obj[FUNCTION_KEY] as? JsonObject)?.stringValue(NAME_KEY) ?: return@forEach
            put(id, name)
        }
    }

    /**
     * 把工具执行结果渲染成模型可读的文本轮次。
     *
     * @param name 工具名，未知时为 null
     * @param content 工具结果文本
     * @return 工具结果文本
     * @author Joker.X
     */
    fun renderToolResult(name: String?, content: String): String =
        "工具结果" + (name?.takeIf { it.isNotBlank() }?.let { "（" + it + "）" } ?: "") + "：" + content

    /**
     * 解析 Gemma 原生工具调用。
     *
     * 模型可能按训练格式输出 `<|tool_call>call:工具名{参数}<|tool_call|>`，参数不保证是合法 JSON。
     * 这里按标记逐个提取调用，再对参数做宽松解析；解析不到时返回 null，由调用方按正文处理。
     *
     * @param text 模型输出
     * @return 工具调用列表，未找到时为 null
     * @author Joker.X
     */
    private fun nativeCalls(text: String): List<LocalToolCall>? {
        val batchId = UUID.randomUUID().toString().take(8)
        val calls = mutableListOf<LocalToolCall>()
        var cursor = 0
        while (cursor < text.length) {
            val (markerStart, markerLength) = nextNativeMarker(text, cursor) ?: break
            val callIndex = text.indexOf(NATIVE_CALL_PREFIX, markerStart + markerLength)
            if (callIndex < 0) break
            var nameStart = callIndex + NATIVE_CALL_PREFIX.length
            while (nameStart < text.length && text[nameStart].isWhitespace()) nameStart++
            var nameEnd = nameStart
            while (nameEnd < text.length && (text[nameEnd].isLetterOrDigit() || text[nameEnd] == '_')) {
                nameEnd++
            }
            if (nameEnd <= nameStart) break
            val name = text.substring(nameStart, nameEnd)
            val brace = text.indexOf('{', nameEnd)
            if (brace < 0) break
            val end = matchNativeObjectEnd(text, brace)
            val rawArguments: String
            if (end != null) {
                rawArguments = text.substring(brace, end + 1)
                cursor = end + 1
            } else {
                // 模型可能写成 call:name{ {"query":...} 而漏掉外层闭合；尝试提取内层 JSON 对象。
                val innerStart = text.indexOf('{', brace + 1)
                val innerEnd = innerStart.takeIf { it >= 0 }?.let { matchJsonEnd(text, it) }
                rawArguments = if (innerStart >= 0 && innerEnd != null) {
                    cursor = innerEnd + 1
                    text.substring(innerStart, innerEnd + 1)
                } else {
                    // 最后按裸参数处理，截断到下一个原生标记。
                    cursor = text.length
                    text.substring(brace + 1)
                        .substringBefore(NATIVE_CALL_OPEN)
                        .substringBefore(NATIVE_CALL_OPEN_ALT)
                }
            }
            calls += LocalToolCall(
                id = "local_" + batchId + "_" + calls.size,
                name = name,
                arguments = parseLooseObject(rawArguments),
            )
        }
        return calls.takeIf { it.isNotEmpty() }
    }

    /**
     * 查找下一个原生工具调用起始标记。
     *
     * @param text 文本
     * @param from 起始下标
     * @return 标记下标与长度，未找到时为 null
     * @author Joker.X
     */
    private fun nextNativeMarker(text: String, from: Int): Pair<Int, Int>? {
        var bestIndex = -1
        var bestLength = 0
        NATIVE_MARKERS.forEach { marker ->
            val index = text.indexOf(marker, from)
            if (index >= 0 && (bestIndex < 0 || index < bestIndex)) {
                bestIndex = index
                bestLength = marker.length
            }
        }
        return if (bestIndex >= 0) bestIndex to bestLength else null
    }

    /**
     * 匹配原生调用的参数对象结束位置。
     *
     * 原生参数可能包含不配对的引号，不能复用严格 JSON 的字符串感知配平，只按花括号层级计数。
     *
     * @param text 文本
     * @param start 起始花括号下标
     * @return 结束花括号下标，无法配平时为 null
     * @author Joker.X
     */
    private fun matchNativeObjectEnd(text: String, start: Int): Int? {
        var depth = 0
        for (index in start until text.length) {
            when (text[index]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return index
                }
            }
        }
        return null
    }

    /**
     * 宽松解析工具参数。
     *
     * 先尝试标准 JSON；失败后按 `key: value` 提取，值支持带引号、数字、布尔与裸字符串，
     * 忽略多余的引号与无键片段。
     *
     * @param raw 参数对象文本
     * @return 参数对象
     * @author Joker.X
     */
    private fun parseLooseObject(raw: String): JsonObject {
        runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()?.let { return it }
        val inner = raw.trim().removePrefix("{").removeSuffix("}")
        val result = mutableMapOf<String, JsonElement>()
        Regex("""([A-Za-z_][A-Za-z0-9_]*)\s*:\s*(?:"([^"]*)"|'([^']*)'|([^,}\s]+))""")
            .findAll(inner)
            .forEach { match ->
                val key = match.groupValues[1]
                val rawValue = match.groupValues[2].ifEmpty {
                    match.groupValues[3].ifEmpty { match.groupValues[4] }
                }
                val value: JsonElement = rawValue.toIntOrNull()?.let { JsonPrimitive(it) }
                    ?: rawValue.toDoubleOrNull()?.let { JsonPrimitive(it) }
                    ?: rawValue.toBooleanStrictOrNull()?.let { JsonPrimitive(it) }
                    ?: JsonPrimitive(rawValue)
                result[key] = value
            }
        return JsonObject(result)
    }

    /**
     * 把单个 JSON 元素转换为工具调用。
     *
     * @param element JSON 元素
     * @param batchId 本次输出的批次标识，用于生成稳定且唯一的调用标识
     * @param index 调用序号
     * @return 工具调用，结构不合法时为 null
     * @author Joker.X
     */
    private fun toCall(element: JsonElement, batchId: String, index: Int): LocalToolCall? {
        val obj = element as? JsonObject ?: return null
        val function = obj[FUNCTION_KEY] as? JsonObject
        val name = (function?.stringValue(NAME_KEY) ?: obj.stringValue(NAME_KEY))
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        val rawArguments = function?.get(ARGUMENTS_KEY) ?: obj[ARGUMENTS_KEY]
        val arguments = when (rawArguments) {
            null -> JsonObject(emptyMap())
            is JsonObject -> rawArguments
            is JsonPrimitive -> rawArguments.contentOrNull
                ?.let { raw -> runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() }
                ?: JsonObject(emptyMap())

            else -> JsonObject(emptyMap())
        }
        return LocalToolCall(
            id = "local_" + batchId + "_" + index,
            name = name,
            arguments = arguments,
        )
    }

    /**
     * 从文本中提取首个完整 JSON 对象或数组。
     *
     * 去除代码块围栏后按括号配平扫描，字符串内的括号与转义字符不参与配平，
     * 从而容忍模型输出前后的说明文字。
     *
     * @param text 原始文本
     * @return JSON 文本，未找到时为 null
     * @author Joker.X
     */
    private fun extractJson(text: String): String? {
        val cleaned = text
            .replace("```json", " ")
            .replace("```", " ")
            .trim()
        var start = -1
        for (index in cleaned.indices) {
            val char = cleaned[index]
            if (char == '{' || char == '[') {
                start = index
                break
            }
        }
        if (start < 0) return null
        val end = matchJsonEnd(cleaned, start)
        return if (end > start) cleaned.substring(start, end + 1) else null
    }

    /**
     * 从起始括号匹配到对应的结束括号。
     *
     * @param text 文本
     * @param start 起始括号下标
     * @return 结束括号下标，无法配平时为 -1
     * @author Joker.X
     */
    private fun matchJsonEnd(text: String, start: Int): Int {
        val stack = ArrayDeque<Char>()
        var inString = false
        var escaped = false
        for (index in start until text.length) {
            val char = text[index]
            if (inString) {
                when {
                    escaped -> escaped = false
                    char == '\\' -> escaped = true
                    char == '"' -> inString = false
                }
                continue
            }
            when (char) {
                '"' -> inString = true
                '{', '[' -> stack.addLast(char)
                '}', ']' -> {
                    val expected = if (char == '}') '{' else '['
                    if (stack.lastOrNull() != expected) return -1
                    stack.removeLast()
                    if (stack.isEmpty()) return index
                }
            }
        }
        return -1
    }

    /**
     * 读取 JSON 对象里的字符串字段。
     *
     * @param key 字段名
     * @return 字符串值，缺失或非字符串时为 null
     * @author Joker.X
     */
    private fun JsonObject.stringValue(key: String): String? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        return primitive.contentOrNull
    }
}

/**
 * 一次端侧工具调用。
 *
 * @param id 调用标识，与云端 tool_calls 的 id 语义一致
 * @param name 工具名
 * @param arguments 参数 JSON
 * @author Joker.X
 */
data class LocalToolCall(
    val id: String,
    val name: String,
    val arguments: JsonObject,
) {

    /** 参数字符串，用于写入 assistant tool_calls。 */
    val argumentsJson: String get() = arguments.toString()
}
