package com.joker.defthand.feature.ai.impl.view

import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerCallRecord
import kotlin.test.assertEquals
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
     * 确认同内容记录依据同内容出现次数区分。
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
        val calls = listOf(record, record.copy(toolName = "get_setting"), record.copy())
        val keys = mcpCallRowKeys(calls)
        assertEquals(3, keys.distinct().size)
        val newer = record.copy(atEpochMs = record.atEpochMs + 1)
        assertEquals(keys, mcpCallRowKeys(listOf(newer) + calls).drop(1))
    }
}
