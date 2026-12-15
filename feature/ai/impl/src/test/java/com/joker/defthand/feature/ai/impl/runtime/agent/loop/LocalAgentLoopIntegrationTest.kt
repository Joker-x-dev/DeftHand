package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.api.runtime.AiResponse
import com.joker.defthand.feature.ai.api.runtime.AiRole
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.FakeLocalAgentEngine
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.LocalAgentProviderClient
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Test

/**
 * 端侧 Provider 与 Agent 主循环联调测试。
 *
 * 用真实 [LocalAgentProviderClient] 桥接脚本化端侧引擎，验证「模型输出文本 JSON → 合成 tool_calls →
 * 主循环执行工具 → 工具结果回填 → 下一轮输出最终正文」的完整链路，不加载真实模型文件。
 *
 * @author Joker.X
 */
class LocalAgentLoopIntegrationTest {

    /** 文本工具调用走通一轮工具执行并结束。 */
    @Test
    fun `端侧文本工具调用走通一轮工具执行`() = runBlocking {
        val engine = FakeLocalAgentEngine()
        engine.responseQueue.addLast(
            AiResponse.Success(
                """{"tool_calls":[{"name":"tap","arguments":{"index":1}}]}""",
            ),
        )
        // 工具结果回填后模型直接结束本轮，不再追加本地完成确认轮次。
        engine.responseQueue.addLast(AiResponse.Success("已完成"))
        val executed = mutableListOf<ToolCall>()
        val events = mutableListOf<AgentEvent>()
        val completed = mutableListOf<String>()
        val loop = newAgentLoop(LocalAgentProviderClient(engine), loopTool("tap"))
        val request = loopRequest(
            config = loopConfig().copy(
                providerType = ProviderTypes.LOCAL,
                model = "local-model",
                autoCompactionEnabled = false,
            ),
            executor = ToolExecutor { call ->
                executed += call
                ToolResult("""{"ok":true}""")
            },
            onCompleted = { response -> completed += response.content },
        ).copy(prompt = "点击第一个节点")

        loop.run(request).toList(events)

        assertEquals(1, executed.size)
        assertEquals("tap", executed.single().name)
        assertEquals(listOf("已完成"), completed)
        assertTrue(events.any { event -> event is AgentEvent.ToolStarted })
        assertTrue(events.any { event -> event is AgentEvent.ToolFinished })
        // 工具调用轮与最终答复轮各请求一次，结束原因不是端侧续跑。
        assertEquals(2, engine.chatCount)
        assertEquals(AiRole.System, engine.lastMessages.first().role)
    }
}
