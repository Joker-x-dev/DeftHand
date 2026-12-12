package com.joker.defthand.feature.ai.impl.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.joker.defthand.feature.ai.api.datastore.AiSpeechLanguage
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 系统 TTS 引擎封装。
 *
 * 负责引擎懒初始化、语言、语速与音调的配置以及按话语标识回调；朗读控制器与试听共用同一实例，
 * 避免同一时刻存在两个引擎。引擎初始化失败后保持不可用，直到显式释放后重新初始化。
 *
 * @param context 应用上下文
 * @author Joker.X
 */
@Singleton
internal class AiSystemTtsEngine @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {

    /** 引擎是否可用，null 表示尚未初始化。 */
    private val _available = MutableStateFlow<Boolean?>(null)

    /** 对外暴露的可用状态。 */
    val available: StateFlow<Boolean?> = _available.asStateFlow()

    /** 系统引擎。 */
    private var engine: TextToSpeech? = null

    /** 是否已完成初始化。 */
    private var initialized = false

    /** 是否正在初始化。 */
    private var initializing = false

    /** 初始化是否失败。 */
    private var failed = false

    /** 当前设置，引擎就绪后立即应用。 */
    private var settings = AiSpeechSettings()

    /** 等待引擎就绪的请求。 */
    private val pending = mutableListOf<Pair<() -> Unit, () -> Unit>>()

    /** 话语回调，按标识索引。 */
    private val callbacks = ConcurrentHashMap<String, UtteranceCallbacks>()

    /**
     * 应用语言、语速与音调。
     *
     * @param settings 语音设置
     * @author Joker.X
     */
    fun applySettings(settings: AiSpeechSettings) {
        this.settings = settings
        val tts = engine ?: return
        if (!initialized) return
        _available.value = configure(tts, settings)
    }

    /**
     * 预热引擎。
     *
     * @author Joker.X
     */
    fun prepare() {
        ensureReady({}, {})
    }

    /**
     * 朗读一段文本。
     *
     * @param text 文本
     * @param utteranceId 话语标识
     * @param onDone 朗读完成回调
     * @param onError 朗读失败回调
     * @param onUnavailable 引擎不可用回调
     * @author Joker.X
     */
    fun speak(
        text: String,
        utteranceId: String,
        onDone: () -> Unit,
        onError: () -> Unit,
        onUnavailable: () -> Unit = {},
    ) {
        callbacks[utteranceId] = UtteranceCallbacks(onDone, onError)
        ensureReady(
            onReady = {
                val tts = engine
                if (tts == null) {
                    callbacks.remove(utteranceId)
                    onUnavailable()
                    return@ensureReady
                }
                tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            },
            onUnavailable = {
                callbacks.remove(utteranceId)
                onUnavailable()
            },
        )
    }

    /**
     * 停止当前朗读。
     *
     * @author Joker.X
     */
    fun stop() {
        engine?.stop()
        callbacks.clear()
    }

    /**
     * 释放引擎。
     *
     * @author Joker.X
     */
    fun release() {
        if (engine == null && !initialized && !initializing && !failed) return
        callbacks.clear()
        pending.clear()
        engine?.shutdown()
        engine = null
        initialized = false
        initializing = false
        failed = false
        _available.value = null
    }

    /**
     * 确保引擎可用后执行。
     *
     * @param onReady 就绪回调
     * @param onUnavailable 不可用回调
     * @author Joker.X
     */
    private fun ensureReady(onReady: () -> Unit, onUnavailable: () -> Unit) {
        if (initialized && engine != null) {
            onReady()
            return
        }
        if (failed) {
            onUnavailable()
            return
        }
        pending += onReady to onUnavailable
        if (initializing) return
        initializing = true
        engine = TextToSpeech(context) { status ->
            initializing = false
            val tts = engine
            if (status != TextToSpeech.SUCCESS || tts == null) {
                failed = true
                _available.value = false
                val waiting = pending.toList()
                pending.clear()
                waiting.forEach { it.second() }
                return@TextToSpeech
            }
            initialized = true
            _available.value = configure(tts, settings)
            tts.setOnUtteranceProgressListener(listener)
            val waiting = pending.toList()
            pending.clear()
            waiting.forEach { it.first() }
        }
    }

    /** 话语进度监听。 */
    private val listener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) {
            callbacks.remove(utteranceId)?.onDone?.invoke()
        }

        @Suppress("OVERRIDE_DEPRECATION")
        override fun onError(utteranceId: String?) {
            callbacks.remove(utteranceId)?.onError?.invoke()
        }
    }

    /**
     * 配置语言、语速与音调。
     *
     * 语言不受支持时回退英文；仍不支持则判定引擎不可用。
     *
     * @param tts 引擎
     * @param settings 语音设置
     * @return 可用时为 true
     * @author Joker.X
     */
    private fun configure(tts: TextToSpeech, settings: AiSpeechSettings): Boolean {
        runCatching { tts.setSpeechRate(settings.speechRate) }
        runCatching { tts.setPitch(settings.pitch) }
        val result = runCatching { tts.setLanguage(settings.synthesisLanguage.toLocale()) }.getOrNull()
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallback = runCatching { tts.setLanguage(Locale.US) }.getOrNull()
            return fallback != TextToSpeech.LANG_MISSING_DATA &&
                fallback != TextToSpeech.LANG_NOT_SUPPORTED
        }
        return result != null
    }
}

/**
 * 单个话语的完成与失败回调。
 *
 * @param onDone 完成回调
 * @param onError 失败回调
 * @author Joker.X
 */
private class UtteranceCallbacks(
    val onDone: () -> Unit,
    val onError: () -> Unit,
)

/**
 * 语音设置语言转系统区域。
 *
 * @return 系统区域语言
 * @author Joker.X
 */
internal fun AiSpeechLanguage.toLocale(): Locale = when (this) {
    AiSpeechLanguage.SYSTEM -> Locale.getDefault()
    AiSpeechLanguage.CHINESE -> Locale.SIMPLIFIED_CHINESE
    AiSpeechLanguage.ENGLISH -> Locale.US
}
