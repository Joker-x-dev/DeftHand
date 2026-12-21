package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.preference.AppStatusSwitchingPreference
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.impl.runtime.voice.AiRecognitionState
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.viewmodel.AiSpeechSaveOutcome
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 语音表单的保存反馈，以一次性提示展示结果。
 * @param outcome 最近一次保存结果
 */
@Composable
internal fun AiSpeechSaveFeedback(outcome: AiSpeechSaveOutcome?) {
    val message = when (outcome) {
        AiSpeechSaveOutcome.Saved -> stringResource(AiImplRes.string.ai_speech_saved)
        is AiSpeechSaveOutcome.Failed -> stringResource(AiImplRes.string.ai_speech_save_failed, outcome.failure.message())
        null -> return
    }
    LaunchedEffect(outcome) {
        AppSnackbar.show(message)
    }
}

/**
 * 识别测试区。
 *
 * 使用当前页面草稿启动一次识别会话，不保存配置；测试进行中展示实时文本或异步转写阶段，
 * 结束后展示最近一次识别文本，失败时展示具体原因。
 *
 * @param state 识别测试运行状态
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
        AppFormGroup {
            if (active) {
                // 测试运行中保留停止和取消，避免保存期间无法结束录音。
                item {
                    AppStatusSwitchingPreference(
                        title = stringResource(AiImplRes.string.ai_speech_test_finish),
                        status = stringResource(AiImplRes.string.ai_speech_test_listening),
                        switching = true,
                        summary = summary,
                        onClick = onStop,
                    )
                }
                item {
                    AppBasicComponent(
                        title = stringResource(AiImplRes.string.ai_speech_test_cancel),
                        enabled = LocalSpeechForm.current.enabled,
                        onClick = onCancel,
                    )
                }
            } else {
                item {
                    AppBasicComponent(
                        title = stringResource(AiImplRes.string.ai_speech_test_recognition),
                        summary = summary,
                        summaryColor = if (failure != null) AppColors.error else null,
                        enabled = LocalSpeechForm.current.enabled,
                        onClick = onStart,
                    )
                }
            }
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
                        provider = AiAsrProvider.QWEN_REALTIME,
                        partial = "你好，这是一次识别测试",
                        level = 0.4f,
                    ),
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
