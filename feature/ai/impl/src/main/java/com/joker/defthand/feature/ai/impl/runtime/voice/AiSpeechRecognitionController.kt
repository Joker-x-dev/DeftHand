package com.joker.defthand.feature.ai.impl.runtime.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.credentialField
import com.joker.defthand.feature.ai.api.datastore.supportsPauseAutoSend
import com.joker.defthand.feature.ai.api.datastore.usesServerEndpoint
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.state.AiSpeechCredentialsState
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsState
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber

/**
 * 语音识别运行时。
 *
 * 读取语音设置决定是否启用、使用哪个服务商，并按服务商建立系统识别、流式识别或整段上传；
 * 识别结果通过 [outcomes] 交给输入栏回填，是否需要自动发送由停顿判定决定。
 *
 * 关闭识别开关时不采集音频、不建立连接，开关是运行时唯一生效点。
 *
 * @param settingsState 已保存的语音设置状态
 * @param credentialsState 已保存的语音凭据状态
 * @param system 系统识别客户端
 * @param qwenRealtime 千问实时识别客户端
 * @param doubaoRealtime 豆包流式识别客户端
 * @param qwenFlash 千问短音频识别客户端
 * @param mimo MiMo 识别客户端
 * @param deepseek DeepSeek 识别客户端
 * @param qwenFile 千问异步文件转写客户端
 * @param openai OpenAI 兼容音频转写客户端
 * @param deepSeekProvider DeepSeek 模型供应商凭据复用来源
 * @param scope 应用级协程作用域
 * @param context 应用上下文，用于启动前校验麦克风权限
 * @author Joker.X
 */
@Singleton
internal class AiSpeechRecognitionController @Inject constructor(
    private val settingsState: AiSpeechSettingsState,
    private val credentialsState: AiSpeechCredentialsState,
    private val system: AiSystemAsrClient,
    private val qwenRealtime: AiQwenRealtimeAsrClient,
    private val doubaoRealtime: AiDoubaoRealtimeAsrClient,
    private val qwenFlash: AiQwenFlashAsrClient,
    private val mimo: AiMimoAsrClient,
    private val deepseek: AiDeepSeekAsrClient,
    private val qwenFile: AiQwenFileAsrClient,
    private val openai: AiOpenAiSpeechClient,
    private val deepSeekProvider: AiDeepSeekSpeechProvider,
    @param:ApplicationScope private val scope: CoroutineScope,
    @param:ApplicationContext private val context: Context,
) {

    /** 识别运行状态。 */
    private val _state = MutableStateFlow<AiRecognitionState>(AiRecognitionState.Idle)

    /** 对外暴露的识别运行状态。 */
    val state: StateFlow<AiRecognitionState> = _state.asStateFlow()

    /** 当前会话归属可变状态源。 */
    private val _activeOwner = MutableStateFlow(AiSpeechOwner.CHAT)

    /** 当前会话归属，供输入栏过滤悬浮球发起的识别状态。 */
    val activeOwner: StateFlow<AiSpeechOwner> = _activeOwner.asStateFlow()

    /** 识别结果事件。 */
    private val _outcomes = MutableSharedFlow<AiRecognitionOutcome>(extraBufferCapacity = 4)

    /** 对外暴露的识别结果事件。 */
    val outcomes: SharedFlow<AiRecognitionOutcome> = _outcomes.asSharedFlow()

    /** 当前识别任务。 */
    private var job: Job? = null

    /** 当前录音器。 */
    private var recorder: AiSpeechRecorder? = null

    /** 用户主动结束信号。 */
    private var stopSignal: CompletableDeferred<Unit>? = null

    /** 当前服务商。 */
    private var activeProvider: AiAsrProvider? = null

    /** 当前实时文本。 */
    private var partial = ""

    /** 当前归一化音量。 */
    private var level = 0f

    /** 当前异步文件转写的进度文本。 */
    private var progress = ""

    /** 是否由停顿判定或服务端断句触发结束。 */
    private val endpointTriggered = AtomicBoolean(false)

    /** 启动串行锁：等待设置水合期间阻止重复启动。 */
    private val startLock = Mutex()

    /**
     * 当前识别会话使用的设置与凭据。
     *
     * 普通识别使用已保存的设置与凭据；设置页的识别测试使用页面草稿，不写入已保存状态。
     */
    private data class SessionInput(
        val settings: AiSpeechSettings,
        val credentials: AiSpeechCredentials,
    )

    init {
        // 启动后补删上次进程中断遗留的 OSS 临时录音，失败保留记录等待下次重试。
        scope.launch(Dispatchers.IO) {
            runCatching { settingsState.awaitLoaded() }
            runCatching { credentialsState.awaitLoaded() }
            runCatching { qwenFile.retryPending(credentialsState.credentials.value) }
        }
    }

    /**
     * 开始识别。
     *
     * 未启用识别或已有任务进行时直接返回，不采集音频也不建立连接。
     * 启动先等待设置与凭据完成首次水合，再按实际配置执行预检与录音；
     * 同一时刻只受理一次启动，等待期间重复调用直接返回。
     *
     * @param owner 发起本次识别的入口，默认对话输入栏
     * @return 成功开始识别时为 true
     * @author Joker.X
     */
    suspend fun start(owner: AiSpeechOwner = AiSpeechOwner.CHAT): Boolean {
        if (job?.isActive == true) return false
        if (!startLock.tryLock()) return false
        try {
            // 冷启动时默认设置不是实际配置，预检必须等待存储读取完成。
            settingsState.awaitLoaded()
            credentialsState.awaitLoaded()
            if (job?.isActive == true) return false
            val stored = settingsState.settings.value
            if (!stored.recognitionEnabled) return false
            return startLocked(SessionInput(stored, credentialsState.credentials.value), owner)
        } finally {
            startLock.unlock()
        }
    }

    /**
     * 使用页面草稿配置执行一次识别测试。
     *
     * 草稿只作用于本次测试会话，不写入已保存设置或运行时默认配置。
     *
     * @param settings 页面草稿语音设置
     * @param credentials 页面草稿语音凭据
     * @return 成功开始识别时为 true
     * @author Joker.X
     */
    suspend fun startDraft(settings: AiSpeechSettings, credentials: AiSpeechCredentials): Boolean {
        if (job?.isActive == true) return false
        if (!startLock.tryLock()) return false
        try {
            if (job?.isActive == true) return false
            return startLocked(
                SessionInput(settings.copy(recognitionEnabled = true), credentials),
                AiSpeechOwner.SPEECH_TEST,
            )
        } finally {
            startLock.unlock()
        }
    }

    /**
     * 在已持有启动锁时执行预检并启动识别任务。
     *
     * @param input 本次识别会话的设置与凭据
     * @param owner 发起本次识别的入口
     * @return 成功开始识别时为 true
     * @author Joker.X
     */
    private suspend fun startLocked(input: SessionInput, owner: AiSpeechOwner): Boolean {
        val resolved = deepSeekProvider.resolve(input.settings, input.credentials)
        val effectiveSettings = resolved.first
        val effectiveCredentials = resolved.second
        val provider = effectiveSettings.asrProvider
        // 入口前置校验：识别服务不可用时直接返回可展示的失败状态，不进入录音与网络阶段。
        preflightFailure(effectiveSettings, effectiveCredentials, provider)?.let { failure ->
            _activeOwner.value = owner
            _state.value = AiRecognitionState.Error(provider, failure)
            // 预检失败不启动任务，由消费方提示并复位。
            return false
        }
        val signal = CompletableDeferred<Unit>()
        _activeOwner.value = owner
        activeProvider = provider
        stopSignal = signal
        partial = ""
        progress = ""
        level = 0f
        endpointTriggered.set(false)
        _state.value = AiRecognitionState.Preparing(provider)
        val session = SessionInput(effectiveSettings, effectiveCredentials)
        job = scope.launch { runSession(session, provider, signal, owner) }
        return true
    }

    /**
     * 结束采集并等待最终结果。
     *
     * @author Joker.X
     */
    fun stop() {
        val provider = activeProvider ?: return
        stopSignal?.complete(Unit)
        recorder?.finish()
        _state.value = AiRecognitionState.Finishing(provider, partial)
    }

    /** 取消识别并丢弃结果。 */
    fun cancel() {
        job?.cancel()
        job = null
        recorder?.cancel()
        recorder = null
        stopSignal = null
        activeProvider = null
        partial = ""
        progress = ""
        level = 0f
        _activeOwner.value = AiSpeechOwner.CHAT
        _state.value = AiRecognitionState.Idle
    }

    /** 清除启动前校验失败产生的错误状态。 */
    fun dismissError() {
        if (_state.value is AiRecognitionState.Error) {
            _activeOwner.value = AiSpeechOwner.CHAT
            _state.value = AiRecognitionState.Idle
        }
    }

    /** 在开始与结束之间切换，供语音按钮复用同一入口。 */
    suspend fun toggle() {
        if (_state.value == AiRecognitionState.Idle) start() else stop()
    }

    /**
     * 执行一次识别会话。
     *
     * @param input 本次识别会话的设置与凭据
     * @param provider 识别服务商
     * @param signal 用户主动结束信号
     * @param owner 本次识别归属入口
     * @author Joker.X
     */
    private suspend fun runSession(
        input: SessionInput,
        provider: AiAsrProvider,
        signal: CompletableDeferred<Unit>,
        owner: AiSpeechOwner,
    ) {
        try {
            val text = if (provider == AiAsrProvider.SYSTEM) {
                system.recognize(input.settings, signal, ::onPartial) { markEndpoint() }
            } else {
                runRecorderSession(input, provider)
            }
            currentCoroutineContext().ensureActive()
            finishWith(input.settings, provider, text, owner)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            currentCoroutineContext().ensureActive()
            val failure = error.toSpeechFailure(asrProvider = provider)
            if (provider == AiAsrProvider.SYSTEM && failure.detail == "system_9_service_permission") {
                // 系统识别服务自身不可用；本次进程内后续启动前直接拦截，避免重复录音。
                system.markUnavailable()
            }
            Timber.w("asr_failed %s detail=%s", failure.code, failure.detail)
            _state.value = AiRecognitionState.Error(provider, failure)
        } finally {
            // 已取消会话的清理不得覆盖后续录音。
            if (stopSignal === signal) {
                recorder = null
                stopSignal = null
                activeProvider = null
            }
        }
    }

    /**
     * 录音类服务商的识别会话。
     *
     * @param input 本次识别会话的设置与凭据
     * @param provider 识别服务商
     * @return 最终文本
     * @author Joker.X
     */
    private suspend fun runRecorderSession(input: SessionInput, provider: AiAsrProvider): String =
        coroutineScope {
            val capture = AiSpeechRecorder()
            recorder = capture
            _state.value = AiRecognitionState.Listening(provider, partial, level)
            val captureJob = launch { capture.capture() }
            val levelJob = launch {
                capture.level.collect { value ->
                    level = value
                    if (_state.value is AiRecognitionState.Listening) {
                        _state.value = AiRecognitionState.Listening(provider, partial, value)
                    }
                }
            }
            // 非流式服务商没有服务端断句；仅在服务商支持停顿自动发送且开启开关时用本地静音判定结束录音。
            val silenceJob = if (
                !provider.usesServerEndpoint() && provider.supportsPauseAutoSend() && input.settings.autoSendOnPause
            ) {
                launch { monitorSilence(capture, input.settings.autoSendSilenceMs) }
            } else {
                null
            }
            try {
                dispatch(input, provider, capture)
            } finally {
                levelJob.cancel()
                silenceJob?.cancel()
                captureJob.cancel()
            }
        }

    /**
     * 分派到具体服务商。
     *
     * @param input 本次识别会话的设置与凭据
     * @param provider 识别服务商
     * @param capture 录音器
     * @return 最终文本
     * @author Joker.X
     */
    private suspend fun dispatch(
        input: SessionInput,
        provider: AiAsrProvider,
        capture: AiSpeechRecorder,
    ): String {
        val settings = input.settings
        val key = credentialsKey(provider, input.credentials)
        return when (provider) {
            AiAsrProvider.QWEN_REALTIME -> qwenRealtime.recognize(settings, key, capture.frames, ::onPartial) {
                markEndpoint()
            }
            AiAsrProvider.DOUBAO -> doubaoRealtime.recognize(settings, key, capture.frames, ::onPartial) {
                markEndpoint()
            }
            AiAsrProvider.QWEN_FLASH -> qwenFlash.recognize(settings, key, collectSpeechWav(capture.frames))
            AiAsrProvider.MIMO -> mimo.recognize(settings, key, collectSpeechWav(capture.frames))
            AiAsrProvider.DEEPSEEK -> deepseek.recognize(settings, key, collectSpeechWav(capture.frames))
            AiAsrProvider.QWEN_FILE -> {
                val wav = collectSpeechWav(capture.frames)
                progress = AiQwenFileAsrClient.PROGRESS_UPLOADING
                _state.value = AiRecognitionState.Listening(provider, partial, level)
                qwenFile.recognize(settings, input.credentials, wav) { phase ->
                    progress = phase
                    onPartial(progress)
                }
            }
            AiAsrProvider.OPENAI_COMPATIBLE -> openai.recognize(
                settings.openaiAsr,
                key,
                collectSpeechWav(capture.frames),
            )
            AiAsrProvider.SYSTEM -> error("system provider handled separately")
        }
    }

    /**
     * 读取服务商凭据。
     *
     * @param provider 识别服务商
     * @param effectiveCredentials 当前会话凭据
     * @return 凭据文本，系统识别为空字符串
     * @author Joker.X
     */
    private fun credentialsKey(provider: AiAsrProvider, effectiveCredentials: AiSpeechCredentials): String {
        val field = provider.credentialField() ?: return ""
        return effectiveCredentials.value(field)
    }

    /**
     * 监视静音并结束录音。
     *
     * @param capture 录音器
     * @param silenceMs 静音判定时长
     * @author Joker.X
     */
    private suspend fun monitorSilence(capture: AiSpeechRecorder, silenceMs: Int) {
        val gate = AiSpeechSilenceGate(silenceMs) { markEndpoint() }
        capture.level.collect { value -> gate.onLevel(value) }
    }

    /**
     * 记录用户说完。
     *
     * @author Joker.X
     */
    private fun markEndpoint() {
        if (!endpointTriggered.compareAndSet(false, true)) return
        recorder?.finish()
        val provider = activeProvider ?: return
        _state.value = AiRecognitionState.Finishing(provider, partial)
    }

    /**
     * 接收实时文本或阶段进度。
     *
     * @param text 实时文本或进度标识
     * @author Joker.X
     */
    private fun onPartial(text: String) {
        if (activeProvider == AiAsrProvider.QWEN_FILE) {
            _state.value = AiRecognitionState.Listening(AiAsrProvider.QWEN_FILE, text, level)
            return
        }
        partial = text
        val provider = activeProvider ?: return
        _state.value = AiRecognitionState.Listening(provider, text, level)
    }

    /**
     * 校验识别服务商在启动前是否可用。
     *
     * @param settings 当前生效语音设置
     * @param credentials 当前生效凭据
     * @param provider 待启动的识别服务商
     * @return 无法启动时的失败描述；可用时为 null
     */
    private fun preflightFailure(
        settings: AiSpeechSettings,
        credentials: AiSpeechCredentials,
        provider: AiAsrProvider,
    ): AiSpeechFailure? {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return AiSpeechFailure(AiSpeechErrorCode.PERMISSION, asrProvider = provider)
        }
        if (provider == AiAsrProvider.SYSTEM && !system.isAvailable()) {
            return AiSpeechFailure(
                AiSpeechErrorCode.CONFIGURATION,
                asrProvider = provider,
                detail = "system_9_service_permission",
            )
        }
        val field = provider.credentialField() ?: return null
        if (credentials.value(field).isBlank()) {
            return AiSpeechFailure(AiSpeechErrorCode.CREDENTIALS, asrProvider = provider)
        }
        // 预检使用与保存一致的字段规则，地址、模型、音色与 OSS 配置缺失时在录音前提示。
        return runCatching {
            validateSpeechSettings(
                settings = settings,
                credentials = credentials,
                synthesis = false,
                hasProviderDeepSeekKey = deepSeekProvider.providerConfig() != null,
            )
        }.exceptionOrNull() as? AiSpeechFailure
    }

    /**
     * 收敛最终文本并输出结果。
     *
     * @param settings 当前会话语音设置
     * @param provider 识别服务商
     * @param text 原始识别文本
     * @param owner 本次识别归属入口
     * @author Joker.X
     */
    private suspend fun finishWith(
        settings: AiSpeechSettings,
        provider: AiAsrProvider,
        text: String,
        owner: AiSpeechOwner,
    ) {
        if (progress.isNotEmpty()) progress = ""
        val refined = if (settings.refineTranscript) AiSpeechTranscriptRefiner.refine(text) else text.trim()
        _state.value = AiRecognitionState.Idle
        if (refined.isBlank()) {
            _state.value = AiRecognitionState.Error(
                provider,
                AiSpeechFailure(AiSpeechErrorCode.NO_SPEECH, asrProvider = provider, detail = "blank_result"),
            )
            return
        }
        val autoSend = settings.autoSendOnPause && provider.supportsPauseAutoSend() && endpointTriggered.get()
        _outcomes.emit(AiRecognitionOutcome(refined, autoSend, owner))
    }
}
