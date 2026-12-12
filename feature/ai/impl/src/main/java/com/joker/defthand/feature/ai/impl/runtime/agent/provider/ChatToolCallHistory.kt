package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.joker.defthand.feature.ai.impl.component.message

/**
 * Chat 请求副本中的工具调用标识修复。
 *
 * OpenAI 兼容协议要求一次工具交换的调用标识唯一且成对出现。历史消息可能因为重试、分支复制或
 * 旧版本写入产生重复标识，服务端会直接拒绝整轮请求；请求副本内重新分配标识即可绕过，
 * 不改写持久会话。只修复完整且无歧义的调用批次，缺失工具结果的批次保持原样。
 *
 * @author Joker.X
 */
internal object ChatToolCallHistory {

    /**
     * 收集消息中已引用的工具调用标识。
     *
     * @param messages 消息数组
     * @return 已引用的标识集合
     * @author Joker.X
     */
    fun referencedIds(messages: JsonArray): Set<String> = buildSet {
        messages.forEach { element ->
            val message = element as? JsonObject ?: return@forEach
            when (message.stringValue("role")) {
                AgentMessageRoles.ASSISTANT -> message.arrayValue("tool_calls")?.forEach { call ->
                    (call as? JsonObject)?.nonBlankString("id")?.let(::add)
                }
                AgentMessageRoles.TOOL -> message.nonBlankString("tool_call_id")?.let(::add)
            }
        }
    }

    /**
     * 修复完整批次的重复工具调用标识。
     *
     * @param messages 消息数组
     * @return 修复后的消息数组；无重复标识时返回内容等价的新数组
     * @author Joker.X
     */
    fun repairCompleteBatches(messages: JsonArray): JsonArray {
        val working = messages.toMutableList()
        val reservedIds = referencedIds(messages).toMutableSet()
        val seenCallIds = mutableSetOf<String>()
        working.forEachIndexed { index, element ->
            val message = element as? JsonObject ?: return@forEachIndexed
            if (message.stringValue("role") != AgentMessageRoles.ASSISTANT) return@forEachIndexed
            val calls = message.arrayValue("tool_calls") ?: return@forEachIndexed
            val pairs = completeBatch(working, index, calls)
            if (pairs != null) {
                val repairedCalls = mutableListOf<JsonObject>()
                val repairedResults = mutableMapOf<Int, JsonObject>()
                pairs.forEachIndexed { callIndex, pair ->
                    var call = pair.call
                    var result = pair.result
                    if (pair.id in seenCallIds) {
                        val base = "call_defthand_history_${index}_$callIndex"
                        var replacement = base
                        var suffix = 1
                        while (!reservedIds.add(replacement)) replacement = "${base}_${suffix++}"
                        call = JsonObject(call + ("id" to JsonPrimitive(replacement)))
                        result = JsonObject(result + ("tool_call_id" to JsonPrimitive(replacement)))
                    }
                    repairedCalls += call
                    repairedResults[pair.resultIndex] = result
                }
                if (repairedCalls != calls.toList()) {
                    working[index] = JsonObject(message + ("tool_calls" to JsonArray(repairedCalls)))
                }
                repairedResults.forEach { (resultIndex, result) -> working[resultIndex] = result }
            }
            // 歧义批次保持原样，其已有标识仍不能与后续可修复批次重用。
            calls.forEach { call -> (call as? JsonObject)?.nonBlankString("id")?.let(seenCallIds::add) }
        }
        return JsonArray(working)
    }

    /**
     * 提取一次完整且无歧义的工具交换。
     *
     * @param messages 消息列表
     * @param assistantIndex 发起工具调用的助手消息下标
     * @param calls 助手消息中的工具调用数组
     * @return 调用与结果配对；批次不完整或存在歧义时为 null
     * @author Joker.X
     */
    private fun completeBatch(
        messages: List<JsonElement>,
        assistantIndex: Int,
        calls: JsonArray,
    ): List<CallResultPair>? {
        if (calls.isEmpty()) return null
        val callEntries = mutableListOf<Triple<String, Int, JsonObject>>()
        val callIds = mutableSetOf<String>()
        calls.forEachIndexed { callIndex, element ->
            val call = element as? JsonObject ?: return null
            val id = call.nonBlankString("id") ?: return null
            if (!callIds.add(id)) return null
            callEntries += Triple(id, callIndex, call)
        }
        val resultsById = mutableMapOf<String, Pair<Int, JsonObject>>()
        var index = assistantIndex + 1
        while (index < messages.size) {
            val result = messages[index] as? JsonObject ?: break
            if (result.stringValue("role") != AgentMessageRoles.TOOL) break
            val id = result.nonBlankString("tool_call_id") ?: return null
            if (id !in callIds) return null
            if (resultsById.put(id, index to result) != null) return null
            index += 1
        }
        if (callIds != resultsById.keys) return null
        return callEntries.map { (id, callIndex, call) ->
            val (resultIndex, result) = requireNotNull(resultsById[id])
            CallResultPair(id, callIndex, call, resultIndex, result)
        }
    }

    /**
     * 读取非空字符串字段。
     *
     * @param key 字段名
     * @return 非空文本；缺失或为空时为 null
     * @author Joker.X
     */
    private fun JsonObject.nonBlankString(key: String): String? =
        stringValue(key)?.takeIf { it.isNotBlank() }

    /**
     * 一次工具调用与结果的配对。
     *
     * @param id 调用标识
     * @param callIndex 调用在工具调用数组中的下标
     * @param call 调用对象
     * @param resultIndex 结果消息在消息列表中的下标
     * @param result 结果消息
     * @author Joker.X
     */
    private data class CallResultPair(
        val id: String,
        val callIndex: Int,
        val call: JsonObject,
        val resultIndex: Int,
        val result: JsonObject,
    )
}
