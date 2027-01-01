package com.joker.defthand.feature.ai.impl.contract

import com.joker.defthand.feature.ai.impl.model.ToolAvailabilityFilter
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory
import com.joker.defthand.feature.ai.impl.state.AgentToolsUiState
import com.joker.defthand.feature.ai.impl.model.AiToolFilterChip
import com.joker.defthand.feature.ai.impl.viewmodel.AgentToolsViewModel
import kotlinx.coroutines.flow.StateFlow
import com.joker.defthand.feature.ai.impl.model.AiToolItem
import com.joker.defthand.feature.ai.impl.model.AiToolGroup

/**
 * 工具列表页契约适配器。
 *
 * 把 [AgentToolsViewModel] 的公开状态与事件原样转发给 [AgentToolsContract]，不承载业务判断。
 *
 * @param viewModel 工具列表页 ViewModel
 */
internal class AgentToolsContractAdapter(
    private val viewModel: AgentToolsViewModel,
) : AgentToolsContract {

    /** 页面阶段。 */
    override val uiState: StateFlow<AgentToolsUiState> = viewModel.uiState

    /** 是否展示全部能力。 */
    /** 工具运行状态筛选。 */
    override val availability = viewModel.availability

    /** 当前开关未持久化。 */
    override val saveFailed = viewModel.saveFailed

    /** 重试保存工具设置。 */
    override fun retrySave() = viewModel.retrySave()

    /** 转发运行状态选择。 */
    override fun onAvailabilityChange(filter: ToolAvailabilityFilter) = viewModel.onAvailabilityChange(filter)

    /** 是否展示全部能力。 */
    override val showAll: StateFlow<Boolean> = viewModel.showAll

    /** 生效的分类筛选。 */
    override val activeCategory: StateFlow<AgentToolCategory?> = viewModel.activeCategory

    /** 最终展示的工具分组。 */
    override val displayGroups: StateFlow<List<AiToolGroup>> = viewModel.displayGroups

    /** 分类筛选标签。 */
    override val filterChips: StateFlow<List<AiToolFilterChip>> = viewModel.filterChips

    /** 当前设备可用工具总数。 */
    override val currentDeviceToolCount: StateFlow<Int> = viewModel.currentDeviceToolCount

    /** 全部能力工具总数。 */
    override val allToolCount: StateFlow<Int> = viewModel.allToolCount

    /** 当前打开说明弹窗的工具。 */
    override val selectedTool: StateFlow<AiToolItem?> = viewModel.selectedTool

    /** 是否启用精简工具模式。 */
    override val compactMode: StateFlow<Boolean> = viewModel.compactMode

    /** 本地模型下精简模式是否被强制开启。 */
    override val compactModeForced: StateFlow<Boolean> = viewModel.compactModeForced

    /** 读取失败后重试。 */
    override fun onRetry() = viewModel.onRetry()

    /** 切换标签页。 */
    override fun onShowAllChange(showAll: Boolean) = viewModel.onShowAllChange(showAll)

    /** 选择分类筛选。 */
    override fun onCategorySelected(category: AgentToolCategory?) =
        viewModel.onCategorySelected(category)

    /** 打开工具说明。 */
    override fun onToolInfoClick(tool: AiToolItem) = viewModel.onToolInfoClick(tool)

    /** 关闭工具说明。 */
    override fun onInfoDismiss() = viewModel.onInfoDismiss()

    /** 切换精简工具模式。 */
    override fun onCompactModeChange(enabled: Boolean) = viewModel.onCompactModeChange(enabled)

    /** 切换单工具开关。 */
    override fun onToolEnabledChange(name: String, enabled: Boolean) =
        viewModel.onToolEnabledChange(name, enabled)

    /** 切换整组工具开关。 */
    override fun onGroupEnabledChange(category: AgentToolCategory, enabled: Boolean) =
        viewModel.onGroupEnabledChange(category, enabled)
}
