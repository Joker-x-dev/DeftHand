package com.joker.defthand.feature.ai.impl.contract

import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.RecognitionMode
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.impl.model.AiSettingsCurrentModel
import com.joker.defthand.feature.ai.impl.viewmodel.AiSettingsViewModel
import kotlinx.coroutines.flow.StateFlow

/**
 * AI 设置页契约适配器。
 *
 * 把 [AiSettingsViewModel] 的公开状态与事件原样转发给 [AiSettingsContract]，不承载业务判断。
 *
 * @param viewModel 设置页 ViewModel
 */
internal class AiSettingsContractAdapter(
    private val viewModel: AiSettingsViewModel,
) : AiSettingsContract {

    /** AI 设置状态。 */
    override val settings: StateFlow<AiSettingsUiState> = viewModel.settings

    /** 当前选中的模型摘要。 */
    override val currentModel: StateFlow<AiSettingsCurrentModel> = viewModel.currentModel

    /** 已安装的端侧模型。 */
    override val localModels: StateFlow<List<LocalModel>> = viewModel.localModels

    /** 已启用的云端供应商配置。 */
    override val providerConfigs: StateFlow<List<AiProviderConfig>> = viewModel.providerConfigs

    /** 当前选中的供应商配置标识。 */
    override val selectedProviderConfigId: StateFlow<String> = viewModel.selectedProviderConfigId

    /** 当前所选模型是否支持图片识别。 */
    override val visionSupported: StateFlow<Boolean> = viewModel.visionSupported

    /** 端侧模型统一深度思考开关；同时作为新建云端配置的默认值。 */
    override val thinkingDefault: StateFlow<Boolean> = viewModel.thinkingDefault

    /** 新建供应商配置的自动压缩默认值。 */
    override val autoCompactionDefault: StateFlow<Boolean> = viewModel.autoCompactionDefault

    /** 推荐回复开关。 */
    override val replySuggestionEnabled: StateFlow<Boolean> = viewModel.replySuggestionEnabled

    /** 每次工具执行后是否保存操作截图。 */
    override val recordScreenshots: StateFlow<Boolean> = viewModel.recordScreenshots

    /** 是否启用悬浮球。 */
    override val floatingBallEnabled: StateFlow<Boolean> = viewModel.floatingBallEnabled

    /** 是否启用精简工具模式。 */
    override val compactMode: StateFlow<Boolean> = viewModel.compactMode

    /** 本地模型下精简模式是否被强制开启。 */
    override val compactModeForced: StateFlow<Boolean> = viewModel.compactModeForced

    /** 选择端侧模型。 */
    override fun onSelectLocalModel(id: String) = viewModel.onSelectLocalModel(id)

    /** 选择云端供应商配置。 */
    override fun onSelectProviderConfig(configId: String) = viewModel.onSelectProviderConfig(configId)

    /** 更新识别模式。 */
    override fun onRecognitionModeChange(value: RecognitionMode) =
        viewModel.onRecognitionModeChange(value)

    /** 更新推荐回复开关。 */
    override fun onReplySuggestionEnabledChange(value: Boolean) =
        viewModel.onReplySuggestionEnabledChange(value)

    /** 更新任务完成校验开关。 */
    override fun onTaskVerifyEnabledChange(value: Boolean) =
        viewModel.onTaskVerifyEnabledChange(value)

    /** 更新深度思考默认值。 */
    override fun onThinkingDefaultChange(value: Boolean) = viewModel.onThinkingDefaultChange(value)

    /** 切换精简工具模式。 */
    override fun onCompactModeChange(value: Boolean) = viewModel.onCompactModeChange(value)

    /** 更新自动压缩默认值。 */
    override fun onAutoCompactionDefaultChange(value: Boolean) =
        viewModel.onAutoCompactionDefaultChange(value)

    /** 更新操作截图开关。 */
    override fun onRecordScreenshotsChange(value: Boolean) =
        viewModel.onRecordScreenshotsChange(value)

    /** 更新小窗开关。 */
    override fun onPipEnabledChange(value: Boolean) = viewModel.onPipEnabledChange(value)

    /** 更新小窗内操作开关。 */
    override fun onPipOperableChange(value: Boolean) = viewModel.onPipOperableChange(value)

    /** 更新悬浮球开关。 */
    override fun onFloatingBallEnabledChange(value: Boolean) =
        viewModel.onFloatingBallEnabledChange(value)

    /** 进入灵动岛设置。 */
    override fun onIslandSettingsClick() = viewModel.onIslandSettingsClick()
}
