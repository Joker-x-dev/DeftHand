package com.joker.defthand.feature.ai.impl.tts

import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.core.tts.AiTtsSentence
import com.joker.defthand.core.tts.AiTtsState
import com.joker.defthand.core.tts.AiTtsTextParser
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechErrorCode
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechPcmPlayer
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechSynthesizer
import com.joker.defthand.feature.ai.impl.runtime.voice.isCloudSynthesis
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 设置感知的消息朗读控制器。
 *
 * 按 [AiSpeechSettings.ttsProvider] 选择系统 TTS 或云端合成：系统引擎在本地按句朗读，云端服务商
 * 逐句合成 PCM 后流式播放。两种路径共用同一套句子推进与状态契约，页面控制条无需感知差异。
 *
 * 关闭播报时不再保留引擎，[available] 为 false，页面据此隐藏朗读入口。
 *
 * @param settingsState 语音设置状态
 * @param credentialsState 语音凭据状态
 * @param synthesizer 云端语音合成路由
 * @param systemEngine 系统 TTS 引擎
 * @param previewer 试听器
 * @param deepSeekProvider DeepSeek 模型供应商凭据复用来源
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
internal class AiTtsPlayer @Inject constructor(
    private val settingsState: AiSpeechSettingsState,
    private val credentialsState: AiSpeechCredentialsState,
    private val synthesizer: AiSpeechSynthesizer,
    private val systemEngine: AiSystemTtsEngine,
    private val previewer: AiTtsPreviewer,
    private val deepSeekProvider: com.joker.defthand.feature.ai.impl.runtime.voice.AiDeepSeekSpeechProvider,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {

    /** 朗读能力是否可用，null 表示引擎尚未初始化。 */
    val available: StateFlow<Boolean?> = combine(
        settingsState.settings,
        systemEngine.available,
    ) { settings, engineReady ->
        when (settings.ttsProvider) {
            AiTtsProvider.NONE -> false
            AiTtsProvider.SYSTEM -> engineReady
            else -> true
        }
    }.stateIn(applicationScope, SharingStarted.Eagerly, null)

    /** 正在朗读的消息标识。 */
    private val _activeMessageId = MutableStateFlow<String?>(null)

    /** 对外暴露的朗读消息标识。 */
    val activeMessageId: StateFlow<String?> = _activeMessageId.asStateFlow()

    /** 当前朗读状态。 */
    private val _state = MutableStateFlow(AiTtsState.IDLE)

    /** 对外暴露的朗读状态。 */
    val state: StateFlow<AiTtsState> = _state.asStateFlow()

    /** 当前句下标。 */
    private val _currentSentence = MutableStateFlow(0)

    /** 对外暴露的当前句下标。 */
    val currentSentence: StateFlow<Int> = _currentSentence.asStateFlow()

    /** 句子总数。 */
    private val _sentenceCount = MutableStateFlow(0)

    /** 对外暴露的句子总数。 */
    val sentenceCount: StateFlow<Int> = _sentenceCount.asStateFlow()

    /** 最近一次朗读失败。 */
    private val _lastFailure = MutableStateFlow<AiSpeechFailure?>(null)

    /** 对外暴露的朗读失败。 */
    val lastFailure: StateFlow<AiSpeechFailure?> = _lastFailure.asStateFlow()

    /** 对外暴露的试听状态。 */
    val previewState: StateFlow<AiTtsPreviewState> = previewer.state

    /** 对外暴露的试听失败。 */
    val previewFailure: StateFlow<AiSpeechFailure?> = previewer.failure

    /** 当前消息的句子列表。 */
    private var sentences: List<AiTtsSentence> = emptyList()

    /** 云端朗读任务。 */
    private var playJob: Job? = null

    /** 正在使用的音频播放器，停止时立即释放以中断阻塞写入。 */
    @Volatile
    private var activePlayer: AiSpeechPcmPlayer? = null

    /** 播放代次，用于丢弃被停止或替换的旧任务回调。 */
    private var generation = 0

    init {
        // 服务商变化时释放不再使用的系统引擎；关闭播报时停止当前朗读与试听。
        applicationScope.launch {
            settingsState.settings.collect { settings ->
                when (settings.ttsProvider) {
                    AiTtsProvider.NONE -> {
                        stop()
                        previewer.stop()
                        systemEngine.release()
                    }
                    AiTtsProvider.SYSTEM -> systemEngine.applySettings(settings)
                    else -> systemEngine.release()
                }
            }
        }
    }

    /**
     * 朗读一条消息。
     *
     * @param messageId 消息标识
     * @param text 消息正文
     * @author Joker.X
     */
    fun play(messageId: String, text: String) {
        if (settingsState.settings.value.ttsProvider == AiTtsProvider.NONE) return
        val parsed = AiTtsTextParser.parse(text)
        if (parsed.isEmpty) return
        stop()
        sentences = parsed.sentences
        _sentenceCount.value = sentences.size
        _activeMessageId.value = messageId
        _currentSentence.value = 0
        playCurrent()
    }

    /**
     * 预热朗读能力。
     *
     * @author Joker.X
     */
    fun prepare() {
        val settings = settingsState.settings.value
        if (settings.ttsProvider == AiTtsProvider.SYSTEM) systemEngine.prepare()
    }

    /**
     * 暂停：停在当前句。
     *
     * @author Joker.X
     */
    fun pause() {
        if (_state.value != AiTtsState.PLAYING) return
        generation++
        activePlayer?.close()
        playJob?.cancel()
        playJob = null
        systemEngine.stop()
        _state.value = AiTtsState.PAUSED
    }

    /**
     * 从当前句继续朗读。
     *
     * @author Joker.X
     */
    fun resume() {
        if (_activeMessageId.value == null) return
        playCurrent()
    }

    /** 跳到下一句。 */
    fun nextSentence() {
        if (sentences.isEmpty()) return
        _currentSentence.value = (_currentSentence.value + 1).coerceAtMost(sentences.lastIndex)
        playCurrent()
    }

    /** 跳到上一句。 */
    fun previousSentence() {
        if (sentences.isEmpty()) return
        _currentSentence.value = (_currentSentence.value - 1).coerceAtLeast(0)
        playCurrent()
    }

    /** 停止朗读并复位。 */
    fun stop() {
        generation++
        activePlayer?.close()
        playJob?.cancel()
        playJob = null
        systemEngine.stop()
        sentences = emptyList()
        _activeMessageId.value = null
        _sentenceCount.value = 0
        _currentSentence.value = 0
        _state.value = AiTtsState.IDLE
    }

    /**
     * 试听指定配置。
     *
     * 未传入草稿时使用已保存设置；设置页传入页面草稿，使试听使用当前填写内容且不落盘。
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
        previewer.preview(text, draftSettings, draftCredentials)
    }

    /** 停止试听。 */
    fun stopPreview() = previewer.stop()

    /** 清除最近一次朗读失败。 */
    fun clearFailure() {
        _lastFailure.value = null
    }

    /** 朗读当前句。 */
    private fun playCurrent() {
        val sentence = sentences.getOrNull(_currentSentence.value)
        if (sentence == null) {
            stop()
            return
        }
        val settings = settingsState.settings.value
        if (settings.ttsProvider == AiTtsProvider.NONE) {
            stop()
            return
        }
        if (settings.ttsProvider.isCloudSynthesis()) {
            playCloud(sentence.text)
        } else {
            speakSystem(sentence.text)
        }
    }

    /**
     * 交给系统引擎朗读当前句。
     *
     * @param text 句子文本
     * @author Joker.X
     */
    private fun speakSystem(text: String) {
        val token = generation
        _state.value = AiTtsState.PLAYING
        systemEngine.speak(
            text = text,
            utteranceId = utteranceId(_currentSentence.value),
            onDone = { onSentenceDone(token) },
            onError = {
                if (token == generation) {
                    _lastFailure.value = AiSpeechFailure(AiSpeechErrorCode.AUDIO, AiTtsProvider.SYSTEM)
                    stopInternal(token)
                }
            },
            onUnavailable = {
                if (token == generation) {
                    _lastFailure.value = AiSpeechFailure(AiSpeechErrorCode.AUDIO, AiTtsProvider.SYSTEM, detail = "unavailable")
                    stopInternal(token)
                }
            },
        )
    }

    /**
     * 合成并播放一句云端语音。
     *
     * @param text 句子文本
     * @author Joker.X
     */
    private fun playCloud(text: String) {
        playJob?.cancel()
        val token = ++generation
        val settings = settingsState.settings.value
        val credentials = credentialsState.credentials.value
        _state.value = AiTtsState.PLAYING
        playJob = applicationScope.launch(Dispatchers.IO) {
            val player = AiSpeechPcmPlayer()
            activePlayer = player
            val completed = try {
                // DeepSeek 独立 Key 为空时复用模型供应商中的 DeepSeek 凭据。
                val resolved = deepSeekProvider.resolve(settings, credentials)
                synthesizer.synthesize(resolved.first, resolved.second, text) { player.write(it) }
                player.awaitDrained()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                val failure = error.toSpeechFailure(ttsProvider = settings.ttsProvider)
                Timber.w("tts_cloud_failed %s", failure.code)
                if (token == generation) {
                    _lastFailure.value = failure
                    stopInternal(token)
                }
                false
            } finally {
                activePlayer = null
                player.close()
            }
            if (completed && token == generation) advance(token)
        }
    }

    /**
     * 系统引擎读完一句后推进。
     *
     * @param token 播放代次
     * @author Joker.X
     */
    private fun onSentenceDone(token: Int) {
        if (token != generation || _state.value != AiTtsState.PLAYING) return
        nextOrStop(token)
    }

    /**
     * 云端播放完成后推进。
     *
     * @param token 播放代次
     * @author Joker.X
     */
    private fun advance(token: Int) {
        if (token != generation) return
        nextOrStop(token)
    }

    /**
     * 推进到下一句或结束。
     *
     * @param token 播放代次
     * @author Joker.X
     */
    private fun nextOrStop(token: Int) {
        val next = _currentSentence.value + 1
        if (next >= sentences.size) {
            stopInternal(token)
            return
        }
        _currentSentence.value = next
        playCurrent()
    }

    /**
     * 不增加代次地复位状态，供播放任务自然结束使用。
     *
     * @param token 播放代次
     * @author Joker.X
     */
    private fun stopInternal(token: Int) {
        if (token != generation) return
        generation++
        playJob = null
        sentences = emptyList()
        _activeMessageId.value = null
        _sentenceCount.value = 0
        _currentSentence.value = 0
        _state.value = AiTtsState.IDLE
    }

    /**
     * 生成 utterance 标识。
     *
     * @param index 句子下标
     * @return 标识
     * @author Joker.X
     */
    private fun utteranceId(index: Int): String = "ai_tts_" + index
}