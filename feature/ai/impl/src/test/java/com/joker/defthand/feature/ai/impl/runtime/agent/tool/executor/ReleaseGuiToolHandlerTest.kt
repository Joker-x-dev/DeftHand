package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * GUI 操作权释放工具执行器测试。
 *
 * 覆盖持有观察快照与未持有快照两种调用结果，确认释放会清空快照并使旧标识失效。
 *
 * @author Joker.X
 */
class ReleaseGuiToolHandlerTest {

    /** 观察快照仓库。 */
    private val store = AgentToolObservationStore()

    /** 待测执行器。 */
    private val handler = ReleaseGuiToolHandler(store)

    /** 持有快照时释放成功并清空。 */
    @Test
    fun `释放持有中的快照`() = runBlocking {
        val observation = store.record(
            nodes = listOf(
                AgentToolNode(index = 1, text = "登录", bounds = AgentToolBounds(0, 0, 200, 100)),
            ),
        )
        val outcome = handler.execute(assertNotNull(AgentToolArguments.parse("{}")))
        assertNull(outcome.codeOrNull())
        assertTrue(outcome.booleanOrFalse("released"))
        assertEquals(
            ReleaseGuiToolHandler.GUI_CONTROL_RELEASED,
            outcome.payload.getValue("gui_control").jsonPrimitive.content,
        )
        assertNull(store.find(observation.id))
        assertNull(store.latest())
    }

    /** 未持有快照时同样返回成功。 */
    @Test
    fun `未持有快照时仍然成功`() = runBlocking {
        val outcome = handler.execute(assertNotNull(AgentToolArguments.parse("{}")))
        assertNull(outcome.codeOrNull())
        assertFalse(outcome.booleanOrFalse("released"))
        assertNull(store.latest())
    }
}
