package com.joker.defthand.feature.ai.impl.view

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.AiSpeechAccountVoicesPanel
import com.joker.defthand.feature.ai.impl.viewmodel.AiSpeechSettingsViewModelBase
import com.joker.defthand.core.state.AppBottomSheetState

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
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selected = AiSpeechModelCatalog.voiceFor(settings, settings.ttsProvider)
    AiSpeechAccountVoicesPanel(
        voices = voices,
        loading = loading,
        failure = failure,
        selectedVoiceId = selected,
        onRefresh = viewModel::refreshAccountVoices,
        onSelect = { voice ->
            viewModel.selectAccountVoice(voice)
            AppBottomSheetState.hide()
        },
        onDismiss = {
            viewModel.dismissAccountVoices()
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
    androidx.compose.runtime.LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        AppBottomSheetState.showContent(
            content = { AiSpeechAccountVoicesRoute(viewModel) },
            title = AppBottomSheetState.resolveString(AiImplRes.string.ai_speech_account_voices_title),
            onDismissRequest = {
                viewModel.dismissAccountVoices()
                AppBottomSheetState.hide()
            },
        )
    }
}
