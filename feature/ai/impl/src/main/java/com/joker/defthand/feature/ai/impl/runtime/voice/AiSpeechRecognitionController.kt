package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.credentialField
import com.joker.defthand.feature.ai.api.datastore.usesServerEndpoint
import com.joker.defthand.feature.ai.impl.state.AiSpeechCredentialsState
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsState
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 语音识别运行时。
 *
 * 读取语音设置决定是否启用、使用哪个服务商，并按服务商建立系统识别、流式识别或整段上传；
 * 识别结果通过 [outcomes] 交给输入栏回填，是否需要自动发送由停顿判定决定。
 *
 * 关闭识别开关时不采集音频、不建立连接，开关是运行时唯一生效点。
 *
 * @param settingsState 语音设置状态
 * @param credentialsState 语音凭据状态
 * @param system 系统识别客户端
 * @param qwenRealtime 千问实时识别客户端
 * @param doubaoRealtime 豆包流式识别客户端
 * @param qwenFlash 千问短音频识别客户端
 * @param mimo MiMo 识别客户端
 * @param deepseek DeepSeek 识别客户端
 * @param scope 应用级协程作用域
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
    @param:ApplicationScope private val scope: CoroutineScope,
) {

    /** 识别运行状态。 */
    private val _state = MutableStateFlow<AiRecognitionState>(AiRecognitionState.Idle)

    /** 对外暴露的识别运行状态。 */
    val state: StateFlow<AiRecognitionState> = _state.asStateFlow()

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

    /** 是否由停顿判定或服务端断句触发结束。 */
    private val endpointTriggered = AtomicBoolean(false)

    /**
     * 开始识别。
     *
     * 未启用识别或已有任务进行时直接返回，不采集音频也不建立连接。
     *
     * @author Joker.X
     */
    fun start() {
        if (job?.isActive == true) return
        val settings = settingsState.settings.value
        // 识别开关生效点：关闭时不启动录音与网络请求。
        if (!settings.recognitionEnabled) return
        val provider = settings.asrProvider
        val signal = CompletableDeferred<Unit>()
        activeProvider = provider
        stopSignal = signal
        partial = ""
        level = 0f
        endpointTriggered.set(false)
        _state.value = AiRecognitionState.Preparing(provider)
        job = scope.launch { runSession(settings, provider, signal) }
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
        level = 0f
        _state.value = AiRecognitionState.Idle
    }

    /** 在开始与结束之间切换，供语音按钮复用同一入口。 */
    fun toggle() {
        if (_state.value == AiRecognitionState.Idle) start() else stop()
    }

    /**
     * 执行一次识别会话。
     *
     * @param settings 语音设置
     * @param provider 识别服务商
     * @param signal 用户主动结束信号
     * @author Joker.X
     */
    private suspend fun runSession(
        settings: AiSpeechSettings,
        provider: AiAsrProvider,
        signal: CompletableDeferred<Unit>,
    ) {
        try {
            val text = if (provider == AiAsrProvider.SYSTEM) {
                system.recognize(settings, signal, ::onPartial) { markEndpoint() }
            } else {
                runRecorderSession(settings, provider)
            }
            finishWith(settings, provider, text)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            val failure = error.toSpeechFailure(asrProvider = provider)
            Timber.w("asr_failed %s", failure.code)
            _state.value = AiRecognitionState.Error(provider, failure)
        } finally {
            recorder = null
            stopSignal = null
            activeProvider = null
        }
    }

    /**
     * 录音类服务商的识别会话。
     *
     * @param settings 语音设置
     * @param provider 识别服务商
     * @return 最终文本
     * @author Joker.X
     */
    private suspend fun runRecorderSession(settings: AiSpeechSettings, provider: AiAsrProvider): String =
        coroutineScope {
            val capture = AiSpeechRecorder()
            recorder = capture
            _state.value = AiRecognitionState.Listening(provider, "", 0f)
            val captureJob = launch { capture.capture() }
            val levelJob = launch {
                capture.level.collect { value ->
                    level = value
                    if (_state.value is AiRecognitionState.Listening) {
                        _state.value = AiRecognitionState.Listening(provider, partial, value)
                    }
                }
            }
            // 非流式服务商没有服务端断句；仅在开启停顿自动发送时用本地静音判定结束录音。
            val silenceJob = if (!provider.usesServerEndpoint() && settings.autoSendOnPause) {
                launch { monitorSilence(capture, settings.autoSendSilenceMs) }
            } else {
                null
            }
            try {
                dispatch(settings, provider, capture)
            } finally {
                levelJob.cancel()
                silenceJob?.cancel()
                captureJob.cancel()
            }
        }

    /**
     * 分派到具体服务商。
     *
     * @param settings 语音设置
     * @param provider 识别服务商
     * @param capture 录音器
     * @return 最终文本
     * @author Joker.X
     */
    private suspend fun dispatch(
        settings: AiSpeechSettings,
        provider: AiAsrProvider,
        capture: AiSpeechRecorder,
    ): String {
        val key = settings.credentialsKey(provider)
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
            AiAsrProvider.SYSTEM -> error("system provider handled separately")
        }
    }

    /**
     * 读取服务商凭据。
     *
     * @param provider 识别服务商
     * @return 凭据文本，系统识别为空字符串
     * @author Joker.X
     */
    private fun AiSpeechSettings.credentialsKey(provider: AiAsrProvider): String {
        val field = provider.credentialField() ?: return ""
        return credentialsState.credentials.value.value(field)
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
     * 接收实时文本。
     *
     * @param text 实时文本
     * @author Joker.X
     */
    private fun onPartial(text: String) {
        partial = text
        val provider = activeProvider ?: return
        _state.value = AiRecognitionState.Listening(provider, text, level)
    }

    /**
     * 收敛最终文本并输出结果。
     *
     * @param settings 语音设置
     * @param provider 识别服务商
     * @param text 原始识别文本
     * @author Joker.X
     */
    private suspend fun finishWith(settings: AiSpeechSettings, provider: AiAsrProvider, text: String) {
        val refined = if (settings.refineTranscript) AiSpeechTranscriptRefiner.refine(text) else text.trim()
        _state.value = AiRecognitionState.Idle
        if (refined.isBlank()) {
            _state.value = AiRecognitionState.Error(
                provider,
                AiSpeechFailure(AiSpeechErrorCode.NO_SPEECH, asrProvider = provider, detail = "blank_result"),
            )
            return
        }
        val autoSend = settings.autoSendOnPause && endpointTriggered.get()
        _outcomes.emit(AiRecognitionOutcome(refined, autoSend))
    }
}
