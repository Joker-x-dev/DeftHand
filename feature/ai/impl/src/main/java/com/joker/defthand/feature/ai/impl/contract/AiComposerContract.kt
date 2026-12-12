package com.joker.defthand.feature.ai.impl.contract

import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.impl.model.AiSessionStats
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunCompaction
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunUsage
import kotlinx.coroutines.flow.StateFlow

/**
 * 输入胶囊契约。
 *
 * 只声明输入胶囊读取的模型、输入与统计状态，以及模型选择与压缩动作；
 * 由 [AiComposerContractAdapter] 从对话 ViewModel 转发。
 */
internal interface AiComposerContract {

    /** 任务输入草稿。 */
    val taskDraft: StateFlow<String>

    /** 设置状态：当前模型来源。 */
    val settings: StateFlow<AiSettingsUiState>

    /** 当前端侧模型展示名。 */
    val localModelName: StateFlow<String?>

    /** 已下载的端侧模型。 */
    val installedLocalModels: StateFlow<List<LocalModel>>

    /** 已配置的供应商列表。 */
    val providerConfigs: StateFlow<List<AiProviderConfig>>

    /** 当前选中的供应商配置标识。 */
    val selectedProviderConfigId: StateFlow<String>

    /** 当前运行用量，用于上下文用量入口。 */
    val runUsage: StateFlow<AgentRunUsage>

    /** 模型上下文窗口。 */
    val contextWindow: StateFlow<Int?>

    /** 最近一次上下文压缩状态。 */
    val compaction: StateFlow<AgentRunCompaction?>

    /** 会话累计统计。 */
    val sessionStats: StateFlow<AiSessionStats>

    /** 压缩按钮是否可点。 */
    val canCompactContext: StateFlow<Boolean>

    /**
     * 更新任务草稿。
     *
     * @param task 新的草稿文本
     */
    fun onTaskChange(task: String)

    /**
     * 选择端侧模型。
     *
     * @param modelId 端侧模型标识
     */
    fun onSelectLocalModel(modelId: String)

    /**
     * 切换当前供应商配置。
     *
     * @param configId 供应商配置标识
     */
    fun onSelectProviderConfig(configId: String)

    /** 压缩当前上下文。 */
    fun compactCurrentContext()
}
