package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.ai.api.datastore.AiConversationTitleSettings
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.impl.state.AiConversationTitleSettingsState
import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.state.AiConversationTitleUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.joker.defthand.feature.ai.impl.model.AiConversationTitleModelOption
import com.joker.defthand.feature.ai.impl.component.providerName


/**
 * 会话标题设置页 ViewModel。
 *
 * 页面阶段由 [uiState] 承载；标题设置、可选模型与思考强度都是独立状态流。模型列表由已启用供应商
 * 配置派生，首项固定跟随当前对话模型；切换模型后保留仍可用的思考强度，否则回到自动。
 *
 * @param titleSettingsState 标题设置状态
 * @param providerConfigRepository 供应商配置仓库
 * @param localModelRepository 端侧模型仓库
 * @param settingsState AI 设置状态，提供当前选中的模型来源
 * @author Joker.X
 */
@HiltViewModel
internal class AiConversationTitleSettingsViewModel @Inject constructor(
    private val titleSettingsState: AiConversationTitleSettingsState,
    providerConfigRepository: AiProviderConfigRepository,
    localModelRepository: LocalModelRepository,
    settingsState: AiSettingsState,
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<AiConversationTitleUiState>(AiConversationTitleUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<AiConversationTitleUiState> = _uiState.asStateFlow()

    /** 当前标题设置。 */
    val settings = titleSettingsState.settings

    /** 跟随当前对话模型的可选项。 */
    private val followOption: StateFlow<AiConversationTitleModelOption> = combine(
        providerConfigRepository.config,
        providerConfigRepository.configs,
        settingsState.uiState,
        localModelRepository.models,
    ) { current, configs, settings, models ->
        if (settings.useLocalModel) {
            // 当前对话在端侧：标签显示实际使用的端侧模型，而不是上次选中的云端配置。
            val local = models.firstOrNull { model -> model.id == settings.selectedLocalModelId }
            AiConversationTitleModelOption(
                configId = "",
                providerName = localModelLabel(),
                modelName = local?.displayName ?: current.model,
                reasoningEfforts = emptyList(),
            )
        } else {
            val selected = configs.firstOrNull { config -> config.configId == current.configId }
                ?: current
            selected.toTitleOption(follow = true)
        }
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = providerConfigRepository.config.value.toTitleOption(follow = true),
        )

    /** 已安装的端侧模型选项，无可用模型时为 null。 */
    private val localOption: StateFlow<AiConversationTitleModelOption?> = combine(
        localModelRepository.models,
        settingsState.uiState,
    ) { models, settings ->
        val model = models.firstOrNull { item -> item.id == settings.selectedLocalModelId }
            ?: models.firstOrNull()
            ?: return@combine null
        AiConversationTitleModelOption(
            configId = AiConversationTitleSettings.LOCAL_CONFIG_ID,
            providerName = localModelLabel(),
            modelName = model.displayName,
            reasoningEfforts = emptyList(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = null,
    )

    /** 已保存且启用的供应商模型选项。 */
    private val savedOptions: StateFlow<List<AiConversationTitleModelOption>> =
        providerConfigRepository.configs
            .let { configsFlow ->
                combine(configsFlow, providerConfigRepository.selectedConfigId) { configs, _ ->
                    configs.filter { config -> config.enabled }
                        .map { config -> config.toTitleOption(follow = false) }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = providerConfigRepository.configs.value
                    .filter { config -> config.enabled }
                    .map { config -> config.toTitleOption(follow = false) },
            )

    /** 模型下拉选项，首项为跟随当前模型。 */
    val modelOptions: StateFlow<List<AiConversationTitleModelOption>> = combine(
        followOption,
        savedOptions,
        localOption,
    ) { follow, saved, local ->
        listOf(follow) + saved + listOfNotNull(local)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = listOf(followOption.value) + savedOptions.value + listOfNotNull(localOption.value),
    )

    /** 当前选中的模型下标；配置已删除或停用时回落到跟随当前模型。 */
    val selectedModelIndex: StateFlow<Int> = combine(
        settings,
        modelOptions,
    ) { current, options ->
        options.indexOfFirst { option -> option.configId == current.providerConfigId }
            .takeIf { index -> index >= 0 }
            ?: 0
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    /** 当前模型可选的思考强度，null 表示自动最低强度。 */
    val reasoningOptions: StateFlow<List<ReasoningEffort?>> = combine(
        settings,
        modelOptions,
    ) { current, options ->
        val target = options.firstOrNull { option ->
            option.configId == current.providerConfigId
        } ?: options.firstOrNull()
        listOf(null) + target?.reasoningEfforts.orEmpty()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, listOf(null))

    /** 当前选中的思考强度下标。 */
    val selectedReasoningIndex: StateFlow<Int> = combine(
        settings,
        reasoningOptions,
    ) { current, options ->
        options.indexOf(current.resolvedReasoningEffort).takeIf { index -> index >= 0 } ?: 0
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    init {
        loadSettings()
    }

    /** 重新读取持久化设置，用于读取失败后的重试。 */
    fun onRetry() = loadSettings()

    /**
     * 更新自动生成开关。
     *
     * @param enabled 是否启用
     * @author Joker.X
     */
    fun onEnabledChange(enabled: Boolean) {
        titleSettingsState.update { settings -> settings.copy(enabled = enabled) }
    }

    /**
     * 更新标题生成使用的模型。
     *
     * @param index 模型下标
     * @author Joker.X
     */
    fun onModelSelected(index: Int) {
        val option = modelOptions.value.getOrNull(index) ?: return
        val current = settings.value
        val keepEffort = current.resolvedReasoningEffort?.let { effort ->
            effort in option.reasoningEfforts
        } == true
        titleSettingsState.update { settings ->
            settings.copy(
                providerConfigId = option.configId,
                reasoningEffort = if (keepEffort) settings.reasoningEffort else null,
            )
        }
    }

    /**
     * 更新标题生成的思考强度。
     *
     * @param index 思考强度下标
     * @author Joker.X
     */
    fun onReasoningSelected(index: Int) {
        val effort = reasoningOptions.value.getOrNull(index)
        titleSettingsState.update { settings -> settings.copy(reasoningEffort = effort?.wireValue) }
    }

    /**
     * 端侧模型在模型下拉中的供应商标签。
     *
     * @return 本地化标签
     * @author Joker.X
     */
    private fun localModelLabel(): String =
        AppRuntimeContext.application.getString(AiRes.string.ai_model_group_local)

    /** 读取持久化设置并进入对应页面阶段。 */
    private fun loadSettings() {
        viewModelScope.launch {
            _uiState.value = AiConversationTitleUiState.Loading
            runCatching { titleSettingsState.awaitLoaded() }
                .onSuccess { _uiState.value = AiConversationTitleUiState.Success }
                .onFailure { _uiState.value = AiConversationTitleUiState.Error }
        }
    }
}

/**
 * 供应商配置转换为标题模型选项。
 *
 * @param follow 是否表示跟随当前模型
 * @return 标题模型选项
 * @author Joker.X
 */
private fun AiProviderConfig.toTitleOption(follow: Boolean): AiConversationTitleModelOption =
    AiConversationTitleModelOption(
        configId = if (follow) "" else configId,
        providerName = providerName,
        modelName = model,
        reasoningEfforts = reasoningCapabilities?.selectableEfforts.orEmpty(),
    )
