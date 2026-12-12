package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 点击快照节点工具执行器测试。
 *
 * 覆盖快照缺失、快照过期、界面变化、节点编号缺失、执行前校验位移与拒绝，以及正常点击节点中心。
 *
 * @author Joker.X
 */
class TapElementToolHandlerTest {

    /** 动作执行接口假实现。 */
    private val gateway = FakeAgentToolActionGateway()

    /** 观察快照仓库。 */
    private val store = AgentToolObservationStore()

    /** 执行前校验结果，按用例切换。 */
    private var verdict: AgentToolTargetVerdict = AgentToolTargetVerdict.Proceed

    /** 待测执行器。 */
    private val handler = TapElementToolHandler(
        resolver = AgentNodeTargetResolver(gateway, store),
        verifier = AgentToolTargetVerifier { _, _ -> verdict },
        gateway = gateway,
    )

    /** 快照节点。 */
    private val node = AgentToolNode(
        index = 2,
        text = "登录",
        bounds = AgentToolBounds(100, 200, 300, 260),
    )

    /** 记录与当前界面一致的新鲜快照。 */
    private fun recordFresh(nodes: List<AgentToolNode> = listOf(node)) {
        store.record(nodes = nodes)
        gateway.nodes = nodes
    }

    /** 请求参数。 */
    private fun arguments(index: Int = 2, observationId: String): kotlinx.serialization.json.JsonObject =
        buildJsonObject {
            put("index", index)
            put("observation_id", observationId)
        }

    /** 快照标识不存在时返回观察缺失。 */
    @Test
    fun `快照不存在时返回观察缺失`() = runBlocking {
        val result = handler.execute(arguments(observationId = "missing"))
        assertEquals(AgentToolErrorCodes.OBSERVATION_MISSING, result.codeOrNull())
        assertEquals(0, gateway.taps.size)
    }

    /** 快照超过有效期时返回观察过期。 */
    @Test
    fun `快照过期时返回观察过期`() = runBlocking {
        val observation = store.record(
            nodes = listOf(node),
            capturedAtMillis = System.currentTimeMillis() - AgentObservationFreshness.MAX_AGE_MILLIS - 1_000,
        )
        val result = handler.execute(arguments(observationId = observation.id))
        assertEquals(AgentToolErrorCodes.OBSERVATION_EXPIRED, result.codeOrNull())
        assertEquals(0, gateway.taps.size)
    }

    /** 当前界面与快照不一致时返回观察过期。 */
    @Test
    fun `界面变化时返回观察过期`() = runBlocking {
        val observation = store.record(nodes = listOf(node))
        gateway.nodes = listOf(node.copy(text = "注册"))
        val result = handler.execute(arguments(observationId = observation.id))
        assertEquals(AgentToolErrorCodes.OBSERVATION_EXPIRED, result.codeOrNull())
        assertEquals(0, gateway.taps.size)
    }

    /** 快照中不存在该编号时返回节点缺失。 */
    @Test
    fun `节点编号不存在时返回节点缺失`() = runBlocking {
        recordFresh()
        val observation = store.latest()!!
        val result = handler.execute(arguments(index = 9, observationId = observation.id))
        assertEquals(AgentToolErrorCodes.NODE_NOT_FOUND, result.codeOrNull())
    }

    /** 校验通过时点击节点中心。 */
    @Test
    fun `校验通过时点击节点中心`() = runBlocking {
        recordFresh()
        val observation = store.latest()!!
        val result = handler.execute(arguments(observationId = observation.id))
        assertEquals(null, result.codeOrNull())
        assertEquals(AgentToolPoint(200f, 230f), gateway.taps.single())
        assertEquals(false, result.booleanOrFalse("healed"))
    }

    /** 目标位移时改用校验给出的新坐标。 */
    @Test
    fun `目标位移时改用新坐标`() = runBlocking {
        recordFresh()
        verdict = AgentToolTargetVerdict.Heal(AgentToolPoint(410f, 520f))
        val observation = store.latest()!!
        val result = handler.execute(arguments(observationId = observation.id))
        assertEquals(null, result.codeOrNull())
        assertEquals(AgentToolPoint(410f, 520f), gateway.taps.single())
        assertTrue(result.booleanOrFalse("healed"))
    }

    /** 校验拒绝时返回目标丢失且不派发手势。 */
    @Test
    fun `校验拒绝时返回目标丢失`() = runBlocking {
        recordFresh()
        verdict = AgentToolTargetVerdict.Reject("目标已消失：登录")
        val observation = store.latest()!!
        val result = handler.execute(arguments(observationId = observation.id))
        assertEquals(AgentToolErrorCodes.TARGET_LOST, result.codeOrNull())
        assertEquals(0, gateway.taps.size)
    }
}
