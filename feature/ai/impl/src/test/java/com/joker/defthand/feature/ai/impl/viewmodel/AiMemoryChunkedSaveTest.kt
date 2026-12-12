package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryMutation
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryScope
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryScopeSource
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryWriteResult
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.FakeAgentMemoryStore
import kotlin.test.assertEquals
import kotlin.test.assertIs
import org.junit.Test
import com.joker.defthand.feature.ai.impl.model.AiMemoryContentChunker

/**
 * 记忆分块保存测试。
 *
 * 按记忆管理页的保存流程驱动真实记忆仓库：首块替换或追加，其余块依次追加，验证整篇保存、覆盖保存
 * 与清空保存后的仓库内容与草稿逐字一致。
 *
 * @author Joker.X
 */
class AiMemoryChunkedSaveTest {

    /** 记忆存储假实现。 */
    private val store = FakeAgentMemoryStore()

    /** 记忆仓库。 */
    private val repository = AgentMemoryRepository(store, AgentMemoryScopeSource { AgentMemoryScope.Global })

    /**
     * 按页面保存流程写入整篇内容。
     *
     * @param content 待写入内容
     * @author Joker.X
     */
    private fun saveAsPage(content: String) {
        val current = repository.snapshot()
        val chunks = AiMemoryContentChunker.chunk(content)
        if (chunks.isEmpty()) {
            assertIs<AgentMemoryWriteResult.Success>(
                repository.write(AgentMemoryMutation.Clear(current.revision)),
            )
            return
        }
        var revision = current.revision
        val first = if (current.lineCount == 0) {
            AgentMemoryMutation.Append(revision, chunks.first())
        } else {
            AgentMemoryMutation.ReplaceRange(revision, 1, current.lineCount, chunks.first())
        }
        revision = assertIs<AgentMemoryWriteResult.Success>(repository.write(first)).snapshot.revision
        chunks.drop(1).forEach { chunk ->
            revision = assertIs<AgentMemoryWriteResult.Success>(
                repository.write(AgentMemoryMutation.Append(revision, chunk)),
            ).snapshot.revision
        }
    }

    /** 空作用域保存长内容后与草稿一致。 */
    @Test
    fun `空作用域保存长内容后一致`() {
        val content = buildContent(lineCount = 300, lineLength = 40)
        saveAsPage(content)
        assertEquals(content, repository.snapshot().content)
    }

    /** 覆盖保存长内容后与草稿一致。 */
    @Test
    fun `覆盖保存长内容后一致`() {
        saveAsPage("旧内容\n第二行")
        val content = buildContent(lineCount = 260, lineLength = 35)
        saveAsPage(content)
        assertEquals(content, repository.snapshot().content)
    }

    /** 含空行与末尾换行的内容逐字还原。 */
    @Test
    fun `保留空行与末尾换行`() {
        val content = "第一段\n\n第三行\n" + buildContent(lineCount = 120, lineLength = 25) + "\n\n结束\n"
        saveAsPage(content)
        assertEquals(content, repository.snapshot().content)
    }

    /** 保存空内容后作用域被清空。 */
    @Test
    fun `保存空内容清空作用域`() {
        saveAsPage("待清空内容")
        saveAsPage("")
        assertEquals("", repository.snapshot().content)
    }

    /** 重复保存同一内容保持稳定。 */
    @Test
    fun `重复保存同一内容保持稳定`() {
        val content = buildContent(lineCount = 180, lineLength = 30)
        saveAsPage(content)
        saveAsPage(content)
        assertEquals(content, repository.snapshot().content)
    }

    /**
     * 构造指定行数与行长的记忆内容。
     *
     * @param lineCount 行数
     * @param lineLength 每行字符数
     * @return 由等长行组合的内容
     * @author Joker.X
     */
    private fun buildContent(lineCount: Int, lineLength: Int): String =
        (1..lineCount).joinToString("\n") { index -> (index % 10).toString().repeat(lineLength) }
}
