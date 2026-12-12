package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.core.designsystem.util.screen.ScreenMetrics
import com.joker.defthand.feature.ai.api.model.RecognitionMode
import com.joker.defthand.feature.ai.api.model.agent.ModelImage
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.ai.impl.runtime.perception.ElementSource
import com.joker.defthand.feature.ai.impl.runtime.perception.ScreenPerceiver
import com.joker.defthand.feature.ai.impl.runtime.display.AiDisplaySession
import com.joker.defthand.feature.ai.impl.runtime.display.AiRunScreenSession

/**
 * 屏幕观察数据来源的感知层实现。
 *
 * 复用 `runtime/perception` 已有的三条通道，不重写界面理解逻辑：
 * 节点通道由 [ScreenPerceiver] 调用节点提取器读取无障碍节点树；OCR 通道在节点质量不足或关闭 UI 树时
 * 调用 OCR 提取器并与节点结果融合；截图通道在请求截图时由截图编码器生成带编号的 JPEG。
 *
 * 采集模式按参数组合选择：返回 UI 树时使用综合模式，节点优先、节点不足时自动补 OCR；
 * 不返回 UI 树时使用视觉模式，只产出 OCR 文字与可选截图。是否编码截图由请求参数决定，
 * 未请求截图时不会把整屏原图写入结果。
 *
 * 目标界面由 [AiRunScreenSession] 决定：小窗开启且本轮已执行界面动作时读取虚拟屏画面与节点，
 * 关闭时为主屏。观察只读取当前目标，不因为观察本身而建立虚拟屏或启动小窗。
 *
 * @param screen 本轮屏幕目标会话
 * @param settingsState AI 设置状态，提供识别模式
 * @param providerConfigRepository 云端模型配置来源
 * @param localModelRepository 端侧模型来源
 * @author Joker.X
 */
internal class PerceptionScreenObservationSource(
    private val screen: AiRunScreenSession,
    private val settingsState: AiSettingsState,
    private val providerConfigRepository: AiProviderConfigRepository,
    private val localModelRepository: LocalModelRepository,
) : AgentScreenObservationSource {

    /**
     * 判断当前模型是否具备图片输入能力。
     *
     * @return 本地模型读取 supportVision，云端模型读取当前 Provider 配置
     * @author Joker.X
     */
    private fun currentVisionAvailable(): Boolean {
        val settings = settingsState.uiState.value
        return if (settings.useLocalModel) {
            localModelRepository.find(settings.selectedLocalModelId)?.supportVision == true
        } else {
            val selectedId = providerConfigRepository.selectedConfigId.value
            providerConfigRepository.configs.value
                .firstOrNull { config -> config.configId == selectedId }
                ?.supportsVision == true
        }
    }

    /**
     * 判断无障碍通道是否已连接。
     *
     * @return 通道实例存在时为 true
     * @author Joker.X
     */
    override fun accessibilityConnected(): Boolean = A11yRuntime.service != null

    /**
     * 采集当前界面。
     *
     * @param request 已裁剪的观察请求
     * @return 采集结果
     * @author Joker.X
     */
    override suspend fun capture(request: AgentScreenObservationRequest): AgentScreenCapture {
        if (A11yRuntime.service == null) return AgentScreenCapture.AccessibilityUnavailable
        val target = screen.observe()
        val visionAvailable = currentVisionAvailable()
        // 非视觉模型固定节点 + OCR、无截图；视觉模型按用户设置收敛。
        val configuredMode = settingsState.uiState.value.recognitionMode
        val mode = when {
            !visionAvailable -> RecognitionMode.AUTO
            request.forceUiTree -> RecognitionMode.AUTO
            configuredMode == RecognitionMode.NODE -> RecognitionMode.NODE
            configuredMode == RecognitionMode.VISION -> RecognitionMode.VISION
            request.includeUiTree -> RecognitionMode.AUTO
            else -> RecognitionMode.VISION
        }
        val includeScreenshot = visionAvailable &&
            configuredMode != RecognitionMode.NODE &&
            (configuredMode == RecognitionMode.VISION || request.includeScreenshot)
        val observation = runCatching {
            ScreenPerceiver.perceive(
                source = target,
                mode = mode,
                vision = includeScreenshot,
                maxElements = request.maxNodes,
            )
        }.getOrNull() ?: return AgentScreenCapture.CaptureFailed
        // 读不到前台窗口时包名为空，节点与截图也都没有：区分「窗口不可读」与「界面本身没有元素」。
        if (observation.packageName.isEmpty() && observation.elements.isEmpty() && observation.screenshot == null) {
            return AgentScreenCapture.WindowUnreadable
        }
        val nodes = observation.elements
            .take(request.maxNodes)
            .map { element -> element.toToolNode() }
        // 界面指纹只取无障碍节点来源：OCR 元素由画面推导，与执行期的节点采集天然不同。
        val fingerprintNodes = observation.elements
            .filter { element -> element.source == ElementSource.NODE }
            .take(request.maxNodes)
            .map { element -> element.toToolNode() }
        val ocrText = observation.elements
            .filter { element -> element.source == ElementSource.OCR }
            .mapNotNull { element -> element.label.takeIf(String::isNotBlank) }
            .distinct()
            .joinToString("\n")
            .takeIf(String::isNotBlank)
        val encodedSize = observation.screenshot
            ?.let { screenshot -> AgentScreenshotGeometry.encodedSize(screenshot.width, screenshot.height) }
            ?.takeIf { size -> observation.imageBase64 != null && size.valid }
        return AgentScreenCapture.Captured(
            packageName = observation.packageName,
            nodes = nodes,
            ocrText = ocrText,
            image = encodedSize?.let { size -> observation.imageBase64?.let { encoded -> imageOf(encoded, size) } },
            screenshotSize = encodedSize,
            screenSize = screenSize(target.isVirtual),
            truncated = observation.elements.size >= request.maxNodes,
            fingerprintNodes = fingerprintNodes,
        )
    }

    /**
     * 把编码后的截图包装为模型图片引用。
     *
     * @param base64 无换行的 Base64 JPEG 文本
     * @param size 编码后的像素尺寸
     * @return 模型图片引用
     * @author Joker.X
     */
    private fun imageOf(base64: String, size: AgentToolSize): ModelImage = ModelImage(
        reference = "data:" + MIME_TYPE + ";base64," + base64,
        mimeType = MIME_TYPE,
        bytes = base64Bytes(base64),
        width = size.width,
        height = size.height,
        source = IMAGE_SOURCE,
    )

    /**
     * 读取当前目标屏的像素尺寸。
     *
     * 虚拟屏按小窗会话上报的逻辑尺寸，主屏沿用系统屏幕尺寸。
     *
     * @param virtual 目标是否为虚拟屏
     * @return 屏幕尺寸，读取失败时为 null
     * @author Joker.X
     */
    private fun screenSize(virtual: Boolean): AgentToolSize? = if (virtual) {
        AgentToolSize(AiDisplaySession.displayWidth, AiDisplaySession.displayHeight)
            .takeIf { it.valid }
    } else {
        runCatching {
            val size = ScreenMetrics.getScreenSize()
            AgentToolSize(size.width, size.height).takeIf { it.valid }
        }.getOrNull()
    }

    /**
     * 计算 Base64 文本解码后的字节数。
     *
     * @param base64 Base64 文本
     * @return 解码后的字节数
     * @author Joker.X
     */
    private fun base64Bytes(base64: String): Int {
        val padding = base64.takeLast(2).count { character -> character == '=' }
        return (base64.length / 4) * 3 - padding
    }

    /** 截图附件的固定常量。 */
    private companion object {

        /** 截图编码格式。 */
        const val MIME_TYPE = "image/jpeg"

        /** 图片来源标记。 */
        const val IMAGE_SOURCE = "observe_screen"
    }
}