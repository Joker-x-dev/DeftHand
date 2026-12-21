package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.preference.AppStatusSwitchingPreference
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechErrorCode
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.tts.AiTtsPreviewState
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 语音试听分区。
 *
 * 示例文本可编辑，上限由输入卡片的字数统计表达并在输入时截断；播放使用当前服务商、地域、密钥与音色。
 * 未配置密钥时按钮下方直接显示缺少的凭据，而不是静默失败。区块标题由页面提供。
 *
 * @param previewState 试听状态
 * @param previewFailure 试听失败
 * @param onPreview 开始试听回调
 * @param onStopPreview 停止试听回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechPreviewSection(
    previewState: AiTtsPreviewState,
    previewFailure: AiSpeechFailure?,
    onPreview: (String) -> Unit,
    onStopPreview: () -> Unit,
) {
    val defaultText = stringResource(AiImplRes.string.ai_speech_preview_default_text)
    // 示例文本只在页面内使用，旋转后保留编辑内容。
    var text by rememberSaveable { mutableStateOf(defaultText) }
    val active = previewState != AiTtsPreviewState.IDLE
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
        AppInputView(
            value = text,
            enabled = LocalSpeechForm.current.enabled,
            onValueChange = { value -> text = value },
            title = stringResource(AiImplRes.string.ai_speech_preview_text),
            singleLine = false,
            showCount = true,
            maxCount = PREVIEW_TEXT_LIMIT,
        )
        AppCard {
            if (previewState == AiTtsPreviewState.LOADING) {
                AppStatusSwitchingPreference(
                    title = stringResource(AiImplRes.string.ai_speech_preview_play),
                    status = stringResource(AiImplRes.string.ai_speech_preview_loading),
                    switching = true,
                    onClick = onStopPreview,
                )
            } else {
                AppBasicComponent(
                    title = stringResource(
                        if (active) {
                            AiImplRes.string.ai_speech_preview_stop
                        } else {
                            AiImplRes.string.ai_speech_preview_play
                        },
                    ),
                    summary = previewFailure?.message(),
                    enabled = active || (LocalSpeechForm.current.enabled && text.isNotBlank()),
                    onClick = {
                        if (active) {
                            onStopPreview()
                        } else {
                            onPreview(text)
                        }
                    },
                )
            }
        }
    }
}

/** 示例文本长度上限。 */
private const val PREVIEW_TEXT_LIMIT = 500

/**
 * 试听区空闲态浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechPreviewSectionPreview() {
    AppTheme {
        MiuixPageLazyColumn {
            item {
                SectionHeading(
                    titleResId = AiImplRes.string.ai_speech_section_synthesis_preview,
                    topSpacing = 0.dp,
                )
            }
            item {
                AiSpeechPreviewSection(
                    previewState = AiTtsPreviewState.IDLE,
                    previewFailure = null,
                    onPreview = {},
                    onStopPreview = {},
                )
            }
        }
    }
}

/**
 * 试听区失败态浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechPreviewSectionFailurePreview() {
    AppTheme {
        MiuixPageLazyColumn {
            item {
                SectionHeading(
                    titleResId = AiImplRes.string.ai_speech_section_synthesis_preview,
                    topSpacing = 0.dp,
                )
            }
            item {
                AiSpeechPreviewSection(
                    previewState = AiTtsPreviewState.PLAYING,
                    previewFailure = PreviewSpeechFailure,
                    onPreview = {},
                    onStopPreview = {},
                )
            }
        }
    }
}

/** 试听失败预览数据。 */
private val PreviewSpeechFailure = AiSpeechFailure(code = AiSpeechErrorCode.NETWORK)
