package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.concurrent.CancellationException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.message

/**
 * SSE 分帧读取测试。
 *
 * 流式响应的分帧是协议解析的唯一入口，分块边界、粘包、空行与结束标记处理错误会直接导致
 * 模型输出丢失或流悬挂，因此逐项覆盖。
 *
 * @author Joker.X
 */
class ProviderSseReaderTest {

    /** 单个数据行派发为一次事件。 */
    @Test
    fun `单个数据行派发一次事件`() {
        val events = readEvents("data: {\"a\":1}\n\n")
        assertEquals(listOf("" to "{\"a\":1}"), events)
    }

    /** 事件名与数据一起派发。 */
    @Test
    fun `事件名随数据派发`() {
        val events = readEvents("event: message\ndata: hello\n\n")
        assertEquals(listOf("message" to "hello"), events)
    }

    /** 连续数据行以换行拼接为同一事件。 */
    @Test
    fun `连续数据行拼接为同一事件`() {
        val events = readEvents("data: first\ndata: second\n\n")
        assertEquals(listOf("" to "first\nsecond"), events)
    }

    /** 多个事件在同一个读取分块中到达时不粘连。 */
    @Test
    fun `粘包分块按空行拆分`() {
        val events = readEvents("data: one\n\ndata: two\n\ndata: three\n\n")
        assertEquals(listOf("" to "one", "" to "two", "" to "three"), events)
    }

    /** 逐字节到达的分块同样解析出完整事件。 */
    @Test
    fun `分块到达保持事件完整`() {
        val payload = "event: delta\ndata: {\"x\":1}\n\ndata: {\"y\":2}\n\n"
        val events = readEvents(payload, chunkSize = 1)
        assertEquals(listOf("delta" to "{\"x\":1}", "" to "{\"y\":2}"), events)
    }

    /** 连续空行不产生空事件。 */
    @Test
    fun `连续空行忽略空事件`() {
        val events = readEvents("data: one\n\n\n\ndata: two\n\n")
        assertEquals(listOf("" to "one", "" to "two"), events)
    }

    /** 注释行与其它字段不进入事件数据。 */
    @Test
    fun `注释行不进入事件数据`() {
        val events = readEvents(": keepalive\nid: 7\ndata: value\n\n")
        assertEquals(listOf("" to "value"), events)
    }

    /** 流结束时派发无尾随空行的残留事件。 */
    @Test
    fun `流结束派发残留事件`() {
        val events = readEvents("data: tail")
        assertEquals(listOf("" to "tail"), events)
    }

    /** 兼容 CRLF 换行。 */
    @Test
    fun `CRLF 换行按行拆分`() {
        val events = readEvents("data: one\r\n\r\ndata: two\r\n\r\n")
        assertEquals(listOf("" to "one", "" to "two"), events)
    }

    /** 回调返回 false 时停止读取后续事件。 */
    @Test
    fun `回调返回 false 结束读取`() {
        val received = mutableListOf<String>()
        val stream = ByteArrayInputStream("data: one\n\ndata: [DONE]\n\ndata: never\n\n".toByteArray())
        readProviderSse(stream, FakeAgentRunControl()) { _, data ->
            received += data
            data != "[DONE]"
        }
        assertEquals(listOf("one", "[DONE]"), received)
    }

    /** 运行取消时抛出取消异常并停止读取。 */
    @Test
    fun `取消后停止读取并抛出取消异常`() {
        val control = FakeAgentRunControl()
        val received = mutableListOf<String>()
        val stream = ByteArrayInputStream("data: one\n\ndata: two\n\n".toByteArray())
        assertFailsWith<CancellationException> {
            readProviderSse(stream, control) { _, data ->
                received += data
                control.cancel()
                true
            }
        }
        assertEquals(listOf("one"), received)
    }

    /**
     * 读取全部事件。
     *
     * @param payload SSE 文本
     * @param chunkSize 每次读取的字节数
     * @return 事件名与数据组成的序列
     * @author Joker.X
     */
    private fun readEvents(payload: String, chunkSize: Int = Int.MAX_VALUE): List<Pair<String, String>> {
        val events = mutableListOf<Pair<String, String>>()
        val bytes = payload.toByteArray(Charsets.UTF_8)
        val stream: InputStream = if (chunkSize >= bytes.size) {
            ByteArrayInputStream(bytes)
        } else {
            ChunkedStream(bytes, chunkSize)
        }
        readProviderSse(stream, FakeAgentRunControl()) { event, data ->
            events += event to data
            true
        }
        return events
    }

    /**
     * 按固定字节数返回数据的输入流。
     *
     * @param bytes 原始字节
     * @param chunkSize 每次最多返回的字节数
     * @author Joker.X
     */
    private class ChunkedStream(
        private val bytes: ByteArray,
        private val chunkSize: Int,
    ) : InputStream() {

        /** 当前读取位置。 */
        private var position = 0

        /** 读取单个字节。 */
        override fun read(): Int = if (position >= bytes.size) -1 else bytes[position++].toInt() and 0xFF

        /** 读取一段字节，模拟网络分块到达。 */
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (position >= bytes.size) return -1
            val count = minOf(chunkSize, length, bytes.size - position)
            bytes.copyInto(buffer, offset, position, position + count)
            position += count
            return count
        }
    }
}
