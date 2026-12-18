package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.model.subagent.SubagentSettings
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentModelCatalog
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentModelOption
import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.ai.impl.state.SubagentSettingsState
import com.joker.defthand.feature.ai.impl.state.SubagentSettingsUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import kotlinx.coroutines.launch

/**
 * 子智能体设置页 ViewModel。
 *
 * 读取持久化设置与启用的模型列表，把开关、模型、思考强度、并发与步数选择写回设置状态；
 * 模型列表随供应商与端侧模型变化实时刷新，已删除或禁用的已选模型回落到跟随主模型。
 *
 * @param settingsState 子智能体设置状态
 * @param aiSettingsState AI 运行参数状态，用于读取主模型与端侧模式
 * @param modelCatalog 子智能体模型目录
 */
@HiltViewModel
internal class SubagentSettingsViewModel @Inject constructor(
    private val settingsState: SubagentSettingsState,
    aiSettingsState: AiSettingsState,
    modelCatalog: SubagentModelCatalog,
) : BaseViewModel() {

    /** 页面阶段。 */
    private val _uiState = MutableStateFlow<SubagentSettingsUiState>(SubagentSettingsUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<SubagentSettingsUiState> = _uiState.asStateFlow()

    /** 设置本体。 */
    val settings: StateFlow<SubagentSettings> = settingsState.settings

    /** 本地模型分组的本地化名称。 */
    private val localGroupLabel = runCatching {
        AppRuntimeContext.application.getString(AiImplRes.string.ai_subagent_settings_local_group)
    }.getOrDefault("本地模型")

    /** 可选独立模型，随已保存配置与端侧模型变化刷新。 */
    val modelOptions: StateFlow<List<SubagentModelOption>> = combine(
        settingsState.settings,
        aiSettingsState.uiState,
    ) { _, _ ->
        modelCatalog.options(localGroupLabel)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, modelCatalog.options(localGroupLabel))

    /** 主对话当前模型展示名，无法解析时为 null。 */
    val primaryModelName: StateFlow<String?> = aiSettingsState.uiState
        .map { ui -> modelCatalog.primaryModelName(ui) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 当前生效模型的思考强度选项，首项 null 表示跟随模型默认。 */
    val reasoningOptions: StateFlow<List<ReasoningEffort?>> = combine(
        settingsState.settings,
        aiSettingsState.uiState,
    ) { current, ui ->
        listOf<ReasoningEffort?>(null) + modelCatalog.reasoningEfforts(ui, current.modelId)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, listOf(null))

    init {
        reload()
    }

    /** 重新读取持久化设置，用于加载失败后的重试。 */
    fun onRetry() {
        viewModelScope.launch {
            _uiState.value = SubagentSettingsUiState.Loading
            val result = settingsState.reload()
            _uiState.value = if (result.isSuccess) {
                SubagentSettingsUiState.Success
            } else {
                SubagentSettingsUiState.Error
            }
        }
    }

    /**
     * 更新启用开关。
     *
     * @param enabled 是否启用
     */
    fun onEnabledChange(enabled: Boolean) {
        settingsState.update { settings -> settings.copy(enabled = enabled) }
    }

    /**
     * 选择独立模型或跟随主模型。
     *
     * 模型变化后保留目标模型仍支持的思考强度，不支持的选择回落为跟随模型默认。
     *
     * @param modelId 模型标识，空字符串表示跟随主模型
     */
    fun onModelSelected(modelId: String) {
        val targetId = modelId.trim().takeIf { it.isNotEmpty() }
        val current = settingsState.settings.value
        val currentEffort = current.resolvedReasoningEffort
        val compatible = currentEffort != null && !targetId.isNullOrBlank() &&
            (targetId in supportedEffortModelIds(currentEffort))
        settingsState.update { settings ->
            settings.copy(
                modelId = targetId,
                reasoningEffort = if (compatible) currentEffort?.wireValue else null,
            )
        }
    }

    /**
     * 选择思考强度。
     *
     * @param effort 思考强度，null 表示跟随模型默认
     */
    fun onReasoningSelected(effort: ReasoningEffort?) {
        settingsState.update { settings -> settings.copy(reasoningEffort = effort?.wireValue) }
    }

    /**
     * 选择最大并行数量。
     *
     * @param count 并行上限
     */
    fun onMaxConcurrentSelected(count: Int) {
        settingsState.update { settings -> settings.copy(maxConcurrent = count) }
    }

    /**
     * 选择单次步数上限。
     *
     * @param steps 步数上限
     */
    fun onMaxStepsSelected(steps: Int) {
        settingsState.update { settings -> settings.copy(maxSteps = steps) }
    }

    /**
     * 查询支持指定思考强度的可选模型集合。
     *
     * @param effort 思考强度
     * @return 模型标识集合
     */
    private fun supportedEffortModelIds(effort: ReasoningEffort): Set<String> = modelOptions.value
        .filter { option -> effort in option.reasoningEfforts }
        .mapTo(mutableSetOf()) { option -> option.id }

    /** 读取持久化设置并进入对应页面阶段。 */
    private fun reload() {
        viewModelScope.launch {
            _uiState.value = SubagentSettingsUiState.Loading
            val result = settingsState.awaitLoaded()
            _uiState.value = if (result.isSuccess) {
                SubagentSettingsUiState.Success
            } else {
                SubagentSettingsUiState.Error
            }
        }
    }
}
