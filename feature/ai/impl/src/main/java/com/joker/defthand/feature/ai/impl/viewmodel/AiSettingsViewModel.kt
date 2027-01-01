package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.navigation.preserveContainerSource
import com.joker.defthand.feature.ai.impl.state.AiAgentDefaultsState
import com.joker.defthand.feature.ai.impl.state.AiFloatingBallState
import com.joker.defthand.feature.ai.impl.state.AiReplySuggestionSettingsState
import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.ai.impl.state.AiToolCatalogState
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.RecognitionMode
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.impl.model.AiSettingsCurrentModel
import com.joker.defthand.feature.ai.impl.runtime.local.AiLocalModelState
import com.joker.defthand.feature.ai.impl.runtime.local.LocalLlmEngine
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.core.permission.PermissionGate
import com.joker.defthand.core.permission.PermissionMode
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * AI 设置页 ViewModel。
 *
 * 识别模式中的综合与视觉依赖模型具备图片识别能力；模型不支持时强制为节点模式。
 *
 * @param settingsState AI 设置状态
 * @param localModelRepository 端侧模型仓库
 * @param providerConfigRepository 供应商配置仓库，提供当前云端模型
 * @param cloudModelStoreRepository 云端模型仓库
 * @param agentDefaultsState 新建配置默认值状态
 * @param replySuggestionSettingsState 推荐回复开关状态
 * @param localLlmEngine 端侧引擎，切换端侧模型后预热
 * @param floatingBallState 悬浮球开关与位置状态
 * @author Joker.X
 */
@HiltViewModel
internal class AiSettingsViewModel @Inject constructor(
    private val settingsState: AiSettingsState,
    private val localModelRepository: LocalModelRepository,
    private val providerConfigRepository: AiProviderConfigRepository,
    private val agentDefaultsState: AiAgentDefaultsState,
    private val replySuggestionSettingsState: AiReplySuggestionSettingsState,
    private val localLlmEngine: LocalLlmEngine,
    private val aiToolCatalogState: AiToolCatalogState,
    private val floatingBallState: AiFloatingBallState,
) : BaseViewModel() {

    /** AI 设置状态。 */
    val settings: StateFlow<AiSettingsUiState> = settingsState.uiState

    /** 已安装的端侧模型，供模型选择弹层使用。 */
    val localModels: StateFlow<List<LocalModel>> = localModelRepository.models

    /** 已启用的云端供应商配置，供模型选择弹层使用。 */
    val providerConfigs: StateFlow<List<AiProviderConfig>> = providerConfigRepository.configs
        .map { configs -> configs.filter { config -> config.enabled } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 当前选中的供应商配置标识。 */
    val selectedProviderConfigId: StateFlow<String> = providerConfigRepository.selectedConfigId

    /** 端侧模型统一深度思考开关；同时作为新建云端配置的默认值。 */
    val thinkingDefault: StateFlow<Boolean> = agentDefaultsState.thinkingEnabled

    /** 新建供应商配置的自动压缩默认值。 */
    val autoCompactionDefault: StateFlow<Boolean> = agentDefaultsState.autoCompactionEnabled

    /** 推荐回复开关，关闭后不再生成推荐也不展示入口。 */
    val replySuggestionEnabled: StateFlow<Boolean> = replySuggestionSettingsState.enabled

    /** 每次工具执行后是否保存操作截图。 */
    val recordScreenshots: StateFlow<Boolean> = agentDefaultsState.recordScreenshots

    /** 悬浮球开关，控制是否在任意界面显示悬浮球。 */
    val floatingBallEnabled: StateFlow<Boolean> = floatingBallState.enabled

    /** 精简工具模式；本地模型固定开启。 */
    val compactMode: StateFlow<Boolean> = combine(
        aiToolCatalogState.settings,
        settingsState.uiState,
    ) { settings, ai -> ai.useLocalModel || settings.compactMode }
        .stateIn(viewModelScope, SharingStarted.Eagerly, settingsState.uiState.value.useLocalModel || aiToolCatalogState.settings.value.compactMode)

    /** 本地模型下精简模式是否被强制开启。 */
    val compactModeForced: StateFlow<Boolean> = settingsState.uiState
        .map { state -> state.useLocalModel }
        .stateIn(viewModelScope, SharingStarted.Eagerly, settingsState.uiState.value.useLocalModel)

    init {
        // 设置页直接进入时也重读云端配置，避免首屏把云端模型误判为未配置。
        viewModelScope.launch { providerConfigRepository.reload() }
    }

    /** 当前选中的模型摘要，供设置页顶部展示与性能调节入口使用。 */
    val currentModel: StateFlow<AiSettingsCurrentModel> = combine(
        settingsState.uiState,
        localModelRepository.models,
        providerConfigRepository.config,
    ) { state, locals, config ->
        if (state.useLocalModel) {
            val model = locals.firstOrNull { item -> item.id == state.selectedLocalModelId }
            val context = model?.maxContextLength ?: 0
            AiSettingsCurrentModel(
                name = model?.displayName.orEmpty(),
                sourceLabel = localModelLabel(),
                detail = if (context > 0) {
                    AppRuntimeContext.application.getString(
                        AiRes.string.ai_settings_model_context,
                        context,
                    )
                } else {
                    ""
                },
                localModel = model,
            )
        } else {
            // 云端只展示模型名称：优先模型标识，缺失时回落到展示名。
            val name = config.model.takeIf { it.isNotBlank() }
                ?: config.modelDisplayName
            AiSettingsCurrentModel(
                name = name,
                sourceLabel = cloudModelLabel(),
                detail = "",
                localModel = null,
            )
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AiSettingsCurrentModel("", "", "", null),
    )

    /** 当前所选模型是否支持图片识别。 */
    val visionSupported: StateFlow<Boolean> = combine(
        settingsState.uiState,
        localModelRepository.models,
        providerConfigRepository.configs,
        providerConfigRepository.selectedConfigId,
    ) { state, models, providers, selectedProviderId ->
        if (state.useLocalModel) {
            models.firstOrNull { it.id == state.selectedLocalModelId }?.supportVision == true
        } else {
            providers.firstOrNull { it.configId == selectedProviderId }?.supportsVision == true
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /**
     * 端侧模型来源标签。
     *
     * @return 本地化标签
     * @author Joker.X
     */
    private fun localModelLabel(): String =
        AppRuntimeContext.application.getString(AiRes.string.ai_model_group_local)

    /**
     * 云端模型来源标签。
     *
     * @return 本地化标签
     * @author Joker.X
     */
    private fun cloudModelLabel(): String =
        AppRuntimeContext.application.getString(AiImplRes.string.ai_provider_tab)

    /**
     * 选择端侧模型并预热引擎。
     *
     * @param id 端侧模型标识
     * @author Joker.X
     */
    fun onSelectLocalModel(id: String) {
        settingsState.updateSelectedLocalModel(id)
        settingsState.updateUseLocalModel(true)
    }

    /**
     * 选择云端供应商配置。
     *
     * @param configId 供应商配置标识
     * @author Joker.X
     */
    fun onSelectProviderConfig(configId: String) {
        settingsState.updateUseLocalModel(false)
        // 切到云端后清除端侧初始化状态，避免云端运行显示「正在初始化模型」。
        AiLocalModelState.reset()
        viewModelScope.launch { providerConfigRepository.selectConfig(configId) }
    }

    /**
     * 更新识别模式。
     *
     * 不支持图片识别时只允许节点模式；不改动存储值，切换回支持图片的模型后原选择自动恢复。
     *
     * @param value 识别模式
     * @author Joker.X
     */
    fun onRecognitionModeChange(value: RecognitionMode) {
        if (value != RecognitionMode.NODE && !visionSupported.value) return
        settingsState.updateRecognitionMode(value)
    }

    /**
     * 更新端侧模型深度思考开关。
     *
     * 该值同时作为新建云端配置的默认值。
     *
     * @param value 是否启用思考
     * @author Joker.X
     */
    fun onThinkingDefaultChange(value: Boolean) {
        agentDefaultsState.updateThinkingEnabled(value)
    }

    /**
     * 更新新建配置的自动压缩默认值。
     *
     * @param value 默认是否启用自动压缩
     * @author Joker.X
     */
    fun onAutoCompactionDefaultChange(value: Boolean) {
        agentDefaultsState.updateAutoCompactionEnabled(value)
    }

    /**
     * 更新推荐回复开关。
     *
     * @param value 是否启用推荐回复
     * @author Joker.X
     */
    fun onReplySuggestionEnabledChange(value: Boolean) {
        replySuggestionSettingsState.updateEnabled(value)
    }

    /**
     * 更新操作截图开关。
     *
     * @param value 是否在每次工具执行后保存截图
     * @author Joker.X
     */
    fun onRecordScreenshotsChange(value: Boolean) {
        agentDefaultsState.updateRecordScreenshots(value)
    }

    /**
     * 切换精简工具模式。
     *
     * 本地模型固定开启，此入口只接受非强制状态下的切换。
     *
     * @param value 是否启用
     * @author Joker.X
     */
    fun onCompactModeChange(value: Boolean) {
        if (settingsState.uiState.value.useLocalModel) return
        aiToolCatalogState.setCompactMode(value)
    }

    /**
     * 更新任务结束后的完成校验开关。
     *
     * @param value 是否启用完成校验
     * @author Joker.X
     */
    fun onTaskVerifyEnabledChange(value: Boolean) {
        settingsState.updateTaskVerifyEnabled(value)
    }

    /**
     * 更新小窗打开开关。
     *
     * 开启前校验小窗所需能力：虚拟屏依赖高级权限，缺少时先弹出统一权限弹层，
     * 补齐后自动开启，用户放弃则保持关闭。
     *
     * @param value 是否启用小窗
     * @author Joker.X
     */
    fun onPipEnabledChange(value: Boolean) {
        if (!value) {
            settingsState.updatePipEnabled(false)
            return
        }
        PermissionGate.ensure(PermissionMode.PIP) { granted ->
            if (granted) settingsState.updatePipEnabled(true)
        }
    }

    /**
     * 更新「允许在小窗内操作」开关。
     *
     * @param value 是否允许在小窗内操作
     * @author Joker.X
     */
    fun onPipOperableChange(value: Boolean) {
        if (!value) {
            settingsState.updatePipOperable(false)
            return
        }
        PermissionGate.ensure(PermissionMode.PIP) { granted ->
            if (granted) settingsState.updatePipOperable(true)
        }
    }

    /**
     * 进入灵动岛设置。
     *
     * 灵动岛预览由无障碍覆盖层承载，无障碍未连接时悬浮窗不会出现，
     * 因此先校验无障碍能力：缺失时弹出统一权限弹层，补齐后自动进入设置页。
     *
     * @author Joker.X
     */
    fun onIslandSettingsClick() {
        val openIsland = preserveContainerSource<Boolean> { granted ->
            if (granted) AiNavigator.toIsland()
        }
        PermissionGate.ensure(PermissionMode.AI_ISLAND) { granted -> openIsland(granted) }
    }

    /**
     * 更新悬浮球开关。
     *
     * @param value 是否启用悬浮球
     */
    fun onFloatingBallEnabledChange(value: Boolean) {
        if (!value) {
            floatingBallState.updateEnabled(false)
            return
        }
        PermissionGate.ensure(PermissionMode.ACCESSIBILITY_OVERLAY) { granted ->
            if (granted) floatingBallState.updateEnabled(true)
        }
    }
}
