package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 记忆仓库测试。
 *
 * 覆盖作用域隔离、版本冲突、局部替换、清空、检索与分页，以及内容字节、行数与作用域数量上限。
 *
 * @author Joker.X
 */
class AgentMemoryRepositoryTest {

    /** 记忆存储假实现。 */
    private val store = FakeAgentMemoryStore()

    /** 当前作用域。 */
    private var scope: AgentMemoryScope = AgentMemoryScope.Global

    /** 记忆仓库。 */
    private val repository = AgentMemoryRepository(store, AgentMemoryScopeSource { scope })

    /**
     * 以当前版本追加内容。
     *
     * @param content 追加内容
     * @return 写入结果
     * @author Joker.X
     */
    private fun append(content: String): AgentMemoryWriteResult =
        repository.write(AgentMemoryMutation.Append(revision = repository.snapshot().revision, content = content))

    /** 全局、会话与命名空间作用域相互隔离。 */
    @Test
    fun `作用域相互隔离`() {
        assertIs<AgentMemoryWriteResult.Success>(append("global"))
        scope = AgentMemoryScope.Session("session-1")
        assertEquals("", repository.snapshot().content)
        assertIs<AgentMemoryWriteResult.Success>(append("session"))
        scope = AgentMemoryScope.Namespace("skill")
        assertEquals("", repository.snapshot().content)
        assertIs<AgentMemoryWriteResult.Success>(append("namespace"))
        scope = AgentMemoryScope.Global
        assertEquals("global", repository.snapshot().content)
        scope = AgentMemoryScope.Session("session-1")
        assertEquals("session", repository.snapshot().content)
        scope = AgentMemoryScope.Namespace("skill")
        assertEquals("namespace", repository.snapshot().content)
    }

    /** 版本不一致时拒绝写入并回传当前快照。 */
    @Test
    fun `版本不一致拒绝写入`() {
        append("stable")
        val conflict = repository.write(
            AgentMemoryMutation.Append(revision = "0".repeat(64), content = "changed"),
        )
        val snapshot = assertIs<AgentMemoryWriteResult.Conflict>(conflict).snapshot
        assertEquals("stable", snapshot.content)
        assertEquals("stable", repository.snapshot().content)
    }

    /** 替换行范围只影响指定行。 */
    @Test
    fun `替换行范围只影响指定行`() {
        append("alpha\nbeta\ngamma")
        val updated = repository.write(
            AgentMemoryMutation.ReplaceRange(
                revision = repository.snapshot().revision,
                startLine = 2,
                endLine = 2,
                content = "BETA",
            ),
        )
        assertIs<AgentMemoryWriteResult.Success>(updated)
        assertEquals("alpha\nBETA\ngamma", repository.snapshot().content)
    }

    /** 越界行范围被拒绝。 */
    @Test
    fun `越界行范围被拒绝`() {
        append("alpha")
        val failure = repository.write(
            AgentMemoryMutation.ReplaceRange(
                revision = repository.snapshot().revision,
                startLine = 2,
                endLine = 3,
                content = "x",
            ),
        )
        assertEquals(AgentToolErrorCodes.MEMORY_RANGE_INVALID, assertIs<AgentMemoryWriteResult.Failure>(failure).code)
    }

    /** 清空后版本回到空内容摘要。 */
    @Test
    fun `清空记忆`() {
        val emptyRevision = repository.snapshot().revision
        append("alpha")
        val cleared = repository.write(
            AgentMemoryMutation.Clear(revision = repository.snapshot().revision),
        )
        assertIs<AgentMemoryWriteResult.Success>(cleared)
        assertEquals("", repository.snapshot().content)
        assertEquals(emptyRevision, repository.snapshot().revision)
        assertTrue(!store.entries.containsKey("agent-memory/global"))
    }

    /** 单次写入内容字符上限生效。 */
    @Test
    fun `单次写入字符上限`() {
        val failure = append("a".repeat(3_501))
        assertEquals(
            AgentToolErrorCodes.MEMORY_CONTENT_TOO_LARGE,
            assertIs<AgentMemoryWriteResult.Failure>(failure).code,
        )
    }

    /** 作用域内容字节上限生效。 */
    @Test
    fun `作用域内容字节上限`() {
        store.entries["agent-memory/global"] = "a".repeat(65 * 1024)
        val failure = append("b")
        assertEquals(AgentToolErrorCodes.MEMORY_TOO_LARGE, assertIs<AgentMemoryWriteResult.Failure>(failure).code)
    }

    /** 作用域行数上限生效。 */
    @Test
    fun `作用域行数上限`() {
        store.entries["agent-memory/global"] = (1..2_001).joinToString(separator = "\n") { "x" }
        val failure = append("b")
        assertEquals(AgentToolErrorCodes.MEMORY_LINE_LIMIT, assertIs<AgentMemoryWriteResult.Failure>(failure).code)
    }

    /** 作用域数量上限生效。 */
    @Test
    fun `作用域数量上限`() {
        for (index in 1..AgentMemoryRepository.MAX_SCOPES) {
            scope = AgentMemoryScope.Namespace("space" + index)
            assertIs<AgentMemoryWriteResult.Success>(append("value"))
        }
        scope = AgentMemoryScope.Namespace("space-overflow")
        val failure = append("value")
        assertEquals(AgentToolErrorCodes.MEMORY_SCOPE_LIMIT, assertIs<AgentMemoryWriteResult.Failure>(failure).code)
    }

    /** 检索返回命中行并标注模式。 */
    @Test
    fun `检索返回命中行`() {
        append("alpha\nneedle\nomega")
        val result = repository.read("needle", 1, 32_000)
        val page = assertIs<AgentMemoryReadResult.Success>(result).page
        assertTrue(page.content.contains("needle"))
        assertEquals(1, page.matchedLines)
        assertEquals(1, page.startLine)
    }

    /** 关键词检索按原文行号续读，避免返回同一页。 */
    @Test
    fun searchResumesFromSourceLine() {
        append("first needle\ncontext\nsecond needle\nend")
        val page = assertIs<AgentMemoryReadResult.Success>(repository.read("needle", 3, 32000)).page
        assertEquals(3, page.startLine)
        assertTrue(page.content.contains("3: second needle"))
        assertTrue(!page.content.contains("first needle"))
    }

    /** 历史内容保留，关键词上下文和局部更新不得跨分区。 */
    @Test
    fun sectionRoundTrip() {
        append("旧记录\n# 核心记忆\n中文\n# 阶段摘要\n第一周")
        val before = repository.snapshot()
        val write = repository.write(AgentMemoryMutation.Append(before.revision, "任务甲", MemorySection.FOCUS))
        val snapshot = assertIs<AgentMemoryWriteResult.Success>(write).snapshot
        assertTrue(snapshot.content.startsWith(before.content))
        val result = repository.read("任务", 1, 32000, MemorySection.FOCUS)
        val page = assertIs<AgentMemoryReadResult.Success>(result).page
        assertEquals("6: # 当前重点\n7: 任务甲", page.content)
        assertIs<AgentMemoryWriteResult.Failure>(
            repository.write(AgentMemoryMutation.ReplaceRange(snapshot.revision, 5, 7, "", MemorySection.FOCUS)),
        )
        assertIs<AgentMemoryWriteResult.Success>(
            repository.write(AgentMemoryMutation.ReplaceRange(snapshot.revision, 7, 7, "", MemorySection.FOCUS)),
        )
        assertEquals(before.content + "\n# 当前重点", repository.snapshot().content)
        assertIs<AgentMemoryWriteResult.Conflict>(repository.write(AgentMemoryMutation.Append(before.revision, "旧版本", MemorySection.FOCUS)))
    }

    /** 分页读取从指定行开始。 */
    @Test
    fun `分页读取从指定行开始`() {
        append((1..100).joinToString(separator = "\n") { line -> "line-" + line })
        val page = assertIs<AgentMemoryReadResult.Success>(repository.read(null, 50, 32_000)).page
        assertEquals(50, page.startLine)
        assertTrue(page.content.startsWith("50: line-50"))
    }

    /** 存储读取失败返回失败结果。 */
    @Test
    fun `存储读取失败返回失败结果`() {
        store.failReads = true
        val result = repository.read(null, 1, 12_000)
        assertEquals(
            AgentToolErrorCodes.MEMORY_READ_FAILED,
            assertIs<AgentMemoryReadResult.Failure>(result).code,
        )
    }
}
