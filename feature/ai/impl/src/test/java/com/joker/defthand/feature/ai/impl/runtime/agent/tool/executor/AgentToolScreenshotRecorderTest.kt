package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import android.graphics.Bitmap
import com.joker.defthand.feature.ai.api.file.AiImageDataSource
import com.joker.defthand.feature.ai.api.model.agent.ModelImage
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.api.repository.AiImageRepository
import java.io.File
import java.util.Base64
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import com.joker.defthand.feature.ai.impl.runtime.browser.screenshot

/**
 * 工具操作截图采集测试。
 *
 * 覆盖复用工具结果截图、复用观察快照、回退实时采集、落盘失败与空会话五种路径，
 * 并确认任何失败都只返回 null，不抛出到工具执行链路。
 *
 * @author Joker.X
 */
class AgentToolScreenshotRecorderTest {

    @Test
    fun reusesScreenshotFromToolResult() = runBlocking {
        val dataSource = FakeImageDataSource()
        val source = FakeScreenSource(AgentScreenCapture.CaptureFailed)
        val recorder = recorder(dataSource, source)

        val path = recorder.capture(
            conversationId = "conv-1",
            toolCallId = "call-1",
            toolName = "tap",
            startedAtMillis = 1_000L,
            result = ToolResult(content = "ok", images = listOf(image())),
        )

        assertEquals("ai/conv-1/call-1.jpg", path)
        assertArrayEquals(BYTES, dataSource.savedBytes)
        assertEquals(0, source.calls)
    }

    @Test
    fun reusesObservationCapturedDuringTool() = runBlocking {
        val dataSource = FakeImageDataSource()
        val source = FakeScreenSource(AgentScreenCapture.CaptureFailed)
        val observations = AgentToolObservationStore()
        observations.record(
            nodes = emptyList(),
            capturedAtMillis = 1_500L,
            screenshot = image(),
        )
        val recorder = recorder(dataSource, source, observations)

        val path = recorder.capture(
            conversationId = "conv-1",
            toolCallId = "call-1",
            toolName = "tap",
            startedAtMillis = 1_000L,
            result = ToolResult(content = "ok"),
        )

        assertEquals("ai/conv-1/call-1.jpg", path)
        assertEquals(0, source.calls)
    }

    @Test
    fun capturesCurrentScreenWhenNoScreenshotIsReusable() = runBlocking {
        val dataSource = FakeImageDataSource()
        val source = FakeScreenSource(
            AgentScreenCapture.Captured(packageName = "pkg", nodes = emptyList(), image = image()),
        )
        val observations = AgentToolObservationStore()
        // 旧快照早于本次工具开始，不能复用。
        observations.record(nodes = emptyList(), capturedAtMillis = 100L, screenshot = image())
        val recorder = recorder(dataSource, source, observations)

        val path = recorder.capture(
            conversationId = "conv-1",
            toolCallId = "call-1",
            toolName = "tap",
            startedAtMillis = 1_000L,
            result = ToolResult(content = "ok"),
        )

        assertEquals("ai/conv-1/call-1.jpg", path)
        assertEquals(1, source.calls)
    }

    @Test
    fun saveFailureReturnsNull() = runBlocking {
        val dataSource = FakeImageDataSource(saveResult = null)
        val recorder = recorder(dataSource, FakeScreenSource(AgentScreenCapture.CaptureFailed))

        val path = recorder.capture(
            conversationId = "conv-1",
            toolCallId = "call-1",
            toolName = "tap",
            startedAtMillis = 1_000L,
            result = ToolResult(content = "ok", images = listOf(image())),
        )

        assertNull(path)
    }

    @Test
    fun blankConversationSkipsCaptureAndSave() = runBlocking {
        val dataSource = FakeImageDataSource()
        val source = FakeScreenSource(AgentScreenCapture.Captured(packageName = "pkg", nodes = emptyList()))
        val recorder = recorder(dataSource, source)

        val path = recorder.capture(
            conversationId = " ",
            toolCallId = "call-1",
            toolName = "tap",
            startedAtMillis = 1_000L,
            result = ToolResult(content = "ok"),
        )

        assertNull(path)
        assertEquals(0, source.calls)
        assertNull(dataSource.savedBytes)
    }

    @Test
    fun webToolSkipsCapture() = runBlocking {
        val dataSource = FakeImageDataSource()
        val source = FakeScreenSource(
            AgentScreenCapture.Captured(packageName = "pkg", nodes = emptyList(), image = image()),
        )
        val recorder = recorder(dataSource, source)

        // 网页工具与设备画面无关：既不采集当前屏幕，也不落盘截图。
        val path = recorder.capture(
            conversationId = "conv-1",
            toolCallId = "call-1",
            toolName = "browser_use",
            startedAtMillis = 1_000L,
            result = ToolResult(content = "ok"),
        )

        assertNull(path)
        assertEquals(0, source.calls)
        assertNull(dataSource.savedBytes)
    }

    /**
     * 构造采集器。
     *
     * @param dataSource 截图数据源
     * @param source 屏幕采集来源
     * @param observations 观察快照仓库
     * @return 采集器
     * @author Joker.X
     */
    private fun recorder(
        dataSource: FakeImageDataSource,
        source: FakeScreenSource,
        observations: AgentToolObservationStore = AgentToolObservationStore(),
    ): AgentToolScreenshotRecorder = AgentToolScreenshotRecorder(
        observations = observations,
        screenSource = source,
        images = AiImageRepository(dataSource),
    )

    /**
     * 构造 data URL 图片。
     *
     * @return 图片引用
     * @author Joker.X
     */
    private fun image(): ModelImage = ModelImage(
        reference = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(BYTES),
        mimeType = "image/jpeg",
        bytes = BYTES.size,
    )

    /** 假截图数据源，记录落盘字节。 */
    private class FakeImageDataSource(
        private val saveResult: String? = "ai/conv-1/call-1.jpg",
    ) : AiImageDataSource {

        var savedBytes: ByteArray? = null

        override suspend fun save(conversationId: String, messageId: String, bitmap: Bitmap): String? = null

        override suspend fun saveJpeg(conversationId: String, messageId: String, jpeg: ByteArray): String? {
            savedBytes = jpeg
            return saveResult
        }

        override fun resolve(path: String?): File? = null

        override suspend fun deleteConversation(conversationId: String) = Unit

        override suspend fun delete(path: String?) = Unit

        override fun newId(): String = "fake"
    }

    /** 假屏幕采集来源，记录调用次数。 */
    private class FakeScreenSource(
        private val capture: AgentScreenCapture,
    ) : AgentScreenObservationSource {

        var calls: Int = 0

        override fun accessibilityConnected(): Boolean = true

        override suspend fun capture(request: AgentScreenObservationRequest): AgentScreenCapture {
            calls++
            return capture
        }
    }

    private companion object {

        /** 测试用 JPEG 字节。 */
        val BYTES = byteArrayOf(0x01, 0x02, 0x03)
    }
}
