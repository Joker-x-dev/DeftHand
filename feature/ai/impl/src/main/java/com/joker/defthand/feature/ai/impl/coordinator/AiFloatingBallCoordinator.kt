package com.joker.defthand.feature.ai.impl.coordinator

import android.graphics.Bitmap
import android.os.Looper
import android.util.Log
import android.util.Base64
import androidx.annotation.StringRes
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.service.window.WindowRuntime
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallCardState
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallImage
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallMode
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallRuntime
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallVoiceState
import com.joker.defthand.feature.ai.impl.coordinator.AiAgentChatController
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment
import com.joker.defthand.feature.ai.impl.runtime.voice.AiRecognitionState
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechErrorCode
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechOwner
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechRecognitionController
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunMessage
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsState
import com.joker.defthand.feature.ai.impl.tts.AiTtsPlayer
import java.io.ByteArrayOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 悬浮球控制器。
 *
 * 复用对话语音识别控制器完成收音与转写，复用 Agent 对话运行接入层发起任务、注入补充指令、
 * 暂停/继续/停止与敏感动作确认；点击展开卡片与按住说话共享同一个运行时状态。
 * 入口与状态收集统一在主线程执行，内部协程只在主线程读写运行状态；
 * 入口从非主线程调用时抛出 IllegalStateException。
 *
 * @param speech 语音识别控制器
 * @param speechSettingsState 语音设置状态
 * @param chatController Agent 对话运行接入层
 * @param turnStarter 对话轮次启动器
 * @param ttsPlayer 语音朗读控制器，在悬浮球发起的运行完成后自动朗读回复
 * @param scope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
internal class AiFloatingBallCoordinator @Inject constructor(
    private val speech: AiSpeechRecognitionController,
    private val speechSettingsState: AiSpeechSettingsState,
    private val chatController: AiAgentChatController,
    private val turnStarter: AiChatTurnStarter,
    private val ttsPlayer: AiTtsPlayer,
    @param:ApplicationScope private val scope: CoroutineScope,
) : AiFloatingBallRuntime {

    /** 语音面板状态可变源。 */
    private val _uiState = MutableStateFlow(AiFloatingBallVoiceState())

    /** 对外暴露的语音面板状态。 */
    override val uiState: StateFlow<AiFloatingBallVoiceState> = _uiState.asStateFlow()

    /** 卡片状态可变源。 */
    private val _cardState = MutableStateFlow(AiFloatingBallCardState())

    /** 对外暴露的卡片状态。 */
    override val cardState: StateFlow<AiFloatingBallCardState> = _cardState.asStateFlow()

    /** 悬浮球是否持有当前识别会话。 */
    private var active = false

    /** 用户是否已经松手提交。 */
    private var released = false

    /** 按压期间已返回但尚未松手的识别结果。 */
    private var pendingOutcome: String? = null

    /** 提示自动收起任务。 */
    private var noticeJob: Job? = null

    /** 正在等待语音设置水合的启动计数。 */
    private var startPending = false

    init {
        // 识别结果和状态由 IO 线程发布，收集与状态机更新统一收敛到主线程。
        scope.launch(Dispatchers.Main.immediate) {
            speech.outcomes.collect { outcome ->
                if (outcome.owner == AiSpeechOwner.FLOATING_BALL) onOutcome(outcome.text)
            }
        }
        // 悬浮球自动朗读：监听悬浮球持有且由它发起的运行进入完成阶段，朗读最后一条助手回复。
        scope.launch(Dispatchers.Main.immediate) {
            observeFloatingAutoSpeak()
        }
        scope.launch(Dispatchers.Main.immediate) {
            combine(speech.state, speech.activeOwner) { state, owner -> state to owner }
                .collect { (state, owner) ->
                    if (active && owner == AiSpeechOwner.FLOATING_BALL) onSpeechState(state)
                }
        }
    }

    /** 悬浮球已发起运行，下一次完成阶段可触发自动朗读。 */
    private var floatingAutoSpeakArmed = false

    /** 上一份运行快照阶段，用于识别进入完成阶段的边沿。 */
    private var lastRunPhase: AgentRunPhase = AgentRunPhase.IDLE

    /**
     * 监听悬浮球发起的运行阶段。
     *
     * 运行由非完成阶段进入完成阶段时，且语音合成与悬浮球自动朗读均开启，朗读最后一条已完成的
     * 助手回复；流式中间态与历史重放不会触发。文本为空或朗读已由播放器去重时跳过。
     */
    private suspend fun observeFloatingAutoSpeak() {
        chatController.snapshot.collect { snapshot ->
            val previous = lastRunPhase
            lastRunPhase = snapshot.phase
            if (!snapshot.phase.isTerminal || previous == snapshot.phase) return@collect
            val armed = floatingAutoSpeakArmed
            floatingAutoSpeakArmed = false
            if (snapshot.phase != AgentRunPhase.COMPLETED || !armed) return@collect
            val settings = speechSettingsState.settings.value
            if (!settings.synthesisEnabled || !settings.autoSpeak) return@collect
            val reply = snapshot.messages.lastOrNull {
                it is AgentRunMessage.Assistant && !it.streaming && it.text.isNotBlank()
            } as? AgentRunMessage.Assistant ?: return@collect
            ttsPlayer.play("floating-" + snapshot.round + "-" + snapshot.messages.size + "-" + reply.text.hashCode(), reply.text)
        }
    }

    /**
     * 标记下一次进入完成阶段的运行由悬浮球发起，需要参与自动朗读判定。
     *
     * @param text 已受理的当前任务文本
     */
    private fun armFloatingAutoSpeak() {
        floatingAutoSpeakArmed = true
    }

    /** 校验入口在主线程调用，保证运行时字段与状态流只有一个写入线程。 */
    private fun checkMainThread() {
        check(Looper.myLooper() == Looper.getMainLooper()) {
            "AiFloatingBallCoordinator must be accessed on the main thread"
        }
    }

    /**
     * 开始一次悬浮球语音识别。
     *
     * @return 成功开始收音时为 true；语音未启用或识别正被占用时为 false
     */
    override suspend fun startListening(): Boolean {
        checkMainThread()
        if (active || startPending) return false
        if (_cardState.value.expanded) collapse()
        startPending = true
        try {
            // 设置和凭据水合完成后，语音控制器才按真实配置执行预检。
            val started = speech.start(AiSpeechOwner.FLOATING_BALL)
            if (!started) {
                val preflightError = (speech.state.value as? AiRecognitionState.Error)
                    ?.takeIf { speech.activeOwner.value == AiSpeechOwner.FLOATING_BALL }
                if (preflightError != null) {
                    // 入口预检失败不进入收音形态，当前入口直接消费错误状态并展示一次提示。
                    val message = speechErrorMessage(preflightError.failure.code, preflightError.failure.detail)
                    speech.dismissError()
                    showNotice(message)
                } else if (!speechSettingsState.settings.value.recognitionEnabled) {
                    showNotice(string(AiRes.string.ai_floating_ball_speech_disabled))
                } else {
                    showNotice(string(AiRes.string.ai_floating_ball_speech_busy))
                }
                return false
            }
            active = true
            released = false
            pendingOutcome = null
            noticeJob?.cancel()
            noticeJob = null
            _uiState.value = AiFloatingBallVoiceState(mode = AiFloatingBallMode.LISTENING)
            return true
        } finally {
            startPending = false
        }
    }

    /** 松手结束收音并提交识别结果。 */
    override fun stopListening() {
        checkMainThread()
        if (!active) return
        released = true
        val pending = pendingOutcome
        pendingOutcome = null
        if (pending != null) {
            active = false
            released = false
            submit(pending)
            return
        }
        _uiState.value = _uiState.value.copy(mode = AiFloatingBallMode.FINISHING)
        speech.stop()
    }

    /** 取消本次收音并丢弃结果。 */
    override fun cancelListening() {
        checkMainThread()
        if (!active) {
            // 启动尚在等待水合时取消：控制器内未进入收音的请求由 start 等待方判定是否丢弃。
            return
        }
        active = false
        released = false
        pendingOutcome = null
        speech.cancel()
        _uiState.value = AiFloatingBallVoiceState()
    }

    /** 切换点击展开卡片的展开状态。 */
    override fun toggleExpanded() {
        checkMainThread()
        if (active) return
        if (_cardState.value.expanded) {
            collapse()
            return
        }
        noticeJob?.cancel()
        noticeJob = null
        _uiState.value = AiFloatingBallVoiceState()
        _cardState.value = AiFloatingBallCardState(expanded = true)
    }

    /** 收起点击展开卡片并清空待发送截图。 */
    override fun collapse() {
        checkMainThread()
        if (_cardState.value == AiFloatingBallCardState()) return
        _cardState.value = AiFloatingBallCardState()
    }

    /**
     * 提交卡片输入。
     *
     * 空闲时发起新任务，任务运行中作为补充指令注入；带截图时只支持空闲发起新任务。
     *
     * @param text 输入文本，可为空（仅截图时）
     * @return 提交被受理时为 true
     */
    override fun submitInput(text: String): Boolean {
        checkMainThread()
        val current = _cardState.value
        if (current.submitting) return false
        val trimmed = text.trim()
        val image = current.pendingImage
        if (trimmed.isEmpty() && image == null) return false
        val attachments = image?.let { screenshot ->
            listOf(
                AiComposerAttachment.Image(
                    id = screenshot.id,
                    displayName = screenshot.displayName,
                    dataUrl = screenshot.dataUrl,
                    mimeType = screenshot.mimeType,
                    bytes = screenshot.bytes,
                    width = screenshot.width,
                    height = screenshot.height,
                ),
            )
        }.orEmpty()
        if (chatController.isActive()) {
            if (attachments.isNotEmpty()) {
                showNotice(string(AiRes.string.ai_floating_ball_screenshot_steer_unsupported))
                return false
            }
            val steered = chatController.steer(trimmed)
            if (steered) {
                collapse()
                showNotice(string(AiRes.string.ai_floating_ball_steered, snippet(trimmed)))
            } else {
                showNotice(string(AiRes.string.ai_floating_ball_speech_busy))
            }
            return steered
        }
        _cardState.update { it.copy(submitting = true) }
        val prompt = trimmed.ifBlank { string(AiRes.string.ai_floating_ball_screenshot_prompt) }
        scope.launch {
            val result = runCatching {
                turnStarter.start(
                    text = prompt,
                    attachments = attachments,
                    ensureConversation = true,
                ) == AiChatTurnStartResult.STARTED
            }
            // 任务受理结果回到主线程后再更新卡片与提示状态。
            withContext(Dispatchers.Main.immediate) {
                result.onSuccess { accepted ->
                    if (accepted) {
                        armFloatingAutoSpeak()
                        collapse()
                        showNotice(string(AiRes.string.ai_floating_ball_sent, snippet(prompt)))
                    } else {
                        _cardState.update { it.copy(submitting = false) }
                        showNotice(string(AiRes.string.ai_floating_ball_speech_busy))
                    }
                }.onFailure {
                    _cardState.update { it.copy(submitting = false) }
                    showNotice(string(AiRes.string.ai_floating_ball_send_failed))
                }
            }
        }
        return true
    }

    /** 截取当前屏幕并放入输入区预览。 */
    override fun captureScreen() {
        checkMainThread()
        if (_cardState.value.capturing) return
        _cardState.update { it.copy(capturing = true) }
        scope.launch(Dispatchers.Main.immediate) {
            // 截图采集与 JPEG 编码留在 IO 线程，结果仅在主线程回写卡片状态。
            val image = withContext(Dispatchers.IO) {
                val result = runCatching {
                    WindowRuntime.withContentHidden {
                        A11yRuntime.screenshot()
                    }
                }.getOrNull() ?: return@withContext null
                // 当前无障碍提供方可能不返回交互窗口列表，截图入口直接采集整屏。
                // 悬浮窗内容已在采集前停绘，采集期间不依赖窗口归属校验。
                encodeScreenshot(result)
            }
            if (image != null) {
                _cardState.update { state ->
                    if (state.expanded) {
                        state.copy(capturing = false, pendingImage = image)
                    } else {
                        state.copy(capturing = false)
                    }
                }
            } else {
                _cardState.update { it.copy(capturing = false) }
                showNotice(string(AiRes.string.ai_floating_ball_capture_failed))
            }
        }
    }

    /** 移除输入区待发送截图。 */
    override fun clearPendingImage() {
        checkMainThread()
        _cardState.update { it.copy(pendingImage = null) }
    }

    /** 停止当前任务。 */
    override fun stopTask() {
        checkMainThread()
        chatController.cancel()
        chatController.finish()
    }

    /** 暂停当前任务。 */
    override fun pauseTask() {
        checkMainThread()
        chatController.pause()
    }

    /** 继续当前任务。 */
    override fun resumeTask() {
        checkMainThread()
        chatController.resume()
    }

    /**
     * 允许当前等待确认的敏感操作。
     *
     * @return 命中等待中的确认请求时为 true
     */
    override fun approveConfirm(): Boolean {
        checkMainThread()
        val approval = chatController.snapshot.value.pendingApprovals.firstOrNull() ?: return false
        return chatController.approve(approval.toolCallId)
    }

    /**
     * 拒绝当前等待确认的敏感操作。
     *
     * @return 命中等待中的确认请求时为 true
     */
    override fun rejectConfirm(): Boolean {
        checkMainThread()
        val approval = chatController.snapshot.value.pendingApprovals.firstOrNull() ?: return false
        return chatController.reject(approval.toolCallId, string(AiRes.string.ai_floating_ball_reject_reason))
    }

    /**
     * 接收识别运行状态。
     *
     * @param state 识别状态
     */
    private fun onSpeechState(state: AiRecognitionState) {
        when (state) {
            AiRecognitionState.Idle -> Unit
            is AiRecognitionState.Preparing -> _uiState.value = _uiState.value.copy(
                mode = AiFloatingBallMode.LISTENING,
                partial = "",
                level = 0f,
            )
            is AiRecognitionState.Listening -> _uiState.value = _uiState.value.copy(
                mode = AiFloatingBallMode.LISTENING,
                partial = state.partial,
                level = state.level,
            )
            is AiRecognitionState.Finishing -> _uiState.value = _uiState.value.copy(
                mode = AiFloatingBallMode.FINISHING,
                partial = state.partial,
            )
            is AiRecognitionState.Error -> handleSpeechError(state)
        }
    }

    /**
     * 处理识别失败：结束当前会话并按错误类别给出提示。
     *
     * @param state 失败状态
     */
    private fun handleSpeechError(state: AiRecognitionState.Error) {
        active = false
        released = false
        pendingOutcome = null
        val message = speechErrorMessage(state.failure.code, state.failure.detail)
        speech.cancel()
        showNotice(message)
    }

    /**
     * 把识别失败类别转换为悬浮球提示。
     *
     * @param code 失败类别
     * @param detail 失败细节
     * @return 悬浮球提示文案
     */
    private fun speechErrorMessage(code: AiSpeechErrorCode, detail: String): String = string(
        when (code) {
            AiSpeechErrorCode.PERMISSION -> AiRes.string.ai_floating_ball_speech_permission
            AiSpeechErrorCode.NO_SPEECH -> AiRes.string.ai_floating_ball_no_speech
            AiSpeechErrorCode.CONFIGURATION -> if (detail == "system_9_service_permission") {
                AiRes.string.ai_floating_ball_speech_system_unavailable
            } else {
                AiRes.string.ai_floating_ball_speech_config
            }
            AiSpeechErrorCode.CREDENTIALS -> AiRes.string.ai_floating_ball_speech_missing_key
            else -> AiRes.string.ai_floating_ball_speech_failed
        },
    )

    /**
     * 接收最终识别文本。
     *
     * 手指尚未松开时暂存，松手后再提交，避免停顿断句提前发出用户还想取消的内容。
     *
     * @param text 识别文本
     */
    private fun onOutcome(text: String) {
        if (!active) return
        if (!released) {
            pendingOutcome = text
            return
        }
        active = false
        released = false
        pendingOutcome = null
        submit(text)
    }

    /**
     * 提交识别文本到现有 Agent 运行入口。
     *
     * @param text 识别文本
     */
    private fun submit(text: String) {
        val trimmed = text.trim()
        _uiState.value = AiFloatingBallVoiceState()
        if (trimmed.isEmpty()) {
            showNotice(string(AiRes.string.ai_floating_ball_no_speech))
            return
        }
        if (chatController.isActive()) {
            val steered = chatController.steer(trimmed)
            showNotice(
                string(
                    if (steered) AiRes.string.ai_floating_ball_steered else AiRes.string.ai_floating_ball_speech_busy,
                    snippet(trimmed),
                ),
            )
            return
        }
        scope.launch {
            val result = runCatching {
                turnStarter.start(
                    text = trimmed,
                    attachments = emptyList(),
                    ensureConversation = true,
                ) == AiChatTurnStartResult.STARTED
            }
            // 识别结果提交后统一在主线程展示受理结果。
            withContext(Dispatchers.Main.immediate) {
                result.onSuccess { accepted ->
                    if (accepted) {
                        // 悬浮球受理的运行在完成阶段参与自动朗读判定。
                        armFloatingAutoSpeak()
                        showNotice(string(AiRes.string.ai_floating_ball_sent, snippet(trimmed)))
                    } else {
                        showNotice(string(AiRes.string.ai_floating_ball_speech_busy))
                    }
                }.onFailure {
                    showNotice(string(AiRes.string.ai_floating_ball_send_failed))
                }
            }
        }
    }

    /**
     * 把截图降采样并压缩为 JPEG data URL。
     *
     * @param bitmap 截图位图
     * @return 悬浮球截图附件，编码失败时为 null
     */
    private fun encodeScreenshot(bitmap: Bitmap): AiFloatingBallImage? = runCatching {
        // 硬件缓冲位图不能直接按软件像素缩放或编码，先复制为可读的软件位图。
        val readable = if (bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return null
        } else {
            bitmap
        }
        val longest = maxOf(bitmap.width, bitmap.height)
        try {
            val target = if (longest > SCREENSHOT_MAX_EDGE) {
                val scale = SCREENSHOT_MAX_EDGE.toFloat() / longest
                Bitmap.createScaledBitmap(
                    readable,
                    (readable.width * scale).roundToInt().coerceAtLeast(1),
                    (readable.height * scale).roundToInt().coerceAtLeast(1),
                    true,
                )
            } else {
                readable
            }
            val width = target.width
            val height = target.height
            val stream = ByteArrayOutputStream()
            if (!target.compress(Bitmap.CompressFormat.JPEG, SCREENSHOT_JPEG_QUALITY, stream)) return null
            val bytes = stream.toByteArray()
            AiFloatingBallImage(
                id = UUID.randomUUID().toString(),
                displayName = string(AiRes.string.ai_floating_ball_screenshot_label),
                dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP),
                mimeType = "image/jpeg",
                bytes = bytes.size,
                width = width,
                height = height,
            )
        } finally {
            if (readable !== bitmap) runCatching { readable.recycle() }
            runCatching { bitmap.recycle() }
        }
    }.onFailure { Log.w("AiFloatingBall", "截图编码失败", it) }.getOrNull()

    /**
     * 展示短暂提示并自动收起。
     *
     * @param message 提示文案
     */
    private fun showNotice(message: String) {
        noticeJob?.cancel()
        _uiState.value = AiFloatingBallVoiceState(mode = AiFloatingBallMode.NOTICE, message = message)
        noticeJob = scope.launch(Dispatchers.Main.immediate) {
            delay(NOTICE_DURATION_MS)
            if (_uiState.value.mode == AiFloatingBallMode.NOTICE && _uiState.value.message == message) {
                _uiState.value = AiFloatingBallVoiceState()
            }
        }
    }

    /**
     * 截取提示中显示的前缀。
     *
     * @param text 原文
     * @return 截断后的展示文本
     */
    private fun snippet(text: String): String {
        val head = text.trim()
        return if (head.length > SNIPPET_LENGTH) head.take(SNIPPET_LENGTH) + "…" else head
    }

    /**
     * 读取字符串资源。
     *
     * @param id 字符串资源标识
     * @param args 格式化参数
     * @return 最终文案
     */
    private fun string(@StringRes id: Int, vararg args: Any): String =
        AppRuntimeContext.application.getString(id, *args)

    private companion object {
        /** 提示停留时长（毫秒）。 */
        const val NOTICE_DURATION_MS = 2000L

        /** 提示中展示的识别文本字数。 */
        const val SNIPPET_LENGTH = 12

        /** 截图最长边上限（像素）。 */
        const val SCREENSHOT_MAX_EDGE = 1280

        /** 截图 JPEG 压缩质量。 */
        const val SCREENSHOT_JPEG_QUALITY = 70
    }
}
