package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.feature.ai.impl.model.availability
import com.joker.defthand.feature.ai.impl.model.ToolAvailabilityFilter
import com.joker.defthand.feature.ai.impl.state.canRequestAuthorization
import com.joker.defthand.feature.ai.impl.state.authorizationRequest
import com.joker.defthand.core.permission.CapabilityRequest
import com.joker.defthand.core.permission.PermissionGate
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory
import com.joker.defthand.feature.ai.impl.state.AgentToolCapabilityState
import com.joker.defthand.feature.ai.impl.state.AgentToolsUiState
import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.ai.impl.state.AiToolCatalogState
import com.joker.defthand.feature.ai.impl.model.AiToolFilterChip
import com.joker.defthand.feature.ai.impl.state.filterCategory
import com.joker.defthand.feature.ai.impl.state.filterByCategory
import com.joker.defthand.feature.ai.impl.state.filterForCurrentDevice
import com.joker.defthand.feature.ai.impl.state.project
import com.joker.defthand.feature.ai.impl.state.toFilterChips
import com.joker.defthand.feature.ai.impl.state.asToolSections
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.joker.defthand.feature.ai.impl.model.AiToolItem
import com.joker.defthand.feature.ai.impl.model.AiToolGroup

/**
 * 工具列表页 ViewModel。
 *
 * 页面阶段由 [uiState] 承载；标签页、分类筛选、工具分组、筛选标签与说明弹窗都是独立业务状态。
 * 工具分组先按当前设备能力投影，再按标签页与分类过滤，界面只负责渲染。
 *
 * @param aiToolCatalogState 工具目录开关状态
 * @param capabilityState 设备能力状态
 * @param requirementRegistry 工具需求注册表，用于推导能力提示与可见性
 * @author Joker.X
 */
@HiltViewModel
internal class AgentToolsViewModel @Inject constructor(
    private val aiToolCatalogState: AiToolCatalogState,
    private val capabilityState: AgentToolCapabilityState,
    private val requirementRegistry: AgentToolRequirementRegistry,
    private val settingsState: AiSettingsState,
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<AgentToolsUiState>(AgentToolsUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<AgentToolsUiState> = _uiState.asStateFlow()

    /** 精简工具模式是否开启；本地模型固定视为开启。 */
    val compactMode: StateFlow<Boolean> = combine(
        aiToolCatalogState.settings,
        settingsState.uiState,
    ) { settings, ai ->
        ai.useLocalModel || settings.compactMode
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = settingsState.uiState.value.useLocalModel || aiToolCatalogState.settings.value.compactMode,
    )

    /** 本地模型下精简模式是否被强制开启。 */
    val compactModeForced: StateFlow<Boolean> = settingsState.uiState
        .map { state -> state.useLocalModel }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = settingsState.uiState.value.useLocalModel,
        )

    /** 是否展示全部能力，false 表示只展示当前设备可用的工具。 */
    private val _showAll = MutableStateFlow(false)

    /** 运行状态选项。 */
    private val _availability = MutableStateFlow(ToolAvailabilityFilter.ALL)

    /** 当前工具运行状态筛选。 */
    val availability = _availability.asStateFlow()

    /** 工具偏好是否未写入。 */
    val saveFailed = aiToolCatalogState.saveFailed

    /** 重新持久化当前选择。 */
    fun retrySave() = aiToolCatalogState.retrySave()

    /**
     * 切换运行状态筛选。
     * @param filter 目标状态
     */
    fun onAvailabilityChange(filter: ToolAvailabilityFilter) {
        _availability.value = filter
        _selectedCategory.value = null
    }

    /** 对外暴露的标签页选择，false 为「当前设备」。 */
    val showAll: StateFlow<Boolean> = _showAll.asStateFlow()

    /** 当前选中的分类筛选，null 表示全部工具。 */
    private val _selectedCategory = MutableStateFlow<AgentToolCategory?>(null)

    /** 当前打开说明弹窗的工具，null 表示弹窗关闭。 */
    private val _selectedTool = MutableStateFlow<AiToolItem?>(null)

    /** 对外暴露的说明弹窗工具。 */
    val selectedTool: StateFlow<AiToolItem?> = _selectedTool.asStateFlow()

    /** 初始能力投影结果，作为全部计数与可见分组的同步初始值。 */
    private val initialProjectedGroups: List<AiToolGroup> = aiToolCatalogState.groups.value
        .project(capabilityState.capabilities.value, requirementRegistry)

    /** 当前设备初始可用分组，作为状态流的同步初始值。 */
    private val initialVisibleGroups: List<AiToolGroup> = initialProjectedGroups.filterForCurrentDevice().asToolSections()

    /** 完成能力投影的全部工具分组。 */
    private val projectedGroups: StateFlow<List<AiToolGroup>> = combine(
        aiToolCatalogState.groups,
        capabilityState.capabilities,
    ) { groups, capabilities ->
        groups.project(capabilities, requirementRegistry)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = initialProjectedGroups,
    )

    /** 按标签页过滤后的分组，空分组被移除。 */
    private val visibleGroups: StateFlow<List<AiToolGroup>> = combine(
        projectedGroups,
        _showAll,
        _availability,
    ) { groups, showAll, filter ->
        val visible = (if (showAll) groups else groups.filterForCurrentDevice()).asToolSections()
        val filteredGroups = if (filter == ToolAvailabilityFilter.ALL) visible else visible.mapNotNull { group ->
            val filtered = group.tools.filter { it.availability == filter }
            if (filtered.isEmpty()) null else group.copy(tools = filtered)
        }
        filteredGroups
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = initialVisibleGroups,
    )

    /** 生效的分类筛选：所选分类在当前标签页不存在时回落到全部。 */
    val activeCategory: StateFlow<AgentToolCategory?> = combine(
        _selectedCategory,
        visibleGroups,
    ) { selected, groups ->
        selected?.takeIf { category -> groups.any { group -> group.category.filterCategory == category } }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = null,
    )

    /** 最终展示的分组。 */
    val displayGroups: StateFlow<List<AiToolGroup>> = combine(
        visibleGroups,
        activeCategory,
    ) { groups, category ->
        groups.filterByCategory(category)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = initialVisibleGroups,
    )

    /** 分类筛选标签，首项为全部工具。 */
    val filterChips: StateFlow<List<AiToolFilterChip>> = visibleGroups
        .map { groups -> groups.toFilterChips() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = initialVisibleGroups.toFilterChips(),
        )

    /** 当前设备可用工具总数，用于「当前设备」标签页展示过滤后的规模。 */
    val currentDeviceToolCount: StateFlow<Int> = projectedGroups
        .map { groups -> groups.filterForCurrentDevice().toFilterChips().first().totalCount }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = initialVisibleGroups.toFilterChips().first().totalCount,
        )

    /** 全部能力工具总数，用于「全部能力」标签页对比被当前设备过滤掉的规模。 */
    val allToolCount: StateFlow<Int> = projectedGroups
        .map { groups -> groups.toFilterChips().first().totalCount }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = initialProjectedGroups.toFilterChips().first().totalCount,
        )

    init {
        loadSettings()
    }

    /** 重新读取持久化设置，用于读取失败后的重试。 */
    fun onRetry() = loadSettings()

    /**
     * 切换精简工具模式。
     *
     * 本地模型固定开启，此入口只接受非强制状态下的切换。
     *
     * @param enabled 是否开启
     * @author Joker.X
     */
    fun onCompactModeChange(enabled: Boolean) {
        if (settingsState.uiState.value.useLocalModel) return
        aiToolCatalogState.setCompactMode(enabled)
    }

    /**
     * 切换标签页。
     *
     * 切回「当前设备」时重新检测系统授权，避免从权限页返回后仍展示旧快照。
     *
     * @param showAll 是否展示全部能力
     * @author Joker.X
     */
    fun onShowAllChange(showAll: Boolean) {
        _showAll.value = showAll
        capabilityState.refresh()
    }

    /**
     * 选择分类筛选。
     *
     * @param category 分区类别，null 表示全部
     * @author Joker.X
     */
    fun onCategorySelected(category: AgentToolCategory?) {
        _selectedCategory.value = category
    }

    /**
     * 打开工具说明弹窗。
     *
     * @param tool 工具条目
     * @author Joker.X
     */
    fun onToolInfoClick(tool: AiToolItem) {
        _selectedTool.value = tool
    }

    /** 关闭工具说明弹窗。 */
    fun onInfoDismiss() {
        _selectedTool.value = null
    }

    /** 重新检测系统授权。 */
    fun onCapabilitiesRefresh() {
        capabilityState.refresh()
    }

    /**
     * 更新单个工具的开关。
     *
     * @param name 工具名
     * @param enabled 是否启用
     * @author Joker.X
     */
    fun onToolEnabledChange(name: String, enabled: Boolean) {
        val tool = visibleGroups.value.flatMap { it.tools }.firstOrNull { it.name == name } ?: return
        if (enabled) enableTools(tool.actionNames) else aiToolCatalogState.setToolsEnabled(tool.actionNames, false)
    }

    /**
     * 更新整组工具的开关。
     *
     * @param category 分区类别
     * @param enabled 是否整组启用
     * @author Joker.X
     */
    fun onGroupEnabledChange(category: AgentToolCategory, enabled: Boolean) {
        val group = visibleGroups.value.firstOrNull { it.category == category } ?: return
        // 批量动作严格限定于用户可见范围。
        if (!enabled) {
            aiToolCatalogState.setToolsEnabled(group.tools.flatMap { it.actionNames }.toSet(), false)
            return
        }
        // 合并入口可能只有部分动作开启，批量授权只补齐缺项。
        enableTools(group.switchable.flatMap { if (it.enabled) it.missingActions else it.actionNames }.toSet())
    }

    /**
     * 合并批量授权，排除未实现及设备不支持项，返回后逐项复核。
     * @param names 本次选中的工具名
     */
    private fun enableTools(names: Set<String>) {
        val snapshot = capabilityState.snapshot()
        val candidates = aiToolCatalogState.groups.value.flatMap { it.tools }.filter { tool ->
            val issue = snapshot.unavailableCode(tool.name, requirementRegistry)
            tool.name in names && tool.implemented && (issue == null || issue.canRequestAuthorization())
        }
        if (candidates.isEmpty()) return
        val required = candidates.flatMap { it.requirement.authorizationRequest().observed }
        val request = CapabilityRequest.all(required)
        val ready = candidates.count { snapshot.unavailableCode(it.name, requirementRegistry) == null }
        val applyReady = {
            capabilityState.refresh()
            val current = capabilityState.snapshot()
            val approved = candidates.filter { current.unavailableCode(it.name, requirementRegistry) == null }
            aiToolCatalogState.setToolsEnabled(approved.map { it.name }.toSet(), true)
        }
        val authorize = {
            PermissionGate.ensure(request) { granted ->
                if (granted) applyReady() else capabilityState.refresh()
            }
        }
        if (ready in 1 until candidates.size) {
            AppDialogState.confirm(
                title = AppDialogState.resolveString(AiImplRes.string.ai_tools_enable_all),
                summary = AppDialogState.resolveString(AiImplRes.string.impl_tools_bulk_summary, ready, candidates.size - ready),
                confirmText = AppDialogState.resolveString(AiImplRes.string.ai_tools_manage_permissions),
                cancelText = AppDialogState.resolveString(AiImplRes.string.impl_tools_bulk_ready),
                onConfirm = authorize,
                onCancel = applyReady,
            )
        } else {
            authorize()
        }
    }

    /** 读取持久化设置并进入对应页面阶段。 */
    private fun loadSettings() {
        viewModelScope.launch {
            _uiState.value = AgentToolsUiState.Loading
            _uiState.value = if (aiToolCatalogState.load().isSuccess) {
                AgentToolsUiState.Success
            } else {
                AgentToolsUiState.Error
            }
        }
    }

    private companion object {

        /** 页面不可见后保留状态的等待时长。 */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
