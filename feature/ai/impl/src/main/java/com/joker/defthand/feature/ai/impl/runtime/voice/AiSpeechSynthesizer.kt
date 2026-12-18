package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import javax.inject.Inject
import javax.inject.Singleton
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 播报服务商是否由云端合成。
 *
 * @return 需要网络合成的服务商为 true
 * @author Joker.X
 */
internal fun AiTtsProvider.isCloudSynthesis(): Boolean = when (this) {
    AiTtsProvider.NONE, AiTtsProvider.SYSTEM -> false
    else -> true
}

/**
 * 云端语音合成路由。
 *
 * 按当前播报服务商把文本交给对应实现，每个服务商的协议、鉴权与音频格式由各自的客户端负责；
 * 系统引擎不在此处理，由朗读控制器直接调用系统 TTS。
 *
 * @param qwen 千问合成客户端
 * @param doubao 豆包合成客户端
 * @param gemini Gemini 合成客户端
 * @param minimax MiniMax 合成客户端
 * @param mimo MiMo 合成客户端
 * @param deepseek DeepSeek 合成客户端
 * @param openai OpenAI 兼容合成客户端
 * @author Joker.X
 */
@Singleton
internal class AiSpeechSynthesizer @Inject constructor(
    private val qwen: AiTtsQwenClient,
    private val doubao: AiTtsDoubaoClient,
    private val gemini: AiTtsGeminiClient,
    private val minimax: AiTtsMiniMaxClient,
    private val mimo: AiTtsMimoClient,
    private val deepseek: AiTtsDeepSeekClient,
    private val openai: AiOpenAiSpeechClient,
) {

    /**
     * 合成一段文本。
     *
     * @param settings 语音设置
     * @param credentials 语音凭据
     * @param text 待合成文本
     * @param onAudio PCM 数据回调
     * @throws AiSpeechFailure 服务商未配置或合成失败时
     * @author Joker.X
     */
    suspend fun synthesize(
        settings: AiSpeechSettings,
        credentials: AiSpeechCredentials,
        text: String,
        onAudio: (ByteArray) -> Unit,
    ) {
        val content = text.trim()
        if (content.isEmpty()) {
            throw AiSpeechFailure(AiSpeechErrorCode.NO_SPEECH, settings.ttsProvider, detail = "empty_text")
        }
        when (settings.ttsProvider) {
            AiTtsProvider.QWEN -> qwen.synthesize(settings.qwen, credentials.qwenTts, content, onAudio)
            AiTtsProvider.DOUBAO -> doubao.synthesize(settings.doubao, credentials.doubaoTts, content, onAudio)
            AiTtsProvider.GEMINI -> gemini.synthesize(settings.gemini, credentials.geminiTts, content, onAudio)
            AiTtsProvider.MINIMAX -> minimax.synthesize(settings.minimax, credentials.minimaxTts, content, onAudio)
            AiTtsProvider.MIMO -> mimo.synthesize(settings.mimoTts, credentials.mimoTts, content, onAudio)
            AiTtsProvider.DEEPSEEK -> deepseek.synthesize(settings.deepseekTts, credentials.deepseekTts, content, onAudio)
            AiTtsProvider.OPENAI_COMPATIBLE ->
                openai.synthesize(settings.openaiTts, credentials.openaiTts, content, onAudio)
            AiTtsProvider.NONE, AiTtsProvider.SYSTEM -> throw AiSpeechFailure(
                AiSpeechErrorCode.CONFIGURATION,
                settings.ttsProvider,
                detail = "not_cloud_provider",
            )
        }
    }
}
