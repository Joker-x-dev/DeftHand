package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.impl.component.AiSpeechAccountVoicesPanel
import com.joker.defthand.feature.ai.impl.viewmodel.AiSpeechSettingsViewModelBase
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 账号可用音色底部弹层内容。
 *
 * 收集 ViewModel 中的音色列表、加载状态、失败原因与当前草稿音色，渲染搜索分类面板；
 * 选中音色后写回当前草稿并关闭弹层。
 *
 * @param viewModel 语音设置页 ViewModel
 * @author Joker.X
 */
@Composable
internal fun AiSpeechAccountVoicesRoute(viewModel: AiSpeechSettingsViewModelBase) {
    // 账号可用音色列表。
    val voices by viewModel.accountVoices.collectAsStateWithLifecycle()
    // 是否正在拉取。
    val loading by viewModel.accountVoicesLoading.collectAsStateWithLifecycle()
    // 拉取失败原因。
    val failure by viewModel.accountVoicesFailure.collectAsStateWithLifecycle()
    // 当前草稿设置，用于高亮已选音色。
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val settings = draft.settings
    val selected = AiSpeechModelCatalog.voiceFor(settings, settings.ttsProvider)
    AiSpeechAccountVoicesPanel(
        voices = voices,
        loading = loading,
        failure = failure,
        selectedVoiceId = selected,
        onSelect = { voice ->
            viewModel.selectAccountVoice(voice)
            AppBottomSheetState.hide()
        },
    )
}

/**
 * 展示账号可用音色弹层。
 *
 * 调用方在页面可见且 [visible] 为 true 时触发；关闭时同步释放 ViewModel 中的进行中任务。
 *
 * @param viewModel 语音设置页 ViewModel
 * @param visible 是否展示
 * @author Joker.X
 */
@Composable
internal fun AiSpeechAccountVoicesSheetHost(
    viewModel: AiSpeechSettingsViewModelBase,
    visible: Boolean,
) {
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        val close = {
            viewModel.dismissAccountVoices()
            AppBottomSheetState.hide()
        }
        AppBottomSheetState.showContent(
            content = { AiSpeechAccountVoicesRoute(viewModel) },
            title = AppBottomSheetState.resolveString(AiImplRes.string.ai_speech_account_voices_title),
            onDismissRequest = close,
            options = AppSheetOptions(
                insideMargin = DpSize.Zero,
                outsideMargin = DpSize.Zero,
                startAction = {
                    AppIconButton(
                        painter = painterResource(CoreRes.drawable.ic_tabler_x),
                        contentDescription = stringResource(AiImplRes.string.ai_speech_action_close),
                        modifier = Modifier.padding(start = SpaceHorizontalMedium),
                        onClick = close,
                    )
                },
                endAction = {
                    // 刷新期间禁止重复拉取，失败后同一入口支持重试。
                    val loading by viewModel.accountVoicesLoading.collectAsStateWithLifecycle()
                    // 失败时向辅助服务提供重试说明。
                    val failure by viewModel.accountVoicesFailure.collectAsStateWithLifecycle()
                    AppIconButton(
                        painter = painterResource(AiImplRes.drawable.ic_tabler_refresh),
                        contentDescription = stringResource(
                            if (failure == null) AiImplRes.string.ai_speech_account_voices_refresh
                            else AiImplRes.string.ai_speech_account_voices_retry,
                        ),
                        modifier = Modifier.padding(end = SpaceHorizontalMedium),
                        enabled = !loading,
                        onClick = viewModel::refreshAccountVoices,
                    )
                },
            ),
        )
    }
}
