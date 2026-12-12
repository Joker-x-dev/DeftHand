package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import java.io.File
import java.nio.file.Files
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Test

/**
 * 文件检索测试。
 *
 * 覆盖路径模式匹配规则、字面文本检索、大小写设置、二进制跳过与游标续查，
 * 确认结果范围不完整时给出明确标记。
 *
 * @author Joker.X
 */
class AgentFileSearchTest {

    /** 测试创建的临时目录。 */
    private val created: MutableList<File> = mutableListOf()

    /** 搜索根目录。 */
    private val root: File = Files.createTempDirectory("agent-search").toFile()
        .also { directory -> created += directory }

    /** 检索实现。 */
    private val search = AgentFileSearch(agentFileSandboxOf(root))

    /** 清理临时目录。 */
    @After
    fun cleanup() {
        created.forEach { directory -> runCatching { directory.deleteRecursively() } }
    }

    /**
     * 写入测试文本文件。
     *
     * @param name 相对路径
     * @param content 内容
     * @author Joker.X
     */
    private fun writeText(name: String, content: String) {
        val file = File(root, name)
        file.parentFile?.mkdirs()
        file.writeText(content)
    }

    /**
     * 读取结果中的匹配相对路径。
     *
     * @param payload 结果载荷
     * @return 相对路径列表
     * @author Joker.X
     */
    private fun matches(payload: JsonObject): List<String> =
        (payload["matches"] as JsonArray).map { element ->
            (element as JsonObject)["relative_path"]!!.jsonPrimitive.content
        }

    /** 双星号模式命中根目录与子目录文件。 */
    @Test
    fun `双星号模式跨目录匹配`() {
        writeText("a.txt", "alpha")
        writeText("sub/b.txt", "beta")
        writeText("sub/c.md", "gamma")
        val payload = search.globFiles(null, "**/*.txt", 80, null, false, "android", null, null)
        assertEquals(listOf("a.txt", "sub/b.txt"), matches(payload))
        assertEquals("true", payload["complete"]?.jsonPrimitive?.contentOrNull)
    }

    /** 单星号模式不跨目录。 */
    @Test
    fun `单星号模式不跨目录`() {
        writeText("a.txt", "alpha")
        writeText("sub/b.txt", "beta")
        val payload = search.globFiles(null, "*.txt", 80, null, false, "android", null, null)
        assertEquals(listOf("a.txt"), matches(payload))
    }

    /** 隐藏项默认跳过。 */
    @Test
    fun `隐藏项默认跳过`() {
        writeText(".hidden.md", "secret")
        writeText("visible.md", "open")
        val hiddenSkipped = search.globFiles(null, "**/*.md", 80, null, false, "android", null, null)
        assertEquals(listOf("visible.md"), matches(hiddenSkipped))
        val hiddenIncluded = search.globFiles(null, "**/*.md", 80, null, true, "android", null, null)
        assertTrue(matches(hiddenIncluded).contains(".hidden.md"))
    }

    /** 字面文本检索返回行号并跳过二进制文件。 */
    @Test
    fun `检索返回行号并跳过二进制`() {
        writeText("a.txt", "alpha\nneedle one\nomega")
        writeText("sub/b.txt", "needle two")
        val binary = File(root, "c.bin")
        binary.writeBytes(byteArrayOf(0x6e, 0x00, 0x6e))
        val payload = search.grepFiles(null, "needle", "**/*", 50, null, true, false, "android", null, null)
        val results = matches(payload)
        assertEquals(2, results.size)
        assertTrue(results.contains("a.txt"))
        assertTrue(results.contains("sub/b.txt"))
        assertTrue(payload["skipped"].toString().contains("c.bin"))
    }

    /** 大小写设置影响检索结果。 */
    @Test
    fun `大小写设置影响检索结果`() {
        writeText("a.txt", "NEEDLE")
        val sensitive = search.grepFiles(null, "needle", "**/*", 50, null, true, false, "android", null, null)
        assertEquals(0, matches(sensitive).size)
        val insensitive = search.grepFiles(null, "needle", "**/*", 50, null, false, false, "android", null, null)
        assertEquals(1, matches(insensitive).size)
    }

    /** 游标续查返回后续匹配。 */
    @Test
    fun `游标续查返回后续匹配`() {
        writeText("a.txt", "needle a")
        writeText("b.txt", "needle b")
        writeText("c.txt", "needle c")
        val first = search.grepFiles(null, "needle", "**/*", 1, null, true, false, "android", null, null)
        assertEquals(1, matches(first).size)
        assertEquals("true", first["truncated"]?.jsonPrimitive?.contentOrNull)
        val cursor = first["next_cursor"]?.jsonPrimitive?.contentOrNull
        assertTrue(!cursor.isNullOrBlank())
        val second = search.grepFiles(null, "needle", "**/*", 1, cursor, true, false, "android", null, null)
        assertEquals(1, matches(second).size)
        assertTrue(matches(second).single() != matches(first).single())
    }

    /** 查询条件变化使游标失效。 */
    @Test
    fun `查询条件变化使游标失效`() {
        writeText("a.txt", "needle a")
        writeText("b.txt", "needle b")
        val first = search.grepFiles(null, "needle", "**/*", 1, null, true, false, "android", null, null)
        val cursor = first["next_cursor"]!!.jsonPrimitive.content
        val failure = assertFailsWith<AgentFileToolException> {
            search.grepFiles(null, "other", "**/*", 1, cursor, true, false, "android", null, null)
        }
        assertEquals(AgentToolErrorCodes.STALE_CURSOR, failure.code)
    }

    /** 非法检索词被拒绝。 */
    @Test
    fun `非法检索词被拒绝`() {
        writeText("a.txt", "alpha")
        val failure = assertFailsWith<AgentFileToolException> {
            search.grepFiles(null, "line\nbreak", "**/*", 50, null, true, false, "android", null, null)
        }
        assertEquals(AgentToolErrorCodes.INVALID_QUERY, failure.code)
    }
}
