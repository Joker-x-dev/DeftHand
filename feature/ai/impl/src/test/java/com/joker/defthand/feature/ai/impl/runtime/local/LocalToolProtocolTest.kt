package com.joker.defthand.feature.ai.impl.runtime.local

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

/**
 * 端侧文本工具协议测试。
 *
 * 锁定工具调用识别、解析、历史回放与系统提示渲染：这些规则决定模型输出能否被还原成云端一致的
 * tool_calls，以及历史轮次在下一轮请求中的形态。
 *
 * @author Joker.X
 */
class LocalToolProtocolTest {

    /** 标准 tool_calls 结构解析为调用。 */
    @Test
    fun `解析标准工具调用`() {
        val calls = LocalToolProtocol.parse(
            """{"tool_calls":[{"name":"tap_element","arguments":{"index":1}}]}""",
        )
        val parsed = requireNotNull(calls)
        assertEquals(1, parsed.size)
        assertEquals("tap_element", parsed.single().name)
        assertEquals(1, parsed.single().arguments["index"]!!.jsonPrimitive.int)
    }

    /** 代码块包裹与前后说明不影响解析。 */
    @Test
    fun `代码块包裹仍可解析`() {
        val calls = LocalToolProtocol.parse(
            "```json\n{\"tool_calls\":[{\"name\":\"swipe\",\"arguments\":{\"x1\":1}}]}\n```",
        )
        assertEquals("swipe", requireNotNull(calls).single().name)
    }

    /** 顶层数组与单个调用都可解析。 */
    @Test
    fun `兼容数组与单个调用`() {
        val arrayCalls = LocalToolProtocol.parse("""[{"name":"wait","arguments":{"duration_ms":500}}]""")
        assertEquals("wait", requireNotNull(arrayCalls).single().name)

        val singleCall = LocalToolProtocol.parse("""{"name":"wait","arguments":{"duration_ms":500}}""")
        assertEquals("wait", requireNotNull(singleCall).single().name)
    }

    /** Gemma 原生工具调用格式可解析，参数容忍不配对的引号。 */
    @Test
    fun `解析 Gemma 原生工具调用`() {
        val calls = LocalToolProtocol.parse(
            """<|tool_call>call:web_search{query:"今天科技新闻热点"科技", "科技新闻"}<|"|><tool_call>""",
        )
        val parsed = requireNotNull(calls)
        assertEquals("web_search", parsed.single().name)
        assertEquals("今天科技新闻热点", parsed.single().arguments["query"]!!.jsonPrimitive.content)
    }

    /** 原生调用漏掉外层括号时仍可恢复内层 JSON 参数。 */
    @Test
    fun `原生调用漏掉外层括号时恢复参数`() {
        val calls = LocalToolProtocol.parse(
            """<|tool_call>call:web_search{
{"query":"今天的科技"}<tool_call|>""",
        )
        val parsed = requireNotNull(calls)
        assertEquals("web_search", parsed.single().name)
        assertEquals("今天的科技", parsed.single().arguments["query"]!!.jsonPrimitive.content)
    }

    /** 输出被截断时恢复数组里已完整的调用。 */
    @Test
    fun `截断的 tool_calls 恢复已完成调用`() {
        val text = """{"tool_calls":[{"name":"browser_use","arguments":{"action":"navigate","url":"https://www.cn/"}},{"name":"browser_use","arguments":{"action":"get_readable","url":"https://www.cn/"}"""
        val parsed = requireNotNull(LocalToolProtocol.parse(text))
        assertEquals(1, parsed.size)
        assertEquals("browser_use", parsed.single().name)
        assertEquals("navigate", parsed.single().arguments["action"]!!.jsonPrimitive.content)
    }

    /** 原生格式的合法 JSON 参数按类型解析。 */
    @Test
    fun `原生工具调用保留参数类型`() {
        val calls = LocalToolProtocol.parse(
            """<|tool_call>call:tap_element{"index":1}<|tool_call|>""",
        )
        val parsed = requireNotNull(calls)
        assertEquals("tap_element", parsed.single().name)
        assertEquals(1, parsed.single().arguments["index"]!!.jsonPrimitive.int)
    }

    /** 原生标记分片到达时仍按候选缓冲。 */
    @Test
    fun `原生标记前缀按候选处理`() {
        assertTrue(LocalToolProtocol.isToolCallCandidate("<"))
        assertTrue(LocalToolProtocol.isToolCallCandidate("<|tool_call"))
        assertTrue(LocalToolProtocol.isToolCallCandidate("<|tool_call>"))
        assertFalse(LocalToolProtocol.isToolCallCandidate("<b>"))
    }

    /** 前后说明文字包裹的工具调用仍可解析。 */
    @Test
    fun `说明文字包裹的工具调用仍可解析`() {
        val calls = LocalToolProtocol.parse(
            "我来点击一下 {\"tool_calls\":[{\"name\":\"tap_element\",\"arguments\":{\"index\":1}}]} 请稍等",
        )
        assertEquals("tap_element", requireNotNull(calls).single().name)
    }

    /** 普通正文不视为工具调用。 */
    @Test
    fun `普通正文不是工具调用`() {
        assertNull(LocalToolProtocol.parse("已经帮您打开设置"))
        assertNull(LocalToolProtocol.parse("""{"result":"ok"}"""))
        assertFalse(LocalToolProtocol.isToolCallCandidate("已经帮您打开设置"))
    }

    /** 首个字符决定是否需要缓冲。 */
    @Test
    fun `JSON 起点需要缓冲`() {
        assertTrue(LocalToolProtocol.isToolCallCandidate("""{"tool_calls":[]}"""))
        assertTrue(LocalToolProtocol.isToolCallCandidate("  [1]"))
        assertTrue(LocalToolProtocol.isToolCallCandidate("```json"))
        assertFalse(LocalToolProtocol.isToolCallCandidate("答案"))
    }

    /** 历史工具调用按模型输出格式回放。 */
    @Test
    fun `历史工具调用按原格式渲染`() {
        val calls = LocalToolProtocol.parse("""{"tool_calls":[{"name":"tap","arguments":{"x":1}}]}""")!!
        val json = LocalToolProtocol.toolCallsJson(calls)
        val rendered = LocalToolProtocol.renderToolCallsJson(json)
        assertEquals("""{"tool_calls":[{"name":"tap","arguments":{"x":1}}]}""", rendered)
    }

    /** 工具结果带工具名与结果正文。 */
    @Test
    fun `工具结果带工具名`() {
        assertEquals("工具结果（tap）：成功", LocalToolProtocol.renderToolResult("tap", "成功"))
        assertEquals("工具结果：成功", LocalToolProtocol.renderToolResult(null, "成功"))
    }

}
