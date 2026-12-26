package com.joker.defthand.feature.ai.impl.view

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
import com.joker.defthand.core.ui.component.segment.AppSegmentButton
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
    // 生效的分类筛选。
    val selectedCategory by contract.activeCategory.collectAsStateWithLifecycle()
    // 分类筛选标签。
    val chips by contract.filterChips.collectAsStateWithLifecycle()
    // 当前设备可用工具总数。
    val currentDeviceToolCount by contract.currentDeviceToolCount.collectAsStateWithLifecycle()
    // 全部能力工具总数。
    val allToolCount by contract.allToolCount.collectAsStateWithLifecycle()
    AppScaffold(
        titleText = stringResource(AiImplRes.string.ai_tools_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
        // 标签页与分类筛选随顶栏吸顶，滚动列表时保持可切换。
        topBarBottomContent = {
            Column(modifier = Modifier.fillMaxWidth()) {
                AppSegmentButton(
                    // 标签页带数量：两个标签页的差异在切换前即可见。
                    items = listOf(
                        stringResource(
                            AiImplRes.string.ai_tools_tab_current_device_count,
                            currentDeviceToolCount,
                        ),
                        stringResource(
                            AiImplRes.string.ai_tools_tab_all_capabilities_count,
                            allToolCount,
                        ),
                    ),
                    selectedIndex = if (showAll) 1 else 0,
                    onSelectedIndexChange = { index -> contract.onShowAllChange(index == 1) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SpaceHorizontalMedium)
                        .padding(bottom = SpaceVerticalSmall),
                )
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
 * 顶部是两个带工具数量的标签页，数量差直接体现「当前设备」过滤掉的能力；其下是横向滚动的分类
 * 筛选标签；每个工具目录分区对应一个区块标题与一张卡片，标题右侧是整组开关，卡片内逐项列出
 * 工具与单项开关。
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
    MiuixPageLazyColumn(contentPadding = contentPadding) {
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
 * 工具列表页浅色预览（当前设备标签页）。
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
 * 工具列表页浅色预览（全部能力标签页，选中心动手势分类）。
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
                activeCategory = AgentToolCategory.GESTURE,
                groups = groups.filter { group -> group.category == AgentToolCategory.GESTURE },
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
