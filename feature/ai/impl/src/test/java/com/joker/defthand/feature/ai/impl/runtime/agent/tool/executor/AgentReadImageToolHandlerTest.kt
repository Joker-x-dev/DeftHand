package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Test

/**
 * 读取图片工具执行器测试。
 *
 * 覆盖路径沙箱校验、content URI 透传、附件返回与失败映射，确认图片通道不绕过文件访问边界。
 *
 * @author Joker.X
 */
class AgentReadImageToolHandlerTest {

    /** 测试创建的临时目录。 */
    private val created: MutableList<File> = mutableListOf()

    /** 沙箱根目录。 */
    private val root: File = Files.createTempDirectory("agent-read-image").toFile()
        .also { directory -> created += directory }

    /** 图片附件通道假实现。 */
    private val images = FakeAgentImageAttachmentSource()

    /** 读取图片执行器。 */
    private val handler = ReadImageToolHandler(agentFileSandboxOf(root), images)

    /**
     * 构造读取参数。
     *
     * @param path 图片路径或 URI
     * @return 参数 JSON
     * @author Joker.X
     */
    private fun arguments(path: String): JsonObject = buildJsonObject { put("path", path) }

    /** 清理临时目录。 */
    @After
    fun cleanup() {
        created.forEach { directory -> runCatching { directory.deleteRecursively() } }
    }

    /** 沙箱内图片返回视觉附件。 */
    @Test
    fun `沙箱内图片返回视觉附件`() = runBlocking {
        val file = File(root, "pic.png")
        file.writeBytes(byteArrayOf(1, 2, 3))
        val outcome = handler.execute(arguments("pic.png"))
        assertEquals(null, outcome.codeOrNull())
        assertEquals(1, outcome.images.size)
        assertTrue(outcome.sensitive)
        assertEquals("true", outcome.payload["image_attached"]?.jsonPrimitive?.content)
        assertEquals(file.canonicalPath, images.references.single())
    }

    /** 越界路径被拒绝且不触发读取。 */
    @Test
    fun `越界路径被拒绝`() = runBlocking {
        val outcome = handler.execute(arguments("../escape.png"))
        assertEquals(AgentToolErrorCodes.IMAGE_PATH_DENIED, outcome.codeOrNull())
        assertTrue(images.references.isEmpty())
    }

    /** content URI 交给附件通道按其授权读取。 */
    @Test
    fun `content URI 透传`() = runBlocking {
        val uri = "content://media/external/images/media/1"
        assertEquals(null, handler.execute(arguments(uri)).codeOrNull())
        assertEquals(uri, images.references.single())
    }

    /** 不支持的方案被拒绝。 */
    @Test
    fun `不支持的网络方案被拒绝`() = runBlocking {
        val outcome = handler.execute(arguments("https://example.com/a.png"))
        assertEquals(AgentToolErrorCodes.IMAGE_PATH_DENIED, outcome.codeOrNull())
    }

    /** 空路径被拒绝。 */
    @Test
    fun `空路径被拒绝`() = runBlocking {
        val outcome = handler.execute(arguments("   "))
        assertEquals(AgentToolErrorCodes.INVALID_PATH, outcome.codeOrNull())
    }

    /** 体积超限映射为独立原因码。 */
    @Test
    fun `体积超限映射原因码`() = runBlocking {
        images.result = AgentImageAttachment.TooLarge
        val outcome = handler.execute(arguments("content://media/external/images/media/2"))
        assertEquals(AgentToolErrorCodes.IMAGE_TOO_LARGE, outcome.codeOrNull())
    }

    /** 未授权映射为独立原因码。 */
    @Test
    fun `未授权映射原因码`() = runBlocking {
        images.result = AgentImageAttachment.AccessDenied
        val outcome = handler.execute(arguments("content://media/external/images/media/3"))
        assertEquals(AgentToolErrorCodes.IMAGE_ACCESS_DENIED, outcome.codeOrNull())
    }
}
