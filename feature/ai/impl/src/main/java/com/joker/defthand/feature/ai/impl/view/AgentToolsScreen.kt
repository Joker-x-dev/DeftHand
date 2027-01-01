package com.joker.defthand.feature.ai.impl.view

import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import androidx.compose.ui.res.painterResource
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppIconDropdownMenu
import com.joker.defthand.feature.ai.impl.model.ToolAvailabilityFilter
import com.joker.defthand.feature.ai.impl.component.statusLabel
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.component.AppColumn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.AgentToolsGroupCard
import com.joker.defthand.feature.ai.impl.component.AgentToolsGroupHeader
import com.joker.defthand.feature.ai.impl.component.ToolCategoryFilterStrip
import com.joker.defthand.feature.ai.impl.component.ToolDescriptionDialog
import com.joker.defthand.feature.ai.impl.contract.AgentToolsContract
import com.joker.defthand.feature.ai.impl.contract.AgentToolsContractAdapter
import com.joker.defthand.feature.ai.impl.preview.AgentToolsPreviewContract
import com.joker.defthand.feature.ai.impl.preview.AgentToolsPreviewData
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory
import com.joker.defthand.feature.ai.impl.state.AgentToolsUiState
import com.joker.defthand.feature.ai.impl.state.filterByCategory
import com.joker.defthand.feature.ai.impl.viewmodel.AgentToolsViewModel

/**
 * 工具列表页路由入口。
 *
 * 只构造页面契约并交给页面层，状态收集由页面负责。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun AgentToolsRoute(
    viewModel: AgentToolsViewModel = hiltViewModel(),
) {
    // 页面契约：把 ViewModel 收窄为页面实际读取的状态与动作。
    val contract = remember(viewModel) { AgentToolsContractAdapter(viewModel) }
    // 页面回到前台时重新检测系统授权，保证能力提示与当前设备过滤是最新结果。
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onCapabilitiesRefresh()
    }
    AgentToolsScreen(contract = contract)
}

/**
 * 工具列表页骨架。
 *
 * 阶段分支只由页面阶段驱动，标签页、分类筛选、工具分组与说明弹窗属于页面内容。
 *
 * @param contract 页面契约
 * @author Joker.X
 */
@Composable
internal fun AgentToolsScreen(
    contract: AgentToolsContract,
) {
    // 工具列表页面阶段：读取中、就绪或读取失败。
    val uiState by contract.uiState.collectAsStateWithLifecycle()
    // 当前打开说明弹窗的工具。
    val selectedTool by contract.selectedTool.collectAsStateWithLifecycle()
    // 标签页选择：当前设备或全部能力。
    val showAll by contract.showAll.collectAsStateWithLifecycle()
    // 工具授权与可用性筛选。
    val availability by contract.availability.collectAsStateWithLifecycle()
    // 生效的分类筛选。
    val selectedCategory by contract.activeCategory.collectAsStateWithLifecycle()
    // 分类筛选标签。
    val chips by contract.filterChips.collectAsStateWithLifecycle()
    // 当前设备可用工具总数。
    val currentDeviceToolCount by contract.currentDeviceToolCount.collectAsStateWithLifecycle()
    // 全部能力工具总数。
    val allToolCount by contract.allToolCount.collectAsStateWithLifecycle()
    AppScaffold(
        titleText = listOfNotNull(
            stringResource(AiImplRes.string.ai_tools_title),
            if (showAll) stringResource(AiImplRes.string.tools_scope_all) else null,
            if (availability != ToolAvailabilityFilter.ALL) stringResource(statusLabel(availability)) else null,
        ).joinToString(" · "),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
        topBarActions = {
            val scope = AppDropdownGroup(
                title = stringResource(AiImplRes.string.tools_scope),
                items = listOf(
                    AppDropdownItem(
                        text = stringResource(AiImplRes.string.ai_tools_tab_current_device_count, currentDeviceToolCount),
                        selected = !showAll,
                        onClick = { contract.onShowAllChange(false) },
                    ),
                    AppDropdownItem(
                        text = stringResource(AiImplRes.string.ai_tools_tab_all_capabilities_count, allToolCount),
                        selected = showAll,
                        onClick = { contract.onShowAllChange(true) },
                    ),
                ),
            )
            val states = AppDropdownGroup(
                title = stringResource(AiImplRes.string.tools_status),
                items = ToolAvailabilityFilter.entries.map { filter ->
                    AppDropdownItem(
                        text = stringResource(statusLabel(filter)),
                        selected = availability == filter,
                        onClick = { contract.onAvailabilityChange(filter) },
                    )
                },
            )
            AppIconDropdownMenu(groups = listOf(scope, states), collapseOnSelection = true) {
                CommonIcon(
                    painter = painterResource(CoreRes.drawable.ic_tabler_filter),
                    contentDescription = stringResource(AiImplRes.string.tools_filter),
                )
            }
        },
        topBarBottomContent = {
            Column(modifier = Modifier.fillMaxWidth()) {
                ToolCategoryFilterStrip(
                    chips = chips,
                    selectedCategory = selectedCategory,
                    onSelectCategory = contract::onCategorySelected,
                    // 与列表内容同一水平内边距，并与下方分组留出区块间距。
                    modifier = Modifier
                        .padding(horizontal = SpaceHorizontalMedium)
                        .padding(bottom = SpaceVerticalSmall),
                )
            }
        },
    ) { paddingValues ->
        when (uiState) {
            AgentToolsUiState.Loading -> PageLoading()
            AgentToolsUiState.Error -> EmptyError(onRetryClick = contract::onRetry)
            AgentToolsUiState.Success -> AgentToolsContent(
                contract = contract,
                contentPadding = paddingValues,
            )
        }
    }
    ToolDescriptionDialog(tool = selectedTool, onDismiss = contract::onInfoDismiss)
}

/**
 * 工具列表页内容。
 *
 * 顶部按用途筛选，分组开关只影响当前可见的分组条目。
 *
 * @param contract 页面契约
 * @param contentPadding 页面安全区边距
 * @author Joker.X
 */
@Composable
private fun AgentToolsContent(
    contract: AgentToolsContract,
    contentPadding: PaddingValues,
) {
    // 最终展示的工具分组。
    val groups by contract.displayGroups.collectAsStateWithLifecycle()
    // 失败时保留当前开关，允许显式重试。
    val saveFailed by contract.saveFailed.collectAsStateWithLifecycle()
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        if (saveFailed) {
            animatedPageItem(key = "tools-save-failed") {
                AppArrowPreference(
                    title = stringResource(AiImplRes.string.impl_tools_save_failed),
                    onClick = contract::retrySave,
                )
            }
        }
        if (groups.isEmpty()) {
            animatedPageItem(key = "tools-empty") {
                AppText(
                    text = stringResource(AiImplRes.string.impl_tools_empty),
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                )
            }
        }
        groups.forEach { group ->
            animatedPageItem(key = "tools-group-" + group.category.name) {
                AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                    AgentToolsGroupHeader(
                        group = group,
                        onToggleGroup = { enabled ->
                            contract.onGroupEnabledChange(group.category, enabled)
                        },
                    )
                    AgentToolsGroupCard(
                        group = group,
                        onToolEnabledChange = contract::onToolEnabledChange,
                        onToolInfoClick = contract::onToolInfoClick,
                    )
                }
            }
        }
    }
}

/**
 * 工具列表页浅色预览（当前设备）。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AgentToolsScreenPreviewCurrentDevice() {
    val groups = AgentToolsPreviewData.currentDeviceGroups()
    val allGroups = AgentToolsPreviewData.allGroups()
    AppTheme {
        AgentToolsScreen(
            contract = AgentToolsPreviewContract(
                uiState = AgentToolsUiState.Success,
                showAll = false,
                activeCategory = null,
                groups = groups,
                filterChips = AgentToolsPreviewData.filterChips(groups),
                currentDeviceToolCount = groups.sumOf { group -> group.tools.size },
                allToolCount = allGroups.sumOf { group -> group.tools.size },
            ),
        )
    }
}

/**
 * 工具列表页浅色预览（全部能力，选中应用操作）。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AgentToolsScreenPreviewAllCapabilities() {
    val groups = AgentToolsPreviewData.allGroups()
    AppTheme {
        AgentToolsScreen(
            contract = AgentToolsPreviewContract(
                uiState = AgentToolsUiState.Success,
                showAll = true,
                activeCategory = AgentToolCategory.SCREEN,
                groups = groups.filterByCategory(AgentToolCategory.SCREEN),
                filterChips = AgentToolsPreviewData.filterChips(groups),
                currentDeviceToolCount = AgentToolsPreviewData.currentDeviceGroups()
                    .sumOf { group -> group.tools.size },
                allToolCount = groups.sumOf { group -> group.tools.size },
            ),
        )
    }
}

/**
 * 工具列表页深色预览（全部能力标签页）。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun AgentToolsScreenPreviewDark() {
    val groups = AgentToolsPreviewData.allGroups()
    AppTheme(darkTheme = true) {
        AgentToolsScreen(
            contract = AgentToolsPreviewContract(
                uiState = AgentToolsUiState.Success,
                showAll = true,
                activeCategory = null,
                groups = groups,
                filterChips = AgentToolsPreviewData.filterChips(groups),
                currentDeviceToolCount = AgentToolsPreviewData.currentDeviceGroups()
                    .sumOf { group -> group.tools.size },
                allToolCount = groups.sumOf { group -> group.tools.size },
            ),
        )
    }
}
