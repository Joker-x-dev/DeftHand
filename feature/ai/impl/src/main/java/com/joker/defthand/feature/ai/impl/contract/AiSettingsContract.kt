package com.joker.defthand.feature.ai.impl.contract

import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.RecognitionMode
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.impl.model.AiSettingsCurrentModel
import kotlinx.coroutines.flow.StateFlow

/**
 * AI 设置页契约。
 *
 * 只声明设置页读取的开关、识别模式与默认值，以及设置动作入口；
 * 由 [AiSettingsContractAdapter] 从设置 ViewModel 转发。
 */
internal interface AiSettingsContract {

    /** AI 设置状态，承载识别模式、完成校验与小窗开关。 */
    val settings: StateFlow<AiSettingsUiState>

    /** 当前选中的模型摘要。 */
    val currentModel: StateFlow<AiSettingsCurrentModel>

    /** 已安装的端侧模型。 */
    val localModels: StateFlow<List<LocalModel>>

    /** 已启用的云端供应商配置。 */
    val providerConfigs: StateFlow<List<AiProviderConfig>>

    /** 当前选中的供应商配置标识。 */
    val selectedProviderConfigId: StateFlow<String>

    /** 当前所选模型是否支持图片识别。 */
    val visionSupported: StateFlow<Boolean>

    /** 端侧模型统一深度思考开关；同时作为新建云端配置的默认值。 */
    val thinkingDefault: StateFlow<Boolean>

    /** 新建供应商配置的自动压缩默认值。 */
    val autoCompactionDefault: StateFlow<Boolean>

    /** 推荐回复开关。 */
    val replySuggestionEnabled: StateFlow<Boolean>

    /** 每次工具执行后是否保存操作截图。 */
    val recordScreenshots: StateFlow<Boolean>

    /** 是否启用悬浮球。 */
    val floatingBallEnabled: StateFlow<Boolean>

    /** 是否启用精简工具模式。 */
    val compactMode: StateFlow<Boolean>

    /** 本地模型下精简模式是否被强制开启。 */
    val compactModeForced: StateFlow<Boolean>

    /**
     * 选择端侧模型并预热引擎。
     *
     * @param id 端侧模型标识
     */
    fun onSelectLocalModel(id: String)

    /**
     * 选择云端供应商配置。
     *
     * @param configId 供应商配置标识
     */
    fun onSelectProviderConfig(configId: String)

    /**
     * 更新识别模式。
     *
     * @param value 识别模式
     */
    fun onRecognitionModeChange(value: RecognitionMode)

    /**
     * 更新推荐回复开关。
     *
     * @param value 是否启用推荐回复
     */
    fun onReplySuggestionEnabledChange(value: Boolean)

    /**
     * 更新任务结束后的完成校验开关。
     *
     * @param value 是否启用完成校验
     */
    fun onTaskVerifyEnabledChange(value: Boolean)

    /**
     * 切换精简工具模式。
     *
     * @param value 是否启用
     */
    fun onCompactModeChange(value: Boolean)

    /**
     * 更新端侧模型深度思考开关。
     *
     * @param value 是否启用思考
     */
    fun onThinkingDefaultChange(value: Boolean)

    /**
     * 更新新建配置的自动压缩默认值。
     *
     * @param value 默认是否启用自动压缩
     */
    fun onAutoCompactionDefaultChange(value: Boolean)

    /**
     * 更新操作截图开关。
     *
     * @param value 是否在每次工具执行后保存截图
     */
    fun onRecordScreenshotsChange(value: Boolean)

    /**
     * 更新小窗打开开关。
     *
     * @param value 是否启用小窗
     */
    fun onPipEnabledChange(value: Boolean)

    /**
     * 更新「允许在小窗内操作」开关。
     *
     * @param value 是否允许在小窗内操作
     */
    fun onPipOperableChange(value: Boolean)

    /**
     * 更新悬浮球开关。
     *
     * @param value 是否启用悬浮球
     */
    fun onFloatingBallEnabledChange(value: Boolean)

    /** 进入灵动岛设置。 */
    fun onIslandSettingsClick()
}
