package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 滚动快照节点工具执行器测试。
 *
 * 验证节点范围作为滚动容器、节点范围无效时的参数失败，以及快照过期时的拒绝路径。
 *
 * @author Joker.X
 */
class ScrollElementToolHandlerTest {

    /** 动作执行接口假实现。 */
    private val gateway = FakeAgentToolActionGateway()

    /** 观察快照仓库。 */
    private val store = AgentToolObservationStore()

    /** 待测执行器。 */
    private val handler = ScrollElementToolHandler(
        resolver = AgentNodeTargetResolver(gateway, store),
        runner = AgentScrollRunner(gateway),
    )

    /** 可滚动节点。 */
    private val node = AgentToolNode(
        index = 4,
        text = "列表",
        bounds = AgentToolBounds(0, 0, 600, 1000),
    )

    /** 请求参数。 */
    private fun arguments(
        index: Int = 4,
        observationId: String,
    ): kotlinx.serialization.json.JsonObject = buildJsonObject {
        put("index", index)
        put("observation_id", observationId)
        put("direction", "down")
    }

    /** 以节点范围作为滚动容器。 */
    @Test
    fun `以节点范围作为滚动容器`() = runBlocking {
        store.record(nodes = listOf(node))
        gateway.nodes = listOf(node)
        gateway.signatures = mutableListOf("a", "b")
        val result = handler.execute(arguments(observationId = store.latest()!!.id))
        assertEquals(null, result.codeOrNull())
        val swipe = gateway.swipes.single()
        assertEquals(AgentToolPoint(300f, 800f), swipe.first)
        assertEquals(AgentToolPoint(300f, 200f), swipe.second)
    }

    /** 节点范围无效时返回参数失败。 */
    @Test
    fun `节点范围无效时返回参数失败`() = runBlocking {
        val empty = node.copy(bounds = AgentToolBounds(10, 10, 10, 10))
        store.record(nodes = listOf(empty))
        gateway.nodes = listOf(empty)
        val result = handler.execute(arguments(observationId = store.latest()!!.id))
        assertEquals(AgentToolErrorCodes.NODE_INVALID, result.codeOrNull())
    }

    /** 快照过期时返回观察过期。 */
    @Test
    fun `快照过期时返回观察过期`() = runBlocking {
        val observation = store.record(
            nodes = listOf(node),
            capturedAtMillis = System.currentTimeMillis() - AgentObservationFreshness.MAX_AGE_MILLIS - 1_000,
        )
        val result = handler.execute(arguments(observationId = observation.id))
        assertEquals(AgentToolErrorCodes.OBSERVATION_EXPIRED, result.codeOrNull())
        assertEquals(0, gateway.swipes.size)
    }
}