package com.joker.defthand.feature.ai.impl.tts

import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechErrorCode
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechPcmPlayer
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechSynthesizer
import com.joker.defthand.feature.ai.impl.runtime.voice.toSpeechFailure
import com.joker.defthand.feature.ai.impl.state.AiSpeechCredentialsState
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsState
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 试听状态。
 *
 * @author Joker.X
 */
internal enum class AiTtsPreviewState {

    /** 未试听。 */
    IDLE,

    /** 正在合成。 */
    LOADING,

    /** 正在播放。 */
    PLAYING,
}

/**
 * 语音试听器。
 *
 * 使用当前播报配置朗读示例文本：系统引擎直接朗读，云端服务商合成后流式播放。
 * 未配置凭据或服务商时立即给出失败状态，由页面提示具体缺少的配置，而不是静默无响应。
 *
 * @param settingsState 语音设置状态
 * @param credentialsState 语音凭据状态
 * @param synthesizer 云端语音合成路由
 * @param systemEngine 系统 TTS 引擎
 * @param deepSeekProvider DeepSeek 模型供应商凭据复用来源
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
internal class AiTtsPreviewer @Inject constructor(
    private val settingsState: AiSpeechSettingsState,
    private val credentialsState: AiSpeechCredentialsState,
    private val synthesizer: AiSpeechSynthesizer,
    private val systemEngine: AiSystemTtsEngine,
    private val deepSeekProvider: com.joker.defthand.feature.ai.impl.runtime.voice.AiDeepSeekSpeechProvider,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {

    /** 试听状态。 */
    private val _state = MutableStateFlow(AiTtsPreviewState.IDLE)

    /** 对外暴露的试听状态。 */
    val state: StateFlow<AiTtsPreviewState> = _state.asStateFlow()

    /** 最近一次试听失败。 */
    private val _failure = MutableStateFlow<AiSpeechFailure?>(null)

    /** 对外暴露的试听失败。 */
    val failure: StateFlow<AiSpeechFailure?> = _failure.asStateFlow()

    /** 试听任务。 */
    private var job: Job? = null

    /** 正在使用的音频播放器，停止时立即释放以中断阻塞写入。 */
    @Volatile
    private var activePlayer: AiSpeechPcmPlayer? = null

    /** 试听代次，用于丢弃被停止的旧任务回调。 */
    @Volatile
    private var generation = 0

    /**
     * 试听指定配置。
     *
     * 未传入配置时使用已保存设置与凭据；设置页传入页面草稿，使试听使用当前填写内容且不落盘。
     *
     * @param text 示例文本
     * @param draftSettings 页面草稿语音设置
     * @param draftCredentials 页面草稿语音凭据
     * @author Joker.X
     */
    fun preview(
        text: String,
        draftSettings: AiSpeechSettings? = null,
        draftCredentials: AiSpeechCredentials? = null,
    ) {
        stop()
        val content = text.trim()
        if (content.isEmpty()) return
        val settings = draftSettings ?: settingsState.settings.value
        val credentials = draftCredentials ?: credentialsState.credentials.value
        val provider = settings.ttsProvider
        if (provider == AiTtsProvider.NONE) {
            _failure.value = AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, provider, detail = "no_provider")
            _state.value = AiTtsPreviewState.IDLE
            return
        }
        _failure.value = null
        _state.value = AiTtsPreviewState.LOADING
        val token = generation
        if (provider == AiTtsProvider.SYSTEM) {
            _state.value = AiTtsPreviewState.PLAYING
            systemEngine.speak(
                text = content,
                utteranceId = PREVIEW_UTTERANCE_ID,
                onDone = { if (token == generation) _state.value = AiTtsPreviewState.IDLE },
                onError = { if (token == generation) fail(AiSpeechFailure(AiSpeechErrorCode.AUDIO, provider, detail = "tts_error")) },
                onUnavailable = { if (token == generation) fail(AiSpeechFailure(AiSpeechErrorCode.AUDIO, provider, detail = "engine_missing")) },
            )
            return
        }
        job = applicationScope.launch(Dispatchers.IO) {
            val player = AiSpeechPcmPlayer()
            activePlayer = player
            try {
                val resolved = deepSeekProvider.resolve(settings, credentials)
                synthesizer.synthesize(resolved.first, resolved.second, content) { player.write(it) }
                if (token != generation) return@launch
                _state.value = AiTtsPreviewState.PLAYING
                player.awaitDrained()
                if (token == generation) _state.value = AiTtsPreviewState.IDLE
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                if (token == generation) fail(error.toSpeechFailure(ttsProvider = provider))
            } finally {
                if (activePlayer === player) activePlayer = null
                player.close()
            }
        }
    }

    /** 停止试听。 */
    fun stop() {
        generation++
        activePlayer?.close()
        job?.cancel()
        job = null
        if (_state.value != AiTtsPreviewState.IDLE) {
            systemEngine.stop()
            _state.value = AiTtsPreviewState.IDLE
        }
    }

    /**
     * 记录试听失败。
     *
     * @param failure 语音链路异常
     * @author Joker.X
     */
    private fun fail(failure: AiSpeechFailure) {
        Timber.w("tts_preview_failed %s", failure.code)
        _failure.value = failure
        _state.value = AiTtsPreviewState.IDLE
    }

    private companion object {

        /** 试听使用的话语标识。 */
        const val PREVIEW_UTTERANCE_ID = "ai_tts_preview"
    }
}
