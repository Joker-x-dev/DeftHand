package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.toList

/**
 * 纯压缩运行的行为测试。
 *
 * 覆盖：
 * - [AgentRunRequest.compactOnly] 默认值为 false
 * - compactOnly=true 时不发起模型请求，直接执行压缩后结束运行
 */
internal class AgentLoopCompactOnlyTest {

    /**
     * compactOnly 标志默认值为 false。
     */
    @Test
    fun compactOnlyDefaultsToFalse() {
        val request = loopRequest()
        assertFalse(request.compactOnly)
    }

    /**
     * compactOnly=true 时：不发起模型请求，直接运行压缩并结束。
     * 事件序列为 RunStarted -> 可选 ContextCompaction -> RunFinished，
     * 不含 AssistantBlockStart / AssistantBlockDelta / AssistantReceived 等模型事件。
     */
    @Test
    fun compactOnlyRunsWithoutModelRequest() = runBlocking {
        val loop = newAgentLoop(
            client = ScriptedAgentProviderClient { _, _ ->
                throw AssertionError("不应发起模型请求")
            },
        )
        val events = loop.run(
            loopRequest(prompt = "", config = loopConfig(autoCompactionEnabled = false)).copy(compactOnly = true),
        ).toList()

        assertTrue(events.any { it is AgentEvent.RunStarted })
        assertTrue(events.any { it is AgentEvent.RunFinished })
        // 纯压缩运行必须下发压缩事件：没有历史时以「无需压缩」的原因码结束，界面据此给出可见反馈。
        val compaction = events.filterIsInstance<AgentEvent.ContextCompaction>()
        assertTrue(compaction.isNotEmpty(), "压缩运行必须产生压缩事件")
        assertTrue(compaction.any { it.phase == AgentEvent.ContextCompaction.PHASE_STARTED })
        assertFalse(
            events.any { event ->
                when (event) {
                    is AgentEvent.AssistantBlockStart -> true
                    is AgentEvent.AssistantBlockDelta -> true
                    is AgentEvent.AssistantReceived -> true
                    else -> false
                }
            },
        )
    }

    /**
     * 非 compactOnly 模式下 compactOnly 为 false。
     */
    @Test
    fun normalRequestHasCompactOnlyFalse() {
        val request = loopRequest().copy(compactOnly = false)
        assertFalse(request.compactOnly)
    }
}
