package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 文本写入工具执行器测试。
 *
 * 覆盖参数约束（追加模式不接受节点、节点模式缺少观察标识）、写入结果回填、提交分支与
 * 输入框缺失时的失败回填。
 *
 * @author Joker.X
 */
class TypeTextToolHandlerTest {

    /** 动作执行接口假实现。 */
    private val gateway = FakeAgentToolActionGateway()

    /** 观察快照仓库。 */
    private val store = AgentToolObservationStore()

    /** 待测执行器。 */
    private val handler = TypeTextToolHandler(
        resolver = AgentNodeTargetResolver(gateway, store),
        gateway = gateway,
    )

    /** 输入框节点。 */
    private val input = AgentToolNode(
        index = 1,
        text = "",
        bounds = AgentToolBounds(0, 0, 600, 120),
        editable = true,
    )

    /** 请求参数。 */
    private fun arguments(
        text: String,
        mode: String? = null,
        index: Int? = null,
        observationId: String? = null,
        submit: Boolean? = null,
    ): JsonObject = buildJsonObject {
        put("text", text)
        if (mode != null) put("mode", mode)
        if (index != null) put("index", index)
        if (observationId != null) put("observation_id", observationId)
        if (submit != null) put("submit", submit)
    }

    /** 写入当前焦点并回填校验结果。 */
    @Test
    fun `写入当前焦点并回填校验结果`() = runBlocking {
        val result = handler.execute(arguments("你好"))
        assertEquals(null, result.codeOrNull())
        assertEquals(listOf("你好" to AgentTextMode.REPLACE), gateway.inputs)
        assertTrue(result.booleanOrFalse("verified"))
        assertEquals(2, result.intOrNull("length"))
    }

    /** 提交参数触发输入法回车。 */
    @Test
    fun `提交参数触发回车`() = runBlocking {
        val result = handler.execute(arguments("你好", submit = true))
        assertEquals(null, result.codeOrNull())
        assertEquals(1, gateway.enterCount)
        assertTrue(result.booleanOrFalse("submitted"))
    }

    /** 输入框缺失时返回输入不可用。 */
    @Test
    fun `输入框缺失时返回输入不可用`() = runBlocking {
        gateway.inputTextResult = AgentTextInputResult.NoTarget
        val result = handler.execute(arguments("你好"))
        assertEquals(AgentToolErrorCodes.TEXT_INPUT_UNAVAILABLE, result.codeOrNull())
    }

    /** 追加模式指定节点时返回参数错误。 */
    @Test
    fun `追加模式指定节点返回参数错误`() = runBlocking {
        val result = handler.execute(arguments("你好", mode = "append", index = 1))
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
        assertEquals(0, gateway.inputs.size)
    }

    /** 节点模式缺少观察标识时返回参数错误。 */
    @Test
    fun `节点模式缺少观察标识返回参数错误`() = runBlocking {
        val result = handler.execute(arguments("你好", index = 1))
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }

    /** 节点不可输入时返回节点无效。 */
    @Test
    fun `节点不可输入返回节点无效`() = runBlocking {
        val label = AgentToolNode(index = 1, text = "确定", bounds = AgentToolBounds(0, 0, 100, 100))
        store.record(nodes = listOf(label))
        gateway.nodes = listOf(label)
        val result = handler.execute(
            arguments("你好", index = 1, observationId = store.latest()!!.id),
        )
        assertEquals(AgentToolErrorCodes.NODE_INVALID, result.codeOrNull())
    }

    /** 指定输入框时按节点写入。 */
    @Test
    fun `指定输入框时按节点写入`() = runBlocking {
        store.record(nodes = listOf(input))
        gateway.nodes = listOf(input)
        val result = handler.execute(
            arguments("你好", index = 1, observationId = store.latest()!!.id),
        )
        assertEquals(null, result.codeOrNull())
        assertEquals(1, gateway.lastInputTarget?.index)
    }
}
