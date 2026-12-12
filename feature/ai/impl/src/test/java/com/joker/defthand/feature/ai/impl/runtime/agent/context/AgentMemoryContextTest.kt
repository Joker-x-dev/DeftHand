package com.joker.defthand.feature.ai.impl.runtime.agent.context

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemorySnapshot
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 记忆上下文筛选与去重测试。
 *
 * 验证 AgentMemoryContextBuilder 的核心提取、预算截断与标题索引行为；
 * 验证 ConversationMemoryPins 的固定缓存与失效语义。
 *
 * @author Joker.X
 */
class AgentMemoryContextTest {

    /** 空记忆构建禁用态。 */
    @Test
    fun `空记忆构建禁用态`() {
        val context = AgentMemoryContextBuilder.empty(contextWindow = 128_000)
        assertFalse(context.enabled)
        assertEquals(AgentMemoryContext.DISABLED.revision, context.revision)
        assertEquals(0, context.byteSize)
        assertEquals("", context.coreContent)
        assertFalse(context.coreTruncated)
    }

    /** 有核心记忆段时提取正文。 */
    @Test
    fun `有核心记忆段时提取正文`() {
        val content = "# 核心记忆\n偏好：先给结论再给依据\n约定：中文回复\n## 项目约定\n提交前运行 git diff"
        val snapshot = AgentMemorySnapshot(
            content = content,
            revision = "abc123",
            byteSize = content.toByteArray().size,
            lineCount = content.lines().size,
        )
        val context = AgentMemoryContextBuilder.build(snapshot, 128_000)
        assertTrue(context.enabled)
        assertTrue(context.coreContent.contains("偏好：先给结论再给依据"))
        assertFalse(context.coreTruncated)
        assertTrue(context.headingIndex.contains("# 核心记忆"))
        assertTrue(context.headingIndex.contains("## 项目约定"))
    }

    /** 核心正文超出预算时截断并标记。 */
    @Test
    fun `核心正文超出预算时截断并标记`() {
        val longLine = "x".repeat(5_000)
        val content = "# 核心记忆\n" + longLine
        val snapshot = AgentMemorySnapshot(
            content = content,
            revision = "def456",
            byteSize = content.toByteArray().size,
            lineCount = 2,
        )
        val budget = AgentMemoryContextBuilder.coreBudgetChars(contextWindow = 16)
        assertEquals(4_000, budget)
        val context = AgentMemoryContextBuilder.build(snapshot, 16)
        assertTrue(context.coreTruncated)
        assertEquals(budget, context.coreContent.length)
    }

    /** 无核心记忆段时正文为空。 */
    @Test
    fun `无核心记忆段时正文为空`() {
        val content = "# 其他标题\n内容行"
        val snapshot = AgentMemorySnapshot(
            content = content,
            revision = "ghi789",
            byteSize = content.toByteArray().size,
            lineCount = 2,
        )
        val context = AgentMemoryContextBuilder.build(snapshot, 128_000)
        assertTrue(context.enabled)
        assertEquals("", context.coreContent)
        assertFalse(context.coreTruncated)
        assertTrue(context.headingIndex.contains("# 其他标题"))
    }

    /** 预算随窗口等比分配。 */
    @Test
    fun `预算随窗口等比分配`() {
        val budget128k = AgentMemoryContextBuilder.coreBudgetChars(128_000)
        val budget256k = AgentMemoryContextBuilder.coreBudgetChars(256_000)
        val budgetSmall = AgentMemoryContextBuilder.coreBudgetChars(100)
        assertEquals(4_000, budgetSmall)
        assertEquals(16_000, budget256k)
        assertTrue(budget128k in 4_000..32_000)
    }

    /** 固定缓存命中时直接返回旧实例。 */
    @Test
    fun `固定缓存命中时直接返回旧实例`() {
        val content = "# 核心记忆\n固定"
        val snapshot = AgentMemorySnapshot(
            content = content,
            revision = "rev-1",
            byteSize = content.toByteArray().size,
            lineCount = 2,
        )
        val first = ConversationMemoryPins.contextFor("conv-1", snapshot, 128_000)
        val second = ConversationMemoryPins.contextFor("conv-1", snapshot, 128_000)
        assertEquals(first, second)
        ConversationMemoryPins.forget("conv-1")
    }

    /** revision 变更时重新构建。 */
    @Test
    fun `revision变更时重新构建`() {
        val snapshot1 = AgentMemorySnapshot("old", "rev-1", 3, 1)
        val snapshot2 = AgentMemorySnapshot("new", "rev-2", 3, 1)
        val c1 = ConversationMemoryPins.contextFor("conv-2", snapshot1, 128_000)
        val c2 = ConversationMemoryPins.contextFor("conv-2", snapshot2, 128_000)
        assertEquals("rev-1", c1.revision)
        assertEquals("rev-2", c2.revision)
        ConversationMemoryPins.forget("conv-2")
    }

    /** 本会话写入后更新已知 revision，同 revision 再次读取命中缓存（返回旧 context）。 */
    @Test
    fun `本会话写入后更新已知revision`() {
        val snapshot = AgentMemorySnapshot("text", "rev-1", 4, 1)
        // 首次读取：创建 pin，knownRevision = "rev-1"
        val c1 = ConversationMemoryPins.contextFor("conv-3", snapshot, 128_000)
        assertEquals("rev-1", c1.revision)
        // 模拟本会话写入成功，更新已知 revision 为 rev-2
        ConversationMemoryPins.recordOwnWrite("conv-3", "rev-2")
        // 用新 revision 读取：knownRevision("rev-2") == snapshot2.revision("rev-2")，命中缓存，
        // 返回的 context 仍是首次构建的（revision="rev-1"），不会更新 context 内的 revision
        val snapshot2 = AgentMemorySnapshot("text", "rev-2", 4, 1)
        val c2 = ConversationMemoryPins.contextFor("conv-3", snapshot2, 128_000)
        assertEquals("rev-1", c2.revision)
        ConversationMemoryPins.forget("conv-3")
    }

    /** 会话 ID 为 null 时不缓存。 */
    @Test
    fun `会话ID为null时不缓存`() {
        val snapshot = AgentMemorySnapshot("content", "rev-x", 7, 1)
        val c1 = ConversationMemoryPins.contextFor(null, snapshot, 128_000)
        val c2 = ConversationMemoryPins.contextFor(null, snapshot, 128_000)
        assertEquals(c1, c2)
    }
}
