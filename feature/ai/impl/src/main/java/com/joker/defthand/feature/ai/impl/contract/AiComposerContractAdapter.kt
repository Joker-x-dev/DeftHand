package com.joker.defthand.feature.ai.impl.contract

import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.impl.model.AiSessionStats
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunCompaction
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunUsage
import com.joker.defthand.feature.ai.impl.viewmodel.AiViewModel
import kotlinx.coroutines.flow.StateFlow

/**
 * 输入胶囊契约适配器。
 *
 * 把 [AiViewModel] 的模型、输入与统计状态原样转发给 [AiComposerContract]，不承载业务判断。
 *
 * @param viewModel 对话页 ViewModel
 */
internal class AiComposerContractAdapter(
    private val viewModel: AiViewModel,
) : AiComposerContract {

    /** 任务输入草稿。 */
    override val taskDraft: StateFlow<String> = viewModel.taskDraft

    /** 设置状态。 */
    override val settings: StateFlow<AiSettingsUiState> = viewModel.settings

    /** 当前端侧模型展示名。 */
    override val localModelName: StateFlow<String?> = viewModel.localModelName

    /** 已下载的端侧模型。 */
    override val installedLocalModels: StateFlow<List<LocalModel>> = viewModel.installedLocalModels

    /** 已配置的供应商列表。 */
    override val providerConfigs: StateFlow<List<AiProviderConfig>> = viewModel.providerConfigs

    /** 当前选中的供应商配置标识。 */
    override val selectedProviderConfigId: StateFlow<String> = viewModel.selectedProviderConfigId

    /** 当前运行用量。 */
    override val runUsage: StateFlow<AgentRunUsage> = viewModel.runUsage

    /** 模型上下文窗口。 */
    override val contextWindow: StateFlow<Int?> = viewModel.contextWindow

    /** 最近一次上下文压缩状态。 */
    override val compaction: StateFlow<AgentRunCompaction?> = viewModel.compaction

    /** 会话累计统计。 */
    override val sessionStats: StateFlow<AiSessionStats> = viewModel.sessionStats

    /** 压缩按钮是否可点。 */
    override val canCompactContext: StateFlow<Boolean> = viewModel.canCompactContext

    /** 更新任务草稿。 */
    override fun onTaskChange(task: String) = viewModel.onTaskChange(task)

    /** 选择端侧模型。 */
    override fun onSelectLocalModel(modelId: String) = viewModel.onSelectLocalModel(modelId)

    /** 切换当前供应商配置。 */
    override fun onSelectProviderConfig(configId: String) =
        viewModel.onSelectProviderConfig(configId)

    /** 压缩当前上下文。 */
    override fun compactCurrentContext() = viewModel.compactCurrentContext()
}
