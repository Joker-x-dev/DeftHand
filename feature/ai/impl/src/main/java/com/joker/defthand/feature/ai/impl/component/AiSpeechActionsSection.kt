package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.runtime.voice.AiRecognitionState
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.viewmodel.AiSpeechSaveOutcome

/**
 * 语音设置显式保存区。
 *
 * 草稿编辑不即时生效，点击保存按钮后由 ViewModel 统一校验并落盘；保存中禁用按钮，
 * 保存成功后清空上次结果，保存失败或缺少字段时展示具体原因。
 *
 * @param saving 是否正在保存
 * @param outcome 最近一次保存结果
 * @param hasPendingChanges 是否存在未保存的草稿修改
 * @param onSave 保存回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechSaveSection(
    saving: Boolean,
    outcome: AiSpeechSaveOutcome?,
    hasPendingChanges: Boolean,
    onSave: () -> Unit,
) {
    val status = when (outcome) {
        is AiSpeechSaveOutcome.Saved -> stringResource(
            if (outcome.hasPendingChanges) AiImplRes.string.ai_speech_saved_pending else AiImplRes.string.ai_speech_saved,
        )
        is AiSpeechSaveOutcome.Failed -> stringResource(AiImplRes.string.ai_speech_save_failed, outcome.failure.message())
        null -> if (hasPendingChanges) stringResource(AiImplRes.string.ai_speech_unsaved) else null
    }
    val isError = outcome is AiSpeechSaveOutcome.Failed
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
        AppButton(
            text = stringResource(
                if (saving) AiImplRes.string.ai_speech_saving else AiImplRes.string.ai_speech_save,
            ),
            onClick = onSave,
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
        )
        if (status != null) {
            AppText(
                text = status,
                level = AppTextLevel.LABEL,
                color = if (isError) AppColors.error else AppColors.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * 识别测试区。
 *
 * 使用当前页面草稿启动一次识别会话，不保存配置；测试进行中展示实时文本或异步转写阶段，
 * 结束后展示最近一次识别文本，失败时展示具体原因。
 *
 * @param state 识别运行状态
 * @param testing 是否由页面发起并正在测试
 * @param resultText 最近一次识别文本
 * @param preflightFailure 草稿预检失败
 * @param onStart 开始测试回调
 * @param onStop 完成录音回调
 * @param onCancel 取消测试回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechRecognitionTestSection(
    state: AiRecognitionState,
    testing: Boolean,
    resultText: String,
    preflightFailure: AiSpeechFailure?,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onCancel: () -> Unit,
) {
    val active = state is AiRecognitionState.Preparing ||
        state is AiRecognitionState.Listening ||
        state is AiRecognitionState.Finishing
    val failure = preflightFailure ?: (state as? AiRecognitionState.Error)?.failure
    val progress = when {
        state is AiRecognitionState.Listening && state.partial == "uploading" ->
            stringResource(AiImplRes.string.ai_speech_test_uploading)
        state is AiRecognitionState.Listening && state.partial == "transcribing" ->
            stringResource(AiImplRes.string.ai_speech_test_transcribing)
        state is AiRecognitionState.Listening -> state.partial.ifBlank { stringResource(AiImplRes.string.ai_speech_test_listening) }
        state is AiRecognitionState.Finishing -> state.partial.ifBlank { stringResource(AiImplRes.string.ai_speech_test_listening) }
        state is AiRecognitionState.Preparing -> stringResource(AiImplRes.string.ai_speech_test_listening)
        else -> null
    }
    val summary = when {
        failure != null -> failure.message()
        progress != null -> progress
        resultText.isNotBlank() -> stringResource(AiImplRes.string.ai_speech_test_result, resultText)
        else -> null
    }
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
        AppCard {
            AppBasicComponent(
                title = stringResource(
                    if (active) AiImplRes.string.ai_speech_test_finish else AiImplRes.string.ai_speech_test_recognition,
                ),
                summary = summary,
                summaryColor = if (failure != null) AppColors.error else null,
                enabled = true,
                onClick = { if (active) onStop() else onStart() },
                endActions = if (active) {
                    {
                        AppTextButton(
                            text = stringResource(AiImplRes.string.ai_speech_test_cancel),
                            onClick = onCancel,
                        )
                    }
                } else {
                    null
                },
            )
        }
        AiSpeechNote(stringResource(AiImplRes.string.ai_speech_test_note))
    }
}

/**
 * 保存区浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechSaveSectionPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AiSpeechSaveSection(
                saving = false,
                outcome = null,
                hasPendingChanges = true,
                onSave = {},
            )
            AiSpeechSaveSection(
                saving = false,
                outcome = AiSpeechSaveOutcome.Saved(hasPendingChanges = false),
                hasPendingChanges = false,
                onSave = {},
            )
        }
    }
}

/**
 * 识别测试区浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechRecognitionTestSectionPreview() {
    AppTheme {
        MiuixPageLazyColumn {
            item {
                AiSpeechRecognitionTestSection(
                    state = AiRecognitionState.Listening(
                        provider = com.joker.defthand.feature.ai.api.datastore.AiAsrProvider.QWEN_REALTIME,
                        partial = "你好，这是一次识别测试",
                        level = 0.4f,
                    ),
                    testing = true,
                    resultText = "",
                    preflightFailure = null,
                    onStart = {},
                    onStop = {},
                    onCancel = {},
                )
            }
        }
    }
}
