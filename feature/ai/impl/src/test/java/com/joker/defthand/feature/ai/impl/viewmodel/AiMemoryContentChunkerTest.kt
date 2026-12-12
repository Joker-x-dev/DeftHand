package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryRepository
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.model.AiMemoryContentChunker

/**
 * 记忆写入分块器测试。
 *
 * 覆盖空内容、单块、多块切分、块间拼接还原与超长行判定，确保整篇保存后的记忆与草稿逐字一致。
 *
 * @author Joker.X
 */
class AiMemoryContentChunkerTest {

    /** 单次写入上限。 */
    private val maxWriteChars = AgentMemoryRepository.MAX_WRITE_CONTENT_CHARS

    /** 空内容不产生写入块。 */
    @Test
    fun `空内容不产生写入块`() {
        assertTrue(AiMemoryContentChunker.chunk("").isEmpty())
    }

    /** 单行内容作为一个写入块。 */
    @Test
    fun `单行内容保持原样`() {
        val content = "偏好：先给结论，再补充依据。"
        assertEquals(listOf(content), AiMemoryContentChunker.chunk(content))
    }

    /** 末尾换行属于内容的一部分，切分后仍需保留。 */
    @Test
    fun `保留末尾换行`() {
        val content = "第一行\n第二行\n"
        assertEquals(listOf(content), AiMemoryContentChunker.chunk(content))
    }

    /** 前导空行属于内容的一部分，切分后仍需保留。 */
    @Test
    fun `保留前导空行`() {
        val content = "\n" + "a".repeat(10)
        assertEquals(listOf(content), AiMemoryContentChunker.chunk(content))
    }

    /** 全部由空行组成的内容逐字保留。 */
    @Test
    fun `保留全部空行`() {
        val content = "\n".repeat(999)
        assertEquals(listOf(content), AiMemoryContentChunker.chunk(content))
    }

    /** 超过单次写入上限时切成多个块，且每块不超过上限。 */
    @Test
    fun `超长内容切成多个写入块`() {
        val content = buildContent(lineCount = 400, lineLength = 30)
        val chunks = AiMemoryContentChunker.chunk(content)
        assertTrue(chunks.size > 1, "应切成多个写入块")
        chunks.forEach { chunk ->
            assertTrue(chunk.length <= maxWriteChars, "单块长度不得超过单次写入上限")
        }
    }

    /** 块间按行拼接后与草稿逐字一致。 */
    @Test
    fun `块间拼接还原草稿`() {
        val content = buildContent(lineCount = 400, lineLength = 30)
        assertEquals(content, AiMemoryContentChunker.chunk(content).joinToString("\n"))
    }

    /** 切分只发生在行边界，块内不插入额外换行。 */
    @Test
    fun `切分只发生在行边界`() {
        val content = buildContent(lineCount = 200, lineLength = 20)
        val chunks = AiMemoryContentChunker.chunk(content)
        val contentLines = content.split('\n')
        assertEquals(contentLines.size, chunks.flatMap { chunk -> chunk.split('\n') }.size)
        for (line in contentLines) {
            assertTrue(chunks.any { chunk -> chunk.split('\n').contains(line) }, "每行都应完整出现在某个块中")
        }
    }

    /** 恰好达到单次写入上限的单行可以写入。 */
    @Test
    fun `达到上限的单行可写入`() {
        val content = "a".repeat(maxWriteChars)
        assertFalse(AiMemoryContentChunker.hasOverlongLine(content))
        assertEquals(listOf(content), AiMemoryContentChunker.chunk(content))
    }

    /** 超过单次写入上限的单行无法通过任何写法保持原样。 */
    @Test
    fun `超过上限的单行被识别`() {
        val content = "a".repeat(maxWriteChars + 1)
        assertTrue(AiMemoryContentChunker.hasOverlongLine(content))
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
