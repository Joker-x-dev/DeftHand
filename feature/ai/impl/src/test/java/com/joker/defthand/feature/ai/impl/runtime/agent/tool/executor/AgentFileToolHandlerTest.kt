package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Test

/**
 * 文件工具执行器测试。
 *
 * 覆盖执行环境校验、必填参数解码、写入后读取与目录默认工作区，确认参数错误与能力限制
 * 以结构化原因码返回。
 *
 * @author Joker.X
 */
class AgentFileToolHandlerTest {

    /** 测试创建的临时目录。 */
    private val created: MutableList<File> = mutableListOf()

    /** 沙箱根目录。 */
    private val root: File = Files.createTempDirectory("agent-file-handler").toFile()
        .also { directory -> created += directory }

    /** 文件访问沙箱。 */
    private val sandbox = agentFileSandboxOf(root)

    /** 文件操作层。 */
    private val operations = AgentFileToolOperations(sandbox)

    /** 读取执行器。 */
    private val readHandler = ReadFileToolHandler(operations)

    /** 写入执行器。 */
    private val writeHandler = WriteFileToolHandler(operations)

    /** 目录列举执行器。 */
    private val listHandler = ListDirectoryToolHandler(operations)

    /** 路径模式查找执行器。 */
    private val globHandler = GlobFilesToolHandler(AgentFileSearch(sandbox))

    /** 清理临时目录。 */
    @After
    fun cleanup() {
        created.forEach { directory -> runCatching { directory.deleteRecursively() } }
    }

    /** 非 Android 环境被拒绝。 */
    @Test
    fun `非 Android 环境被拒绝`() = runBlocking {
        val outcome = readHandler.execute(
            buildJsonObject {
                put("path", "a.txt")
                put("environment", "linux")
            },
        )
        assertEquals(AgentToolErrorCodes.ENVIRONMENT_UNSUPPORTED, outcome.codeOrNull())
    }

    /** 请求 Root 身份时明确拒绝，禁止按普通用户继续写入。 */
    @Test
    fun rootFileIdentityRejected() = runBlocking {
        val outcome = writeHandler.execute(buildJsonObject {
            put("path", "never.txt")
            put("identity", "root")
            put("content", "test")
        })
        assertEquals(AgentToolErrorCodes.ENVIRONMENT_UNSUPPORTED, outcome.codeOrNull())
        kotlin.test.assertFalse(File(root, "never.txt").exists())
    }

    /** 缺少必填参数返回参数错误。 */
    @Test
    fun `缺少必填参数返回参数错误`() = runBlocking {
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, readHandler.execute(JsonObject(emptyMap())).codeOrNull())
    }

    /** 写入后读取内容。 */
    @Test
    fun `写入后读取内容`() = runBlocking {
        val written = writeHandler.execute(
            buildJsonObject {
                put("path", "note.txt")
                put("content", "hello")
            },
        )
        assertEquals(null, written.codeOrNull())
        val read = readHandler.execute(buildJsonObject { put("path", "note.txt") })
        assertEquals("hello", read.payload["content"]?.jsonPrimitive?.contentOrNull)
        assertEquals("user", read.payload["identity"]?.jsonPrimitive?.contentOrNull)
    }

    /** 目录列举省略路径时使用默认工作区。 */
    @Test
    fun `目录列举默认工作区`() = runBlocking {
        File(root, "a.txt").writeText("a")
        val outcome = listHandler.execute(JsonObject(emptyMap()))
        assertEquals(null, outcome.codeOrNull())
        assertTrue(outcome.payload["entries"].toString().contains("a.txt"))
    }

    /** 空模式返回参数错误。 */
    @Test
    fun `空模式返回参数错误`() = runBlocking {
        val outcome = globHandler.execute(buildJsonObject { put("pattern", "") })
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, outcome.codeOrNull())
    }
}
