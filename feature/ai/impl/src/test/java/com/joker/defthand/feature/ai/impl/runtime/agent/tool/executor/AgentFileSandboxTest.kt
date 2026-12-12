package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Test

/**
 * 文件沙箱测试。
 *
 * 覆盖允许范围内的相对与绝对路径、上级目录穿越、越界绝对路径、URI 与符号链接逃逸，
 * 确认越界访问返回明确原因码。
 *
 * @author Joker.X
 */
class AgentFileSandboxTest {

    /** 测试创建的临时目录。 */
    private val created: MutableList<File> = mutableListOf()

    /**
     * 创建临时目录。
     *
     * @return 临时目录
     * @author Joker.X
     */
    private fun newDirectory(): File = Files.createTempDirectory("agent-sandbox").toFile()
        .also { directory -> created += directory }

    /** 清理临时目录。 */
    @After
    fun cleanup() {
        created.forEach { directory -> runCatching { directory.deleteRecursively() } }
    }

    /** 相对路径解析到根目录内。 */
    @Test
    fun `相对路径解析到根目录`() {
        val root = newDirectory()
        val sandbox = agentFileSandboxOf(root)
        val resolved = sandbox.resolve("notes/a.txt")
        assertTrue(resolved.path.startsWith(root.canonicalPath))
    }

    /** 上级目录穿越被拒绝。 */
    @Test
    fun `上级目录穿越被拒绝`() {
        val sandbox = agentFileSandboxOf(newDirectory())
        val failure = assertFailsWith<AgentFileToolException> { sandbox.resolve("../escape.txt") }
        assertEquals(AgentToolErrorCodes.PATH_OUTSIDE_SANDBOX, failure.code)
    }

    /** 越界绝对路径被拒绝。 */
    @Test
    fun `越界绝对路径被拒绝`() {
        val sandbox = agentFileSandboxOf(newDirectory())
        val failure = assertFailsWith<AgentFileToolException> { sandbox.resolve("/etc/hosts") }
        assertEquals(AgentToolErrorCodes.PATH_OUTSIDE_SANDBOX, failure.code)
    }

    /** content URI 不被文件工具接受。 */
    @Test
    fun `URI 不被文件工具接受`() {
        val sandbox = agentFileSandboxOf(newDirectory())
        val failure = assertFailsWith<AgentFileToolException> { sandbox.resolve("content://media/external/images/1") }
        assertEquals(AgentToolErrorCodes.INVALID_PATH, failure.code)
    }

    /** 越界工作目录被拒绝。 */
    @Test
    fun `越界工作目录被拒绝`() {
        val sandbox = agentFileSandboxOf(newDirectory())
        val failure = assertFailsWith<AgentFileToolException> { sandbox.resolve("a.txt", "../outside") }
        assertEquals(AgentToolErrorCodes.PATH_OUTSIDE_SANDBOX, failure.code)
    }

    /** 符号链接无法把访问引向根目录之外。 */
    @Test
    fun `符号链接逃逸被拒绝`() {
        val root = newDirectory()
        val outside = newDirectory()
        val link = File(root, "link")
        val linked = runCatching { Files.createSymbolicLink(link.toPath(), outside.toPath()) }.isSuccess
        if (!linked) return
        val sandbox = agentFileSandboxOf(root)
        val failure = assertFailsWith<AgentFileToolException> { sandbox.resolve("link/secret.txt") }
        assertEquals(AgentToolErrorCodes.PATH_OUTSIDE_SANDBOX, failure.code)
    }

    /** 写入目标父目录在沙箱内创建。 */
    @Test
    fun `写入目标父目录自动创建`() {
        val root = newDirectory()
        val sandbox = agentFileSandboxOf(root)
        val target = sandbox.resolveForWrite("nested/dir/a.txt")
        assertTrue(target.parentFile?.isDirectory == true)
        assertTrue(target.path.startsWith(root.canonicalPath))
    }
}
