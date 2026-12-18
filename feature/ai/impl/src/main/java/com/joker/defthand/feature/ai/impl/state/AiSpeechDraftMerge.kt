package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings

/**
 * 语音设置的编辑方向。
 *
 * 识别设置页与播报设置页各自只拥有本方向的字段；OSS 临时存储随识别方向一起保存。
 *
 * @author Joker.X
 */
internal enum class AiSpeechEditDirection {

    /** 语音识别方向：识别服务、识别开关、识别偏好与 OSS 临时存储。 */
    RECOGNITION,

    /** 语音播报方向：播报服务、音色、语速、风格与自动朗读开关。 */
    SYNTHESIS,
}

/**
 * 把播报方向草稿合并进当前已保存设置。
 *
 * 只覆盖播报方向字段，识别方向的开关、服务与 OSS 配置保留当前已保存值，
 * 使两页同时持有旧草稿时各自保存不会覆盖对方结果。
 *
 * @param draft 播报设置页草稿
 * @return 合并后的完整设置
 * @author Joker.X
 */
internal fun AiSpeechSettings.mergeSynthesisDraft(draft: AiSpeechSettings): AiSpeechSettings = copy(
    synthesisEnabled = draft.synthesisEnabled,
    ttsProvider = draft.ttsProvider,
    autoSpeak = draft.autoSpeak,
    chatAutoSpeak = draft.chatAutoSpeak,
    synthesisLanguage = draft.synthesisLanguage,
    speechRate = draft.speechRate,
    pitch = draft.pitch,
    qwen = draft.qwen,
    doubao = draft.doubao,
    gemini = draft.gemini,
    minimax = draft.minimax,
    mimoTts = draft.mimoTts,
    deepseekTts = draft.deepseekTts,
    openaiTts = draft.openaiTts,
)

/**
 * 把识别方向草稿合并进当前已保存设置。
 *
 * 只覆盖识别方向字段，播报方向的开关、服务、音色与朗读参数保留当前已保存值。
 *
 * @param draft 识别设置页草稿
 * @return 合并后的完整设置
 * @author Joker.X
 */
internal fun AiSpeechSettings.mergeRecognitionDraft(draft: AiSpeechSettings): AiSpeechSettings = copy(
    recognitionEnabled = draft.recognitionEnabled,
    recognitionLanguage = draft.recognitionLanguage,
    asrProvider = draft.asrProvider,
    qwenAsr = draft.qwenAsr,
    doubaoAsr = draft.doubaoAsr,
    mimoAsr = draft.mimoAsr,
    deepseekAsr = draft.deepseekAsr,
    openaiAsr = draft.openaiAsr,
    oss = draft.oss,
    autoSendOnPause = draft.autoSendOnPause,
    autoSendSilenceMs = draft.autoSendSilenceMs,
    refineTranscript = draft.refineTranscript,
    language = draft.language,
)

/**
 * 把播报方向草稿凭据合并进当前已保存凭据。
 *
 * 只覆盖播报服务凭据，识别服务凭据与 OSS AccessKey 对保留当前已保存值。
 *
 * @param draft 播报设置页凭据草稿
 * @return 合并后的完整凭据
 * @author Joker.X
 */
internal fun AiSpeechCredentials.mergeSynthesisDraft(draft: AiSpeechCredentials): AiSpeechCredentials = copy(
    qwenTts = draft.qwenTts,
    doubaoTts = draft.doubaoTts,
    geminiTts = draft.geminiTts,
    minimaxTts = draft.minimaxTts,
    mimoTts = draft.mimoTts,
    deepseekTts = draft.deepseekTts,
    openaiTts = draft.openaiTts,
)

/**
 * 把识别方向草稿凭据合并进当前已保存凭据。
 *
 * 只覆盖识别服务凭据与 OSS AccessKey 对，播报服务凭据保留当前已保存值。
 *
 * @param draft 识别设置页凭据草稿
 * @return 合并后的完整凭据
 * @author Joker.X
 */
internal fun AiSpeechCredentials.mergeRecognitionDraft(draft: AiSpeechCredentials): AiSpeechCredentials = copy(
    qwenAsr = draft.qwenAsr,
    doubaoAsr = draft.doubaoAsr,
    mimoAsr = draft.mimoAsr,
    deepseekAsr = draft.deepseekAsr,
    openaiAsr = draft.openaiAsr,
    ossAccessKeyId = draft.ossAccessKeyId,
    ossAccessKeySecret = draft.ossAccessKeySecret,
)
