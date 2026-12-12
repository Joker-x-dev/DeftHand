package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 观察快照仓库与新鲜度判定测试。
 *
 * 覆盖快照写入读取、按标识匹配、采集时长过期与节点指纹变化四类判定。
 *
 * @author Joker.X
 */
class AgentToolObservationTest {

    /** 待测仓库。 */
    private val store = AgentToolObservationStore()

    /** 快照节点。 */
    private val node = AgentToolNode(
        index = 1,
        text = "登录",
        bounds = AgentToolBounds(0, 0, 200, 100),
    )

    /** 写入快照后可按标识读取。 */
    @Test
    fun `按标识读取最近快照`() {
        val observation = store.record(nodes = listOf(node))
        assertEquals(observation.id, assertNotNull(store.find(observation.id)).id)
        assertNull(store.find("other"))
        assertEquals(observation.id, assertNotNull(store.latest()).id)
    }

    /** 清空后不再返回快照。 */
    @Test
    fun `清空后无快照`() {
        store.record(nodes = listOf(node))
        store.clear()
        assertNull(store.latest())
        assertNull(store.find("any"))
    }

    /** 采集时长超出有效期判定为过期。 */
    @Test
    fun `采集时长超限判定过期`() {
        val now = 1_000_000L
        val fresh = store.record(nodes = listOf(node), capturedAtMillis = now)
        assertFalse(AgentObservationFreshness.isExpired(fresh, now))
        val stale = store.record(
            nodes = listOf(node),
            capturedAtMillis = now - AgentObservationFreshness.MAX_AGE_MILLIS - 1,
        )
        assertTrue(AgentObservationFreshness.isExpired(stale, now))
    }

    /** 节点指纹一致时不判为界面变化。 */
    @Test
    fun `节点指纹一致判定未变化`() {
        assertFalse(AgentObservationFreshness.screenChanged(listOf(node), listOf(node)))
    }

    /** 节点名称变化判定为界面变化。 */
    @Test
    fun `节点名称变化判定界面变化`() {
        val changed = node.copy(text = "注册")
        assertTrue(AgentObservationFreshness.screenChanged(listOf(node), listOf(changed)))
    }

    /** 实时界面在尾部多出节点时不判定变化，快照受节点上限裁剪。 */
    @Test
    fun `实时界面多出尾部节点不判定变化`() {
        assertFalse(
            AgentObservationFreshness.screenChanged(
                listOf(node),
                listOf(node, node.copy(index = 2, text = "注册")),
            ),
        )
    }

    /** 实时界面少于快照或前缀变化时判定为界面变化。 */
    @Test
    fun `实时节点减少或前缀变化判定界面变化`() {
        val second = node.copy(index = 2, text = "注册")
        assertTrue(AgentObservationFreshness.screenChanged(listOf(node, second), listOf(node)))
        assertTrue(
            AgentObservationFreshness.screenChanged(
                listOf(node, second),
                listOf(node, second.copy(text = "登录")),
            ),
        )
        assertTrue(AgentObservationFreshness.screenChanged(listOf(node), emptyList()))
    }
}