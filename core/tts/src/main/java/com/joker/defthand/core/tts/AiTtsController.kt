package com.joker.defthand.core.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.annotation.VisibleForTesting
import timber.log.Timber
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 朗读状态。
 *
 * @author Joker.X
 */
enum class AiTtsState {
    /** 未朗读。 */
    IDLE,

    /** 正在朗读。 */
    PLAYING,

    /** 已暂停，停在当前句。 */
    PAUSED,
}

/**
 * 消息朗读控制器。
 *
 * 只用系统自带 TTS，不做模型下载与引擎选择；按句推进，界面据此高亮当前句。
 * 暂停语义等价于「停在当前句」：系统 TTS 没有真正暂停，重新播放时从该句开始。
 *
 * @param context 应用上下文
 * @author Joker.X
 */
@Singleton
class AiTtsController @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /**
     * 系统引擎是否可用。
     *
     * 三态：未知（尚未初始化完成）为 null，界面据此先显示按钮，避免初始化期间按钮闪烁或永不出现。
     */
    private val _available = MutableStateFlow<Boolean?>(null)

    /** 对外暴露的可用状态。 */
    val available: StateFlow<Boolean?> = _available.asStateFlow()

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

    /** 当前消息的句子列表。 */
    private var sentences: List<AiTtsSentence> = emptyList()

    /** 系统 TTS 引擎。 */
    private var engine: TextToSpeech? = null

    /** 引擎是否已完成初始化。 */
    private var initialized = false

    /**
     * 朗读一条消息。
     *
     * @param messageId 消息标识
     * @param text 消息正文
     * @author Joker.X
     */
    fun play(messageId: String, text: String) {
        val parsed = AiTtsTextParser.parse(text)
        if (parsed.isEmpty) {
            Timber.w("tts_empty %s", messageId)
            return
        }
        stop()
        sentences = parsed.sentences
        _sentenceCount.value = sentences.size
        _activeMessageId.value = messageId
        _currentSentence.value = 0
        ensureEngine { playFromCurrent() }
    }

    /**
     * 预热引擎。
     *
     * 喇叭按钮是否显示取决于引擎可用性，而引擎只在首次朗读时创建；页面出现时先预热一次，
     * 否则按钮会一直不出现。
     *
     * @author Joker.X
     */
    fun prepare() {
        if (initialized && engine != null) return
        ensureEngine {}
    }

    /**
     * 暂停：停在当前句。
     *
     * @author Joker.X
     */
    fun pause() {
        if (_state.value != AiTtsState.PLAYING) return
        engine?.stop()
        _state.value = AiTtsState.PAUSED
    }

    /**
     * 继续朗读当前句。
     *
     * @author Joker.X
     */
    fun resume() {
        if (_activeMessageId.value == null) return
        ensureEngine { playFromCurrent() }
    }

    /**
     * 跳到下一句。
     *
     * @author Joker.X
     */
    fun nextSentence() {
        if (sentences.isEmpty()) return
        val next = (_currentSentence.value + 1).coerceAtMost(sentences.lastIndex)
        _currentSentence.value = next
        ensureEngine { playFromCurrent() }
    }

    /**
     * 跳到上一句。
     *
     * @author Joker.X
     */
    fun previousSentence() {
        if (sentences.isEmpty()) return
        val prev = (_currentSentence.value - 1).coerceAtLeast(0)
        _currentSentence.value = prev
        ensureEngine { playFromCurrent() }
    }

    /**
     * 停止朗读并复位。
     *
     * @author Joker.X
     */
    fun stop() {
        engine?.stop()
        sentences = emptyList()
        _activeMessageId.value = null
        _sentenceCount.value = 0
        _currentSentence.value = 0
        _state.value = AiTtsState.IDLE
    }

    /**
     * 朗读当前句。
     *
     * 每句单独提交，`onDone` 时推进下标，声音与高亮天然同步。
     *
     * @author Joker.X
     */
    private fun playFromCurrent() {
        val tts = engine ?: return
        val sentence = sentences.getOrNull(_currentSentence.value) ?: run {
            stop()
            return
        }
        tts.speak(
            sentence.text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            utteranceId(_currentSentence.value),
        )
        _state.value = AiTtsState.PLAYING
    }

    /**
     * 懒初始化系统引擎。
     *
     * @param onReady 引擎可用后的回调
     * @author Joker.X
     */
    private fun ensureEngine(onReady: () -> Unit) {
        if (initialized && engine != null) {
            onReady()
            return
        }
        engine = TextToSpeech(context) { status ->
            if (status != TextToSpeech.SUCCESS) {
                _available.value = false
                Timber.w("tts_init_failed %s", status)
                return@TextToSpeech
            }
            val tts = engine
            if (tts == null) {
                _available.value = false
                return@TextToSpeech
            }
            initialized = true
            _available.value = configureLanguage(tts)
            Timber.d("tts_ready available=%s", _available.value)
            tts.setOnUtteranceProgressListener(
                object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit

                    override fun onDone(utteranceId: String?) {
                        // 播完当前句推进到下一句；已是末句时复位。
                        if (_state.value != AiTtsState.PLAYING) return
                        val next = _currentSentence.value + 1
                        if (next >= sentences.size) {
                            stop()
                        } else {
                            _currentSentence.value = next
                            playFromCurrent()
                        }
                    }

                    override fun onError(utteranceId: String?) {
                        Timber.w("tts_error %s", utteranceId.orEmpty())
                        stop()
                    }
                },
            )
            onReady()
        }
    }

    /**
     * 配置朗读语言。
     *
     * 优先系统语言；引擎缺该语言数据时退回英文，仍不支持则判定不可用。
     *
     * @param tts 引擎
     * @return 可用时为 true
     * @author Joker.X
     */
    private fun configureLanguage(tts: TextToSpeech): Boolean {
        val result = runCatching { tts.setLanguage(Locale.getDefault()) }.getOrNull()
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallback = runCatching { tts.setLanguage(Locale.US) }.getOrNull()
            return fallback != TextToSpeech.LANG_MISSING_DATA &&
                fallback != TextToSpeech.LANG_NOT_SUPPORTED
        }
        return result != null
    }

    /**
     * 生成 utterance 标识。
     *
     * @param index 句子下标
     * @return 标识
     * @author Joker.X
     */
    private fun utteranceId(index: Int): String = "ai_tts_" + index

    /**
     * 释放引擎。
     *
     * @author Joker.X
     */
    @VisibleForTesting
    fun release() {
        stop()
        engine?.shutdown()
        engine = null
        initialized = false
    }


}
