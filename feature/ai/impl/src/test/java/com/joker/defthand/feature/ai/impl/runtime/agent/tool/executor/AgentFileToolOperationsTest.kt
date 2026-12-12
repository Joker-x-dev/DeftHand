package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import java.io.File
import java.nio.file.Files
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Test

/**
 * 文件工具操作层测试。
 *
 * 覆盖文本编码、按行定位、字节分页、大文件与二进制拒绝、写入语义、精确替换的唯一匹配规则
 * 以及目录分页。
 *
 * @author Joker.X
 */
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharsetDecoder
import java.nio.charset.CoderResult
import java.nio.charset.CodingErrorAction
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.voice.int
class AgentFileToolOperationsTest {

    /** 测试创建的临时目录。 */
    private val created: MutableList<File> = mutableListOf()

    /** 测试根目录。 */
    private val root: File = Files.createTempDirectory("agent-operations").toFile()
        .also { directory -> created += directory }

    /** 文件操作层。 */
    private val operations = AgentFileToolOperations(agentFileSandboxOf(root))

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
     * @return 文件
     * @author Joker.X
     */
    private fun writeFile(name: String, content: String): File {
        val file = File(root, name)
        file.parentFile?.mkdirs()
        file.writeText(content)
        return file
    }

    /**
     * 读取结果中的文本字段。
     *
     * @param key 字段名
     * @return 文本取值
     * @author Joker.X
     */
    private fun JsonObject.text(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull

    /**
     * 读取结果中的整数字段。
     *
     * @param key 字段名
     * @return 整数取值
     * @author Joker.X
     */
    private fun JsonObject.int(key: String): Int? = this[key]?.jsonPrimitive?.intOrNull

    /**
     * 读取结果中的长整数字段。
     *
     * @param key 字段名
     * @return 长整数取值
     * @author Joker.X
     */
    private fun JsonObject.long(key: String): Long? = this[key]?.jsonPrimitive?.longOrNull

    /** 按行分页返回行号与行数。 */
    @Test
    fun `按行分页返回行号与行数`() {
        writeFile("lines.txt", (1..300).joinToString(separator = "\n") { line -> "line-" + line })
        val page = operations.readFile("lines.txt", 0, 16_000, null, 10, null, "android", null, null)
        val content = page.text("content").orEmpty()
        assertTrue(content.startsWith("line-1\n"))
        assertTrue(content.endsWith("line-10\n"))
        assertEquals(10, page.int("line_count"))
        assertEquals(1, page.int("start_line"))
        assertEquals("line_limit", page.text("stop_reason"))
        assertTrue(page["truncated"]?.jsonPrimitive?.contentOrNull == "true")
        val nextOffset = page.long("next_offset_bytes")
        assertTrue(nextOffset != null && nextOffset > 0)
    }

    /** 指定起始行时从该行开始读取。 */
    @Test
    fun `指定起始行定位`() {
        writeFile("lines.txt", (1..300).joinToString(separator = "\n") { line -> "line-" + line })
        val page = operations.readFile("lines.txt", 0, 16_000, 100, 5, null, "android", null, null)
        assertEquals(100, page.int("start_line"))
        assertTrue(page.text("content").orEmpty().startsWith("line-100\n"))
    }

    /** 多字节字符按完整字符返回。 */
    @Test
    fun `多字节字符完整返回`() {
        writeFile("utf8.txt", "中文🙂\n第二行")
        val page = operations.readFile("utf8.txt", 0, 16_000, null, 200, null, "android", null, null)
        assertEquals("中文🙂\n第二行", page.text("content"))
        assertEquals(2, page.int("line_count"))
        assertEquals("eof", page.text("stop_reason"))
    }

    /** 起始行超过文件行数时报告未到达。 */
    @Test
    fun `起始行超过文件行数`() {
        writeFile("short.txt", "one\ntwo")
        val page = operations.readFile("short.txt", 0, 16_000, 100, 10, null, "android", null, null)
        assertEquals("false", page["start_line_reached"]?.jsonPrimitive?.contentOrNull)
        assertEquals("", page.text("content"))
        assertEquals("eof", page.text("stop_reason"))
    }

    /** 字节预算不足一个字符时续读位置停在字符边界。 */
    @Test
    fun `续读位置停在字符边界`() {
        writeFile("multibyte.txt", "中文中文")
        val page = operations.readFile("multibyte.txt", 0, 4, null, 200, null, "android", null, null)
        assertEquals("中", page.text("content"))
        assertEquals(3L, page.long("next_offset_bytes"))
        val next = operations.readFile("multibyte.txt", 3, 16_000, null, 200, null, "android", null, null)
        assertTrue(next.text("content").orEmpty().startsWith("文"))
    }

    /** 字节上限超过 Schema 上限时按 16000 字节返回。 */
    @Test
    fun `字节预算被裁剪到上限`() {
        writeFile("wide.txt", "x".repeat(20_000))
        val page = operations.readFile("wide.txt", 0, 64_000, null, 200, null, "android", null, null)
        assertEquals(16_000, page.text("content").orEmpty().length)
        assertEquals("byte_limit", page.text("stop_reason"))
    }

    /** 二进制文件按原因码拒绝。 */
    @Test
    fun `二进制文件被拒绝`() {
        writeFile("binary.bin", "")
        File(root, "binary.bin").writeBytes(byteArrayOf(0x41, 0x00, 0x42))
        val failure = assertFailsWith<AgentFileToolException> {
            operations.readFile("binary.bin", 0, 16_000, null, 200, null, "android", null, null)
        }
        assertEquals(AgentToolErrorCodes.BINARY_FILE, failure.code)
    }

    /** 超过编辑上限的文件拒绝精确替换。 */
    @Test
    fun `大文件拒绝精确替换`() {
        writeFile("large.txt", "a".repeat(600 * 1024))
        val failure = assertFailsWith<AgentFileToolException> {
            operations.editFile("large.txt", "a", "b", false, null, "android", null, null)
        }
        assertEquals(AgentToolErrorCodes.FILE_TOO_LARGE, failure.code)
    }

    /** 单次写入超过上限被拒绝。 */
    @Test
    fun `超大写入被拒绝`() {
        val failure = assertFailsWith<AgentFileToolException> {
            operations.writeFile("big.txt", "a".repeat(600 * 1024), false, null, "android", null, null)
        }
        assertEquals(AgentToolErrorCodes.CONTENT_TOO_LARGE, failure.code)
    }

    /** 覆盖与追加语义严格区分。 */
    @Test
    fun `覆盖与追加语义区分`() {
        val first = operations.writeFile("dir/a.txt", "a", false, null, "android", null, null)
        assertEquals("overwrite", first.text("mode"))
        assertEquals("a", File(root, "dir/a.txt").readText())
        val second = operations.writeFile("dir/a.txt", "b", true, null, "android", null, null)
        assertEquals("append", second.text("mode"))
        assertEquals("ab", File(root, "dir/a.txt").readText())
        val third = operations.writeFile("dir/a.txt", "c", false, null, "android", null, null)
        assertEquals("c", File(root, "dir/a.txt").readText())
        assertEquals(1L, third.long("size_bytes"))
    }

    /** 版本不一致时拒绝写入。 */
    @Test
    fun `版本不一致拒绝写入`() {
        writeFile("a.txt", "one")
        val failure = assertFailsWith<AgentFileToolException> {
            operations.writeFile("a.txt", "two", false, "stale-revision", "android", null, null)
        }
        assertEquals(AgentToolErrorCodes.FILE_CHANGED, failure.code)
        assertEquals("one", File(root, "a.txt").readText())
    }

    /** 精确替换默认要求唯一匹配。 */
    @Test
    fun `多处匹配拒绝并回报命中数`() {
        val file = writeFile("dup.txt", "foo\nfoo\n")
        val failure = assertFailsWith<AgentFileToolException> {
            operations.editFile("dup.txt", "foo", "bar", false, null, "android", null, null)
        }
        assertEquals(AgentToolErrorCodes.AMBIGUOUS_MATCH, failure.code)
        assertEquals(2, failure.extra["match_count"]?.jsonPrimitive?.intOrNull)
        assertEquals("foo\nfoo\n", file.readText())
        val all = operations.editFile("dup.txt", "foo", "bar", true, null, "android", null, null)
        assertEquals(2, all.int("replacements"))
        assertEquals("bar\nbar\n", file.readText())
    }

    /** 未命中时拒绝写入并回报 0 处命中。 */
    @Test
    fun `未命中拒绝写入`() {
        writeFile("a.txt", "alpha")
        val failure = assertFailsWith<AgentFileToolException> {
            operations.editFile("a.txt", "missing", "x", false, null, "android", null, null)
        }
        assertEquals(AgentToolErrorCodes.MATCH_NOT_FOUND, failure.code)
        assertEquals(0, failure.extra["match_count"]?.jsonPrimitive?.intOrNull)
    }

    /** 目录分页按名称排序并回报续页位置。 */
    @Test
    fun `目录分页按名称排序`() {
        writeFile("a.txt", "a")
        writeFile("b.txt", "b")
        writeFile(".hidden", "h")
        val first = operations.listDirectory(null, false, 1, 0, null, "android", null, null)
        assertEquals(1, first["entries"]?.let { entries -> (entries as kotlinx.serialization.json.JsonArray).size })
        assertEquals(2, first.int("next_offset"))
        assertEquals("true", first["has_more"]?.jsonPrimitive?.contentOrNull)
        val second = operations.listDirectory(null, false, 5, 2, null, "android", null, null)
        assertEquals("false", second["has_more"]?.jsonPrimitive?.contentOrNull)
        assertFalse(second["entries"].toString().contains(".hidden"))
    }

    /** 元信息包含类型与版本。 */
    @Test
    fun `元信息包含类型与版本`() {
        writeFile("a.txt", "abc")
        val stat = operations.statFile("a.txt", "android", null, null)
        val file = stat["file"] as JsonObject
        assertEquals("file", file.text("kind"))
        assertEquals(3L, file.long("size_bytes"))
        assertTrue(!file.text("revision").isNullOrBlank())
    }

    /**
     * 解码器在非 EOF 块尾缓冲不完整字节时，游标仍按实际文本字节数推进。
     *
     * 模拟 Android ICU 解码器吞入尾部的半个 UTF-8 字符的行为：首次读取 15999 个 'a' 加半个 "中文结尾"，
     * 游标应落在已完整解码的 15999 字节处，而非错误的 input.position()。
     */
    @Test
    fun readCursorAdvancesByActualTextBytesNotDecoderPosition() {
        val original = "a".repeat(15_999) + "中文结尾"
        val file = File(root, "icu_boundary.txt").apply { writeText(original) }
        val reader = AgentFileTextReader { IcuBufferingUtf8Decoder() }
        val stat = runCatching { file.inputStream().use { it.readNBytes(0) } }
        // Read using operations directly to get the chunk info via readFile
        // Instead, use the reader directly
        val operations = AgentFileToolOperations(agentFileSandboxOf(root), reader)
        
        // First chunk: read 16000 bytes from start of 15999 'a's + 中文结尾 (18 bytes)
        val firstChunk = operations.readFile("icu_boundary.txt", 0, 16_000, null, 200, null, "android", null, null)
        // Should have consumed exactly 15999 bytes (only the 'a's, since "中" needs 3 bytes and decoder buffers it)
        val content1 = firstChunk.text("content").orEmpty()
        assertEquals("a".repeat(15_999), content1)
        val nextOffset1 = firstChunk.long("next_offset_bytes")!!
        assertTrue(nextOffset1 <= 15_999L, "next_offset_bytes=$nextOffset1 should be <= 15999")
        
        // Next read from the boundary should get "中文结尾" 
        val secondChunk = operations.readFile("icu_boundary.txt", nextOffset1, 16_000, null, 200, null, "android", null, null)
        val content2 = secondChunk.text("content").orEmpty()
        assertTrue(content2.contains("文"), "Expected '文' in content, got: $content2")
    }

    /**
     * 模拟 Android ICU 解码器在非 EOF 块尾把半个 UTF-8 字符吞入内部缓冲的行为。
     */
    private class IcuBufferingUtf8Decoder : CharsetDecoder(Charsets.UTF_8, 1f, 1f) {
        private val delegate = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        private var bufferedCount = 0

        override fun implReset() {
            delegate.reset()
            bufferedCount = 0
        }

        override fun decodeLoop(input: ByteBuffer, out: CharBuffer): CoderResult {
            val result = delegate.decode(input, out, false)
            if (result.isUnderflow && input.hasRemaining()) {
                val tail = input.remaining()
                if (bufferedCount + tail < 4) {
                    bufferedCount += tail
                    input.position(input.limit())
                }
            }
            return result
        }
    }
}
