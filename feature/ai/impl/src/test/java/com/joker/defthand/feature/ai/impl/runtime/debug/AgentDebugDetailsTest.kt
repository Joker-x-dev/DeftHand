package com.joker.defthand.feature.ai.impl.runtime.debug

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 调试记录结构化解析测试。
 *
 * 覆盖请求参数、系统提示词、上下文消息、工具声明、响应与轮次归并。
 *
 * @author Joker.X
 */
class AgentDebugDetailsTest {

    /** 请求记录可解析系统提示词、上下文消息与工具声明。 */
    @Test
    fun parsesRequestContext() {
        val raw = """{
            "purpose":"CHAT",
            "providerName":"OpenAI",
            "providerType":"openai-chat",
            "model":"gpt-5",
            "modelDisplayName":"GPT-5",
            "contextWindow":128000,
            "apiKey":"***",
            "thinkingEnabled":true,
            "reasoningEffort":"HIGH",
            "messages":[
                {"role":"system","content":"你是助手"},
                {"role":"user","content":[{"type":"text","text":"调低亮度"},{"type":"image_url","image_url":{"url":"data:image/jpeg;base64,xxx"}}]},
                {"role":"assistant","content":"","tool_calls":[{"id":"call-1","type":"function","function":{"name":"set_brightness","arguments":"{\"level\":20}"}}]},
                {"role":"tool","tool_call_id":"call-1","content":"{\"ok\":true}"}
            ],
            "tools":[{"type":"function","function":{"name":"set_brightness","description":"设置亮度","parameters":{"type":"object"}}}]
        }""".trimIndent()
        val request = assertNotNull(AgentDebugDetails.request(raw))
        assertEquals("CHAT", request.purpose)
        assertEquals("gpt-5", request.model)
        assertEquals(128000, request.contextWindow)
        assertTrue(request.hasApiKey)
        assertEquals(1, request.systemMessages.size)
        assertEquals("你是助手", request.systemMessages.first().content)
        assertEquals(3, request.conversationMessages.size)
        assertEquals("调低亮度\n[图片]", request.conversationMessages[0].content)
        val assistant = request.conversationMessages[1]
        assertEquals(1, assistant.toolCalls.size)
        assertEquals("set_brightness", assistant.toolCalls.first().name)
        assertEquals("call-1", request.conversationMessages[2].toolCallId)
        assertEquals(1, request.tools.size)
        assertEquals("设置亮度", request.tools.first().description)
        assertTrue(request.tools.first().parametersJson.contains("object"))
    }

    /** 非 JSON 记录解析失败返回 null，不抛出异常。 */
    @Test
    fun rejectsInvalidJson() {
        assertNull(AgentDebugDetails.request("not json"))
        assertNull(AgentDebugDetails.response("[]"))
    }

    /** 响应记录解析结束原因与助手消息。 */
    @Test
    fun parsesResponse() {
        val raw = """{
            "round":1,
            "stopReason":"TOOL_USE",
            "model":"gpt-5",
            "assistant":{"role":"assistant","content":"","reasoning_content":"思考","tool_calls":[{"id":"c1","function":{"name":"tap","arguments":"{}"}}]}
        }""".trimIndent()
        val response = assertNotNull(AgentDebugDetails.response(raw))
        assertEquals("TOOL_USE", response.stopReason)
        assertEquals("思考", response.assistant?.reasoningContent)
        assertEquals("tap", response.assistant?.toolCalls?.firstOrNull()?.name)
    }

    /** 同一轮次的请求、工具、响应与错误归并为一条轮次视图。 */
    @Test
    fun groupsRecordsByRound() {
        val records = listOf(
            record(1, 2, AgentDebugTrace.Kind.REQUEST, """{"model":"m","messages":[]}"""),
            record(2, 2, AgentDebugTrace.Kind.TOOL, "{}"),
            record(3, 2, AgentDebugTrace.Kind.RESPONSE, """{"stopReason":"END_TURN","assistant":{"role":"assistant","content":"完成"}}"""),
            record(4, 3, AgentDebugTrace.Kind.ERROR, """{"message":"失败"}"""),
        )
        val rounds = AgentDebugDetails.rounds(records)
        assertEquals(2, rounds.size)
        val first = rounds.first()
        assertEquals(2, first.round)
        assertEquals(1, first.toolRecords.size)
        assertNotNull(first.request)
        assertEquals("END_TURN", first.response?.stopReason)
        val second = rounds[1]
        assertNull(second.request)
        assertEquals(1, second.errorRecords.size)
    }

    /** 同一会话连续两次运行都从第 1 轮开始时，各自保留请求与响应。 */
    @Test
    fun separatesRunsWithRepeatedRoundNumbers() {
        val records = listOf(
            record(1, 1, AgentDebugTrace.Kind.REQUEST, """{"model":"first-request","messages":[]}""", "run-1"),
            record(2, 1, AgentDebugTrace.Kind.RESPONSE, """{"stopReason":"END_TURN","assistant":{"role":"assistant","content":"第一次回答"}}""", "run-1"),
            record(3, 2, AgentDebugTrace.Kind.TOOL, "{}", "run-1"),
            record(4, 1, AgentDebugTrace.Kind.REQUEST, """{"model":"second-request","messages":[]}""", "run-2"),
            record(5, 1, AgentDebugTrace.Kind.RESPONSE, """{"stopReason":"END_TURN","assistant":{"role":"assistant","content":"第二次回答"}}""", "run-2"),
        )

        val rounds = AgentDebugDetails.rounds(records)

        assertEquals(3, rounds.size)
        assertEquals(listOf("run-1", "run-1", "run-2"), rounds.map { round -> round.runId })
        assertEquals(listOf("first-request", "second-request"), listOf(rounds[0], rounds[2]).map { round -> round.request?.model })
        assertEquals("END_TURN", rounds[0].response?.stopReason)
        assertEquals("第二次回答", rounds[2].response?.assistant?.content)
        assertEquals(1, rounds[1].toolRecords.size)
        assertEquals(3, rounds.map { round -> round.key }.distinct().size)
    }

    /** 同一次运行中模型重试产生的新轮次仍按轮次分卡。 */
    @Test
    fun keepsRetriedRoundsWithinSameRunSeparate() {
        val records = listOf(
            record(1, 1, AgentDebugTrace.Kind.ERROR, "{}", "run-1"),
            record(2, 2, AgentDebugTrace.Kind.REQUEST, """{"model":"retry","messages":[]}""", "run-1"),
            record(3, 2, AgentDebugTrace.Kind.RESPONSE, """{"stopReason":"END_TURN"}""", "run-1"),
        )

        val rounds = AgentDebugDetails.rounds(records)

        assertEquals(listOf(1, 2), rounds.map { round -> round.round })
        assertEquals(listOf("run-1", "run-1"), rounds.map { round -> round.runId })
    }

    /** 缺少运行标识的记录保持原有按轮次归并，并沿用轮次列表键。 */
    @Test
    fun legacyRecordsWithoutRunIdUseRoundKey() {
        val rounds = AgentDebugDetails.rounds(
            listOf(
                record(1, 4, AgentDebugTrace.Kind.REQUEST, "{}"),
                record(2, 4, AgentDebugTrace.Kind.TOOL, "{}"),
            ),
        )

        assertEquals(1, rounds.size)
        assertEquals("round-4", rounds.single().key)
        assertEquals("", rounds.single().runId)
    }

    /** 构造调试记录。 */
    private fun record(
        sequence: Long,
        round: Int,
        kind: AgentDebugTrace.Kind,
        detail: String,
        runId: String = "",
    ) =
        AgentDebugTrace.Record(
            sequence = sequence,
            timestamp = sequence,
            round = round,
            runId = runId,
            kind = kind,
            title = kind.label,
            detail = detail,
        )
}
