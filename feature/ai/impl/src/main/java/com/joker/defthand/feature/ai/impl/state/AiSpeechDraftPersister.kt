package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings

/**
 * 按编辑方向保存语音设置草稿。
 *
 * 设置与凭据都基于各自状态持有者中的最新已保存值按方向合并后写入，
 * 两页同时持有旧草稿时只覆盖本方向字段，不覆盖另一方向刚保存的结果。
 *
 * @param settingsState 语音设置状态
 * @param credentialsState 语音凭据状态
 * @param direction 当前页面的编辑方向
 * @param draftSettings 页面设置草稿
 * @param draftCredentials 页面凭据草稿
 * @return 实际写入的完整设置与凭据；任一步写入失败时返回失败
 * @author Joker.X
 */
internal suspend fun persistSpeechDraft(
    settingsState: AiSpeechSettingsState,
    credentialsState: AiSpeechCredentialsState,
    direction: AiSpeechEditDirection,
    draftSettings: AiSpeechSettings,
    draftCredentials: AiSpeechCredentials,
): Result<Pair<AiSpeechSettings, AiSpeechCredentials>> {
    val synthesis = direction == AiSpeechEditDirection.SYNTHESIS
    val settingsResult = settingsState.updateAndSave { current ->
        if (synthesis) current.mergeSynthesisDraft(draftSettings) else current.mergeRecognitionDraft(draftSettings)
    }
    if (settingsResult.isFailure) {
        return Result.failure(settingsResult.exceptionOrNull() ?: IllegalStateException("save_failed"))
    }
    val mergedSettings = settingsState.settings.value
    val credentialsResult = credentialsState.updateAndSave { current ->
        if (synthesis) current.mergeSynthesisDraft(draftCredentials) else current.mergeRecognitionDraft(draftCredentials)
    }
    if (credentialsResult.isFailure) {
        return Result.failure(credentialsResult.exceptionOrNull() ?: IllegalStateException("save_failed"))
    }
    return Result.success(mergedSettings to credentialsState.credentials.value)
}
