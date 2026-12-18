package com.joker.defthand.feature.ai.impl.view

import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerCallRecord
import kotlin.test.assertNotEquals
import org.junit.Test

/**
 * 本地 MCP 调用记录页行键测试。
 *
 * 验证起止时间、客户端与工具名完全相同的并发调用各自拥有独立键，
 * 避免同一毫秒完成的调用在列表中共享同一行状态。
 *
 * @author Joker.X
 */
class McpServerCallsScreenKeyTest {

    /**
     * 确认同内容记录依据列表位置区分。
     */
    @Test
    fun `同毫秒同工具同客户端的重复记录使用不同行键`() {
        val record = McpServerCallRecord(
            atEpochMs = 1_790_000_060_000L,
            clientName = "workstation",
            toolName = "device_status",
            ok = true,
            code = null,
            durationMs = 42,
        )
        assertNotEquals(mcpCallRowKey(0, record), mcpCallRowKey(1, record))
        assertNotEquals(mcpCallRowKey(0, record), mcpCallRowKey(0, record.copy(toolName = "get_setting")))
    }
}
