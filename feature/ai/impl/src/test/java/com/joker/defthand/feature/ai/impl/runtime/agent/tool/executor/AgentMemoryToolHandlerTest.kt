package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 记忆工具执行器测试。
 *
 * 覆盖参数解码、读取载荷、追加写入、版本冲突回传、行范围校验与作用域隔离，
 * 确认记忆工具在无设备环境中返回结构化结果。
 *
 * @author Joker.X
 */
class AgentMemoryToolHandlerTest {

    /** 记忆存储假实现。 */
    private val store = FakeAgentMemoryStore()

    /** 当前作用域。 */
    private var scope: AgentMemoryScope = AgentMemoryScope.Global

    /** 记忆仓库。 */
    private val repository = AgentMemoryRepository(store, AgentMemoryScopeSource { scope })

    /** 读取执行器。 */
    private val readHandler = MemoryGetToolHandler(repository)

    /** 写入执行器。 */
    private val writeHandler = MemoryWriteToolHandler(repository)

    /**
     * 构造读取参数。
     *
     * @param query 检索文本
     * @return 参数 JSON
     * @author Joker.X
     */
    private fun readArguments(query: String? = null): JsonObject = buildJsonObject {
        query?.let { value -> put("query", value) }
    }

    /**
     * 构造写入参数。
     *
     * @param mode 写入方式
     * @param revision 版本
     * @param content 内容
     * @param startLine 替换首行
     * @param endLine 替换末行
     * @return 参数 JSON
     * @author Joker.X
     */
    private fun writeArguments(
        mode: String,
        revision: String,
        content: String? = null,
        startLine: Int? = null,
        endLine: Int? = null,
    ): JsonObject = buildJsonObject {
        put("mode", mode)
        put("revision", revision)
        content?.let { value -> put("content", value) }
        startLine?.let { value -> put("start_line", value) }
        endLine?.let { value -> put("end_line", value) }
    }

    /**
     * 读取当前版本。
     *
     * @return 版本摘要
     * @author Joker.X
     */
    private suspend fun currentRevision(): String {
        val outcome = readHandler.execute(readArguments())
        return assertNotNull(outcome.payload["revision"]).jsonPrimitive.content
    }

    /** 读取空记忆返回版本与零行。 */
    @Test
    fun `读取空记忆返回版本`() = runBlocking {
        val outcome = readHandler.execute(readArguments())
        assertEquals(null, outcome.codeOrNull())
        assertTrue(currentRevision().isNotBlank())
        assertEquals("0", outcome.payload["line_count"]?.jsonPrimitive?.contentOrNull)
    }

    /** 追加写入后可读取内容。 */
    @Test
    fun `追加写入后可读取内容`() = runBlocking {
        val revision = currentRevision()
        val written = writeHandler.execute(writeArguments("append", revision, content = "hello"))
        assertEquals(null, written.codeOrNull())
        val read = readHandler.execute(readArguments())
        assertTrue(read.payload["content"]?.jsonPrimitive?.content.orEmpty().contains("hello"))
        assertFalse(revision == currentRevision())
    }

    /** 版本冲突回传当前版本。 */
    @Test
    fun `版本冲突回传当前版本`() = runBlocking {
        val revision = currentRevision()
        writeHandler.execute(writeArguments("append", revision, content = "stable"))
        val conflict = writeHandler.execute(writeArguments("append", "0".repeat(64), content = "changed"))
        assertEquals(AgentToolErrorCodes.MEMORY_REVISION_CONFLICT, conflict.codeOrNull())
        assertEquals(currentRevision(), conflict.payload["revision"]?.jsonPrimitive?.contentOrNull)
    }

    /** 替换行缺少行号时返回参数错误。 */
    @Test
    fun `替换行缺少行号返回参数错误`() = runBlocking {
        val revision = currentRevision()
        val outcome = writeHandler.execute(writeArguments("replace_range", revision, content = "x"))
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, outcome.codeOrNull())
    }

    /** 替换行按当前行号生效。 */
    @Test
    fun `替换行按当前行号生效`() = runBlocking {
        writeHandler.execute(writeArguments("append", currentRevision(), content = "alpha\nbeta"))
        val outcome = writeHandler.execute(
            writeArguments("replace_range", currentRevision(), content = "BETA", startLine = 2, endLine = 2),
        )
        assertEquals(null, outcome.codeOrNull())
        val read = readHandler.execute(readArguments())
        assertTrue(read.payload["content"]?.jsonPrimitive?.content.orEmpty().contains("2: BETA"))
    }

    /** 非法写入方式按参数错误返回。 */
    @Test
    fun `非法写入方式返回参数错误`() = runBlocking {
        val outcome = writeHandler.execute(writeArguments("bogus", currentRevision()))
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, outcome.codeOrNull())
    }

    /** 单次内容超过字符上限被拒绝。 */
    @Test
    fun `单次内容超过字符上限`() = runBlocking {
        val outcome = writeHandler.execute(writeArguments("append", currentRevision(), content = "a".repeat(3_501)))
        assertEquals(AgentToolErrorCodes.MEMORY_CONTENT_TOO_LARGE, outcome.codeOrNull())
    }

    /** 检索模式返回命中行。 */
    @Test
    fun `检索模式返回命中行`() = runBlocking {
        writeHandler.execute(writeArguments("append", currentRevision(), content = "alpha\nneedle"))
        val outcome = readHandler.execute(readArguments("needle"))
        assertEquals("search", outcome.payload["mode"]?.jsonPrimitive?.contentOrNull)
        assertTrue(outcome.payload["content"]?.jsonPrimitive?.content.orEmpty().contains("needle"))
    }

    /** 会话作用域与全局作用域隔离。 */
    @Test
    fun `会话作用域与全局作用域隔离`() = runBlocking {
        writeHandler.execute(writeArguments("append", currentRevision(), content = "global"))
        scope = AgentMemoryScope.Session("session-1")
        val sessionRead = readHandler.execute(readArguments())
        assertEquals("0", sessionRead.payload["line_count"]?.jsonPrimitive?.contentOrNull)
        writeHandler.execute(writeArguments("append", currentRevision(), content = "session"))
        scope = AgentMemoryScope.Global
        val globalRead = readHandler.execute(readArguments())
        assertEquals("1: global", globalRead.payload["content"]?.jsonPrimitive?.contentOrNull)
    }
}
