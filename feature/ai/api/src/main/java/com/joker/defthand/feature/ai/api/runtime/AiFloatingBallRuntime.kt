package com.joker.defthand.feature.ai.api.runtime

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.StateFlow

/**
 * 悬浮球语音交互阶段。
 */
enum class AiFloatingBallMode {
    /** 空闲。 */
    IDLE,

    /** 正在收音或识别。 */
    LISTENING,

    /** 已松手，等待最终识别结果。 */
    FINISHING,

    /** 展示短暂提示。 */
    NOTICE,
}

/**
 * 悬浮球语音面板的只读状态。
 *
 * @param mode 当前语音阶段
 * @param partial 实时识别文本
 * @param level 归一化音量
 * @param message 提示文案
 * @author Joker.X
 */
@Immutable
data class AiFloatingBallVoiceState(
    val mode: AiFloatingBallMode = AiFloatingBallMode.IDLE,
    val partial: String = "",
    val level: Float = 0f,
    val message: String = "",
)

/**
 * 悬浮球输入区的截图附件。
 *
 * 截图以 JPEG data URL 保存，发送时转换为输入栏图片附件；预览区从 dataUrl 解码缩略图。
 *
 * @param id 附件标识
 * @param displayName 展示名
 * @param dataUrl 图片 data URL
 * @param mimeType 图片 MIME 类型
 * @param bytes 图片字节数
 * @param width 图片宽度
 * @param height 图片高度
 * @author Joker.X
 */
@Immutable
data class AiFloatingBallImage(
    val id: String,
    val displayName: String,
    val dataUrl: String,
    val mimeType: String,
    val bytes: Int,
    val width: Int? = null,
    val height: Int? = null,
)

/**
 * 悬浮球展开卡片的状态。
 *
 * @param expanded 卡片是否展开
 * @param pendingImage 待发送的屏幕截图
 * @param capturing 是否正在截屏
 * @param submitting 是否正在提交输入
 * @author Joker.X
 */
@Immutable
data class AiFloatingBallCardState(
    val expanded: Boolean = false,
    val pendingImage: AiFloatingBallImage? = null,
    val capturing: Boolean = false,
    val submitting: Boolean = false,
)

/**
 * 悬浮球运行时契约。
 *
 * 由覆盖层调用开始、结束与取消，并观察识别阶段的展示状态；实现负责把识别结果交给 Agent 运行入口。
 */
interface AiFloatingBallRuntime {

    /** 语音面板状态。 */
    val uiState: StateFlow<AiFloatingBallVoiceState>

    /** 点击展开卡片的状态。 */
    val cardState: StateFlow<AiFloatingBallCardState>

    /**
     * 开始一次悬浮球语音识别。
     *
     * 设置与凭据水合完成前暂不出结果，调用方可取消等待；调用端负责取消手势的后续处理。
     *
     * @return 成功开始收音时为 true；语音未启用或识别正被占用时为 false
     */
    suspend fun startListening(): Boolean

    /** 松手结束收音并提交识别结果。 */
    fun stopListening()

    /** 取消本次收音并丢弃结果。 */
    fun cancelListening()

    /** 切换点击展开卡片的展开状态。 */
    fun toggleExpanded()

    /** 收起点击展开卡片并清空待发送截图。 */
    fun collapse()

    /**
     * 提交卡片输入。
     *
     * 空闲时发起新任务，任务运行中作为补充指令注入；带截图时只支持空闲发起新任务。
     *
     * @param text 输入文本，可为空（仅截图时）
     * @return 提交被受理时为 true
     */
    fun submitInput(text: String): Boolean

    /** 截取当前屏幕并放入输入区预览。 */
    fun captureScreen()

    /** 移除输入区待发送截图。 */
    fun clearPendingImage()

    /** 停止当前任务。 */
    fun stopTask()

    /** 暂停当前任务。 */
    fun pauseTask()

    /** 继续当前任务。 */
    fun resumeTask()

    /**
     * 允许当前等待确认的敏感操作。
     *
     * @return 命中等待中的确认请求时为 true
     */
    fun approveConfirm(): Boolean

    /**
     * 拒绝当前等待确认的敏感操作。
     *
     * @return 命中等待中的确认请求时为 true
     */
    fun rejectConfirm(): Boolean
}
