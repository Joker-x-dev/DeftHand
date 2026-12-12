package com.joker.defthand.feature.ai.impl.coordinator

import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.impl.runtime.local.AiLocalModelState
import com.joker.defthand.feature.ai.impl.runtime.local.LocalLlmEngine
import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.ai.impl.state.AiToolCatalogState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * AI 模型与配置协调器。
 *
 * 暴露设置项、端侧模型列表、云模型供应商配置与当前选中项；切换端侧模型后预热引擎，
 * 切换供应商配置时退出端侧模型模式，保证输入栏标签与实际请求使用同一个模型来源。
 *
 * @param scope 视图模型协程作用域
 * @param settingsState AI 设置状态
 * @param localModelRepository 端侧模型仓库
 * @param localLlmEngine 端侧模型引擎
 * @param providerConfigRepository 供应商配置仓库
 * @author Joker.X
 */
internal class AiModelConfigCoordinator(
    private val scope: CoroutineScope,
    private val settingsState: AiSettingsState,
    private val localModelRepository: LocalModelRepository,
    private val localLlmEngine: LocalLlmEngine,
    private val providerConfigRepository: AiProviderConfigRepository,
    private val aiToolCatalogState: AiToolCatalogState,
) {

    /** 云模型配置与执行策略。 */
    val settings: StateFlow<AiSettingsUiState> = settingsState.uiState

    /** 当前所选端侧模型的展示名，未选择或不存在时为 null。 */
    val localModelName: StateFlow<String?> = combine(
        settingsState.uiState,
        localModelRepository.models,
    ) { settings, models ->
        models.firstOrNull { it.id == settings.selectedLocalModelId }?.displayName
    }.stateIn(scope, SharingStarted.Eagerly, null)

    /** 已下载到本地的端侧模型，供首页模型选择弹窗展示。 */
    val installedLocalModels: StateFlow<List<LocalModel>> = localModelRepository.models

    /** 已启用的供应商配置，输入栏模型菜单只展示可被选中的配置。 */
    val providerConfigs: StateFlow<List<AiProviderConfig>> = providerConfigRepository.configs
        .map { configs -> configs.filter { config -> config.enabled } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** 当前选中的供应商配置标识。 */
    val selectedProviderConfigId: StateFlow<String> = providerConfigRepository.selectedConfigId

    /**
     * 选择端侧模型。
     *
     * @param id 端侧模型标识
     * @author Joker.X
     */
    fun selectLocalModel(id: String) {
        settingsState.updateSelectedLocalModel(id)
        settingsState.updateUseLocalModel(true)
        // 本地模型固定使用按需加载工具。
        aiToolCatalogState.setCompactMode(true)
    }

    /**
     * 切换当前供应商配置。
     *
     * 选中项写入供应商配置仓库，输入栏标签与 Agent 运行入口读取同一份选中状态；同时退出端侧模型
     * 模式，保证标签与实际请求使用同一个模型来源。
     *
     * @param configId 供应商配置标识
     * @author Joker.X
     */
    fun selectProviderConfig(configId: String) {
        settingsState.updateUseLocalModel(false)
        AiLocalModelState.reset()
        scope.launch { providerConfigRepository.selectConfig(configId) }
    }
}
