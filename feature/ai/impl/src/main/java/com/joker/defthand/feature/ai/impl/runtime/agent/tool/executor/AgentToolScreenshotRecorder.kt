package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.api.model.agent.ModelImage
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.api.repository.AiImageRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentWebOnlyTools
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 工具执行后的操作截图采集。
 *
 * 优先复用本次工具结果自带的截图，其次是本次工具期间写入 [AgentToolObservationStore] 的画面，
 * 两者都没有时才重新采集一次当前屏幕。截图属于执行期副产物：任何失败都返回 null，
 * 不影响工具结果与运行流程。
 *
 * 只访问网页的工具不采集截图：网页结果与设备屏幕无关，采集反而会触发建虚拟屏与小窗。
 *
 * @param observations 最近一次观察快照仓库
 * @param screenSource 屏幕采集来源
 * @param images 会话截图仓库，负责落盘、按会话裁剪与删除
 * @author Joker.X
 */
@Singleton
internal class AgentToolScreenshotRecorder @Inject constructor(
    private val observations: AgentToolObservationStore,
    private val screenSource: AgentScreenObservationSource,
    private val images: AiImageRepository,
) {

    /** 无障碍采集与落盘串行执行，避免同一时刻多次截图互相覆盖。 */
    private val mutex = Mutex()

    /**
     * 记录一次工具执行后的截图。
     *
     * @param conversationId 当前会话标识，为空时不记录
     * @param toolCallId 工具调用标识，作为截图文件名
     * @param toolName 工具名，只访问网页的工具不采集
     * @param startedAtMillis 工具开始执行的时刻，用于判断观察快照是否属于本次动作
     * @param result 工具结果，自带截图时直接复用
     * @return 截图相对路径，关闭开关、无可用画面或写入失败时为 null
     * @author Joker.X
     */
    suspend fun capture(
        conversationId: String,
        toolCallId: String,
        toolName: String,
        startedAtMillis: Long,
        result: ToolResult,
    ): String? {
        if (conversationId.isBlank()) return null
        // 只有会观察或操作设备界面的自动化工具才记录操作截图；文件、网页、记忆等工具不采集。
        if (!AgentAutomationTools.contains(toolName)) return null
        // 网页工具不采集设备画面：既没有可用画面，也会顺带触发建屏与小窗。
        if (AgentWebOnlyTools.contains(toolName)) return null
        return mutex.withLock {
            runCatching {
                val bytes = result.images
                    .firstOrNull { image -> image.mimeType == JPEG_MIME && image.reference.startsWith(DATA_PREFIX) }
                    ?.let(::decode)
                    ?: observations.latest()
                        ?.takeIf { observation -> observation.capturedAtMillis >= startedAtMillis }
                        ?.screenshot
                        ?.takeIf { image -> image.mimeType == JPEG_MIME }
                        ?.let(::decode)
                    ?: captureCurrentScreen()
                    ?: return@runCatching null
                images.saveJpeg(
                    conversationId = conversationId,
                    messageId = toolCallId.replace(UNSAFE_FILE_CHARS, "_"),
                    jpeg = bytes,
                )
            }.getOrNull()
        }
    }

    /**
     * 采集当前屏幕的截图。
     *
     * @return JPEG 字节，采集失败或无障碍未连接时为 null
     * @author Joker.X
     */
    private suspend fun captureCurrentScreen(): ByteArray? = runCatching {
        val capture = screenSource.capture(
            AgentScreenObservationRequest(
                includeScreenshot = true,
                includeUiTree = false,
                maxNodes = SCREENSHOT_MAX_NODES,
            ),
        )
        val image = (capture as? AgentScreenCapture.Captured)?.image ?: return@runCatching null
        decode(image)
    }.getOrNull()

    /**
     * 解码 data URL 形式的 JPEG。
     *
     * @param image 图片引用
     * @return 原始字节，非 data URL 或解码失败时为 null
     * @author Joker.X
     */
    private fun decode(image: ModelImage): ByteArray? {
        val encoded = image.reference.substringAfter(BASE64_MARKER, "").takeIf { it.isNotEmpty() }
            ?: return null
        return runCatching { Base64.getDecoder().decode(encoded) }.getOrNull()
    }

    private companion object {

        /** 步骤截图固定为 JPEG。 */
        const val JPEG_MIME = "image/jpeg"

        /** data URL 前缀。 */
        const val DATA_PREFIX = "data:"

        /** Base64 分隔标记。 */
        const val BASE64_MARKER = "base64,"

        /** 截图采集时允许返回的节点数，截图模式不需要节点。 */
        const val SCREENSHOT_MAX_NODES = 16

        /** 工具调用标识转文件名时替换的非安全字符。 */
        val UNSAFE_FILE_CHARS = Regex("[^A-Za-z0-9._-]")
    }
}
