package com.joker.defthand.feature.ai.impl.preview

import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.RecognitionMode
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.impl.contract.AiSettingsContract
import com.joker.defthand.feature.ai.impl.model.AiSettingsCurrentModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 预览用 AI 设置页契约。
 *
 * 以静态开关状态渲染五个设置分组，动作全部为空实现，不触发持久化或权限弹层。
 *
 * @param settings AI 设置状态
 * @param visionSupported 当前模型是否支持图片识别
 * @param thinkingDefault 深度思考默认值
 * @param autoCompactionDefault 自动压缩默认值
 * @param replySuggestionEnabled 推荐回复开关
 * @param recordScreenshots 操作截图开关
 * @param floatingBallEnabled 悬浮球开关
 * @author Joker.X
 */
internal class AiSettingsPreviewContract(
    settings: AiSettingsUiState = AiSettingsUiState(),
    currentModel: AiSettingsCurrentModel = AiSettingsCurrentModel(
        name = "Gemma-4-E2B-it",
        sourceLabel = "本地模型",
        detail = "上下文 32000",
        localModel = null,
    ),
    visionSupported: Boolean = true,
    localModels: List<LocalModel> = emptyList(),
    providerConfigs: List<AiProviderConfig> = emptyList(),
    selectedProviderConfigId: String = "",
    thinkingDefault: Boolean = true,
    autoCompactionDefault: Boolean = false,
    replySuggestionEnabled: Boolean = true,
    recordScreenshots: Boolean = true,
    floatingBallEnabled: Boolean = false,
) : AiSettingsContract {

    /** AI 设置状态。 */
    override val settings: StateFlow<AiSettingsUiState> = MutableStateFlow(settings).asStateFlow()

    /** 当前选中的模型摘要。 */
    override val currentModel: StateFlow<AiSettingsCurrentModel> =
        MutableStateFlow(currentModel).asStateFlow()

    /** 已安装的端侧模型。 */
    override val localModels: StateFlow<List<LocalModel>> =
        MutableStateFlow(localModels).asStateFlow()

    /** 已启用的云端供应商配置。 */
    override val providerConfigs: StateFlow<List<AiProviderConfig>> =
        MutableStateFlow(providerConfigs).asStateFlow()

    /** 当前选中的供应商配置标识。 */
    override val selectedProviderConfigId: StateFlow<String> =
        MutableStateFlow(selectedProviderConfigId).asStateFlow()

    /** 当前模型是否支持图片识别。 */
    override val visionSupported: StateFlow<Boolean> = MutableStateFlow(visionSupported).asStateFlow()

    /** 深度思考默认值。 */
    override val thinkingDefault: StateFlow<Boolean> = MutableStateFlow(thinkingDefault).asStateFlow()

    /** 自动压缩默认值。 */
    override val autoCompactionDefault: StateFlow<Boolean> =
        MutableStateFlow(autoCompactionDefault).asStateFlow()

    /** 推荐回复开关。 */
    override val replySuggestionEnabled: StateFlow<Boolean> =
        MutableStateFlow(replySuggestionEnabled).asStateFlow()

    /** 操作截图开关。 */
    override val recordScreenshots: StateFlow<Boolean> =
        MutableStateFlow(recordScreenshots).asStateFlow()

    /** 悬浮球开关。 */
    override val floatingBallEnabled: StateFlow<Boolean> =
        MutableStateFlow(floatingBallEnabled).asStateFlow()

    /** 精简工具模式开关。 */
    override val compactMode: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    /** 本地模型强制精简模式。 */
    override val compactModeForced: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    /** 预览不切换端侧模型。 */
    override fun onSelectLocalModel(id: String) = Unit

    /** 预览不切换云端供应商。 */
    override fun onSelectProviderConfig(configId: String) = Unit

    /** 预览不更新识别模式。 */
    override fun onRecognitionModeChange(value: RecognitionMode) = Unit

    /** 预览不更新推荐回复开关。 */
    override fun onReplySuggestionEnabledChange(value: Boolean) = Unit

    /** 预览不更新完成校验开关。 */
    override fun onTaskVerifyEnabledChange(value: Boolean) = Unit

    /** 预览不更新深度思考默认值。 */
    override fun onThinkingDefaultChange(value: Boolean) = Unit

    /** 预览不更新自动压缩默认值。 */
    override fun onAutoCompactionDefaultChange(value: Boolean) = Unit

    /** 预览不切换精简工具模式。 */
    override fun onCompactModeChange(value: Boolean) = Unit

    /** 预览不更新操作截图开关。 */
    override fun onRecordScreenshotsChange(value: Boolean) = Unit

    /** 预览不更新小窗开关。 */
    override fun onPipEnabledChange(value: Boolean) = Unit

    /** 预览不更新小窗内操作开关。 */
    override fun onPipOperableChange(value: Boolean) = Unit

    /** 预览不更新悬浮球开关。 */
    override fun onFloatingBallEnabledChange(value: Boolean) = Unit

    /** 预览不进入灵动岛设置。 */
    override fun onIslandSettingsClick() = Unit
}
