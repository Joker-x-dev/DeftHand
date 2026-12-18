package com.joker.defthand.feature.ai.api.model.subagent

import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 子智能体活动快照测试。
 *
 * 覆盖编解码空值容错、预算收敛、早期步骤折叠、文本截断与 UTF-16 安全边界。
 */
class SubagentActivitySnapshotTest {

    private fun bigSnapshot(): SubagentActivitySnapshot = SubagentActivitySnapshot(
        subagentId = "agent-1",
        subagentType = "fork·ro",
        description = "处理超长任务",
        prompt = "任务指令".repeat(5_000),
        model = "Primary Model",
        resumed = true,
        readonly = true,
        forked = true,
        status = SubagentActivitySnapshot.STATUS_RUNNING,
        currentAction = "正在读取文件…",
        steps = (0 until 120).map { index ->
            SubagentStepSnapshot(
                id = "tool-1-call-$index",
                kind = SubagentStepSnapshot.KIND_TOOL,
                title = "read_file $index",
                detail = "详情".repeat(2_000),
                status = SubagentStepSnapshot.STATUS_SUCCESS,
                toolName = "read_file",
            )
        },
        output = "阶段汇报".repeat(20_000),
        usage = SubagentUsageSnapshot(inputTokens = 100, cachedTokens = 60, outputTokens = 20),
        totalToolSteps = 130,
        parentRunId = "parent-run",
        parentToolCallId = "call-7",
        sessionScopeKey = "scope-1",
    )

    @Test
    fun `完整编码可还原全部字段与步骤`() {
        val source = bigSnapshot().copy(steps = bigSnapshot().steps.take(3), prompt = "短指令", output = "短输出")
        val decoded = assertNotNull(SubagentActivitySnapshot.decode(source.encode()))
        assertEquals(source, decoded)
        assertTrue(decoded.isActive)
        assertTrue(decoded.readonly && decoded.forked && decoded.resumed)
        assertEquals(130, decoded.toolStepCount)
    }

    @Test
    fun `损坏空文本与数组返回空`() {
        assertNull(SubagentActivitySnapshot.decode(null))
        assertNull(SubagentActivitySnapshot.decode(""))
        assertNull(SubagentActivitySnapshot.decode("not-json"))
        assertNull(SubagentActivitySnapshot.decode("[]"))
        // 字段类型不匹配时编解码器不抛异常，按未知结构处理。
        runCatching { SubagentActivitySnapshot.decode("""{"steps":"bad"}""") }
        assertTrue(SubagentActivitySnapshot.decodeSteps("bad").isEmpty())
        assertNull(SubagentActivitySnapshot.decodeUsage("bad"))
        assertTrue(SubagentActivitySnapshot.decodeSteps("").isNullOrEmpty())
        assertNull(SubagentActivitySnapshot.decodeUsage(""))
    }

    @Test
    fun `事件预算收敛保持合法 JSON 与关健语义字段`() {
        val source = bigSnapshot()
        assertTrue(source.encode().length > SubagentActivitySnapshot.WIRE_BUDGET_CHARS)
        val wire = source.boundedForWire()
        val encoded = wire.encode()
        assertTrue(encoded.length <= SubagentActivitySnapshot.WIRE_BUDGET_CHARS)
        val decoded = assertNotNull(SubagentActivitySnapshot.decode(encoded))
        assertEquals(SubagentActivitySnapshot.STATUS_RUNNING, decoded.status)
        assertEquals("agent-1", decoded.subagentId)
        assertEquals("fork·ro", decoded.subagentType)
        assertEquals("处理超长任务", decoded.description)
        assertEquals("Primary Model", decoded.model)
        assertTrue(decoded.resumed && decoded.readonly && decoded.forked)
        assertEquals("parent-run", decoded.parentRunId)
        assertEquals("call-7", decoded.parentToolCallId)
        assertEquals("scope-1", decoded.sessionScopeKey)
        assertEquals(source.usage, decoded.usage)
        assertEquals(130, decoded.totalToolSteps)
        assertTrue(decoded.steps.isNotEmpty())
        assertEquals(decoded.steps.size + decoded.omittedSteps, source.steps.size)
        // 保留的是最近步骤，最早步骤先被折叠。
        assertEquals(source.steps.last().id, decoded.steps.last().id)
    }

    @Test
    fun `极小预算仍输出可解码且保留状态与用量的快照`() {
        val source = bigSnapshot()
        listOf(512, 700, 1_500).forEach { budget ->
            val wire = source.boundedForWire(budget)
            val encoded = wire.encode()
            assertTrue(encoded.length <= budget, "budget=$budget length=" + encoded.length)
            val decoded = assertNotNull(SubagentActivitySnapshot.decode(encoded))
            assertEquals(source.status, decoded.status)
            assertEquals(source.readonly, decoded.readonly)
            assertEquals(source.totalToolSteps, decoded.totalToolSteps)
            assertEquals(source.usage, decoded.usage)
        }
    }

    @Test
    fun `低预算优先丢弃旧步骤并累加折叠数量`() {
        val source = bigSnapshot().copy(prompt = "短", output = "短", steps = (0 until 12).map { index ->
            SubagentStepSnapshot(
                id = "tool-1-call-$index",
                kind = SubagentStepSnapshot.KIND_TOOL,
                title = "工具 $index",
                detail = "详情".repeat(180),
                toolName = "read_file",
            )
        }, totalToolSteps = 12)
        val wire = source.boundedForWire(900)
        val encoded = wire.encode()
        assertTrue(encoded.length <= 900)
        val decoded = assertNotNull(SubagentActivitySnapshot.decode(encoded))
        assertEquals(12, decoded.totalToolSteps)
        assertEquals(12, decoded.steps.size + decoded.omittedSteps)
        assertTrue(decoded.omittedSteps > 0)
        // 保留最近步骤，最早步骤被优先折叠。
        assertTrue(decoded.steps.isNotEmpty())
        assertEquals(source.steps.last().id, decoded.steps.last().id)
    }

    @Test
    fun `UTF16 截断不会拆开代理对并保留尾部`() {
        val emoji = "😀".repeat(10)
        assertEquals(20, emoji.length)
        val cut = emoji.takeUtf16Safe(3)
        assertEquals(2, cut.length)
        assertEquals("😀", cut)
        val last = ("a" + emoji).takeLastUtf16Safe(4)
        assertEquals(4, last.length)
        assertTrue(last.endsWith("😀"))
        val lastOdd = ("a" + emoji).takeLastUtf16Safe(5)
        assertTrue(lastOdd.endsWith("😀"))
        val truncated = emoji.truncateWithEllipsis(4)
        assertTrue(truncated.length <= 4)
        assertTrue(truncated.endsWith("…"))
        // 合法文本截断到 1 个单元时不保留高代理。
        assertTrue(emoji.takeUtf16Safe(1).isEmpty())
    }

    @Test
    fun `模式标签组合反映只读与继承维度`() {
        assertEquals("subagent", SubagentActivitySnapshot.modeLabel(readonly = false, forked = false))
        assertEquals("readonly", SubagentActivitySnapshot.modeLabel(readonly = true, forked = false))
        assertEquals("fork", SubagentActivitySnapshot.modeLabel(readonly = false, forked = true))
        assertEquals("fork·ro", SubagentActivitySnapshot.modeLabel(readonly = true, forked = true))
    }
}
