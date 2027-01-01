package com.joker.defthand.feature.ai.impl.contract

import com.joker.defthand.feature.ai.impl.model.ToolAvailabilityFilter
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory
import com.joker.defthand.feature.ai.impl.state.AgentToolsUiState
import com.joker.defthand.feature.ai.impl.model.AiToolFilterChip
import kotlinx.coroutines.flow.StateFlow
import com.joker.defthand.feature.ai.impl.model.AiToolItem
import com.joker.defthand.feature.ai.impl.model.AiToolGroup

/**
 * 工具列表页契约。
 *
 * 只声明页面读取的工具分组、筛选标签与开关状态，以及标签页、筛选与开关动作；
 * 由 [AgentToolsContractAdapter] 从工具列表 ViewModel 转发。
 */
internal interface AgentToolsContract {

    /** 页面阶段：读取中、就绪或读取失败。 */
    val uiState: StateFlow<AgentToolsUiState>

    /** 是否展示全部能力。 */
    val showAll: StateFlow<Boolean>

    /** 当前工具运行状态筛选。 */
    val availability: StateFlow<ToolAvailabilityFilter>

    /** 当前开关未持久化。 */
    val saveFailed: StateFlow<Boolean>

    /** 重试保存工具设置。 */
    fun retrySave()

    /**
     * 选择运行状态。
     * @param filter 目标筛选项
     */
    fun onAvailabilityChange(filter: ToolAvailabilityFilter)

    /** 生效的分类筛选，为空表示全部。 */
    val activeCategory: StateFlow<AgentToolCategory?>

    /** 最终展示的工具分组。 */
    val displayGroups: StateFlow<List<AiToolGroup>>

    /** 分类筛选标签。 */
    val filterChips: StateFlow<List<AiToolFilterChip>>

    /** 当前设备可用工具总数。 */
    val currentDeviceToolCount: StateFlow<Int>

    /** 全部能力工具总数。 */
    val allToolCount: StateFlow<Int>

    /** 当前打开说明弹窗的工具。 */
    val selectedTool: StateFlow<AiToolItem?>

    /** 是否启用精简工具模式。 */
    val compactMode: StateFlow<Boolean>

    /** 本地模型下精简模式是否被强制开启。 */
    val compactModeForced: StateFlow<Boolean>

    /** 读取失败后重试。 */
    fun onRetry()

    /**
     * 切换标签页。
     *
     * @param showAll 是否展示全部能力
     */
    fun onShowAllChange(showAll: Boolean)

    /**
     * 选择分类筛选。
     *
     * @param category 目标分类，为空表示全部
     */
    fun onCategorySelected(category: AgentToolCategory?)

    /**
     * 打开工具说明。
     *
     * @param tool 目标工具
     */
    fun onToolInfoClick(tool: AiToolItem)

    /** 关闭工具说明。 */
    fun onInfoDismiss()

    /**
     * 切换精简工具模式。
     *
     * @param enabled 是否启用
     */
    fun onCompactModeChange(enabled: Boolean)

    /**
     * 切换单工具开关。
     *
     * @param name 工具名
     * @param enabled 是否启用
     */
    fun onToolEnabledChange(name: String, enabled: Boolean)

    /**
     * 切换整组工具开关。
     *
     * @param category 分组类别
     * @param enabled 是否启用
     */
    fun onGroupEnabledChange(category: AgentToolCategory, enabled: Boolean)
}
