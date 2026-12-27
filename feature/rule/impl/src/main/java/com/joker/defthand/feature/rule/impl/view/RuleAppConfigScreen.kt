package com.joker.defthand.feature.rule.impl.view

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.preference.AppActionWithDividerPreference
import com.joker.defthand.core.ui.component.preference.AppCategoryTextButton
import com.joker.defthand.core.ui.component.preference.AppCheckbox
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.preference.AppSwitch
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.RadiusExtraLarge
import com.joker.defthand.core.designsystem.theme.squircleShape
import com.joker.defthand.feature.rule.api.model.RuleSortOption
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.database.BaseDbListView
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.list.MultiSelectionState
import com.joker.defthand.core.ui.component.list.rememberMultiSelectionState
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.rule.impl.component.RuleAppRestrictionCard
import com.joker.defthand.feature.rule.impl.component.RuleGroupSortFilterMenuButton
import com.joker.defthand.feature.rule.api.model.RuleGroupRow
import com.joker.defthand.feature.rule.api.model.RuleGroupSection
import com.joker.defthand.feature.rule.impl.state.RuleAppConfigUiState
import com.joker.defthand.feature.rule.impl.viewmodel.RuleAppConfigViewModel
import com.joker.defthand.core.ui.component.menu.AppMenuIcon
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppIconDropdownMenu
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则组选中目标。
 *
 * 规则组键在订阅内唯一，因此以「订阅 ID + 规则组键」定位，全局规则组单独区分。
 *
 * @param subscriptionId 订阅 ID
 * @param groupKey 规则组键
 * @param global 是否为全局规则组
 * @author Joker.X
 */
data class RuleGroupTarget(
    val subscriptionId: Long,
    val groupKey: Int,
    val global: Boolean,
)

/**
 * 规则组行转换为选中目标。
 *
 * @return 选中目标
 * @author Joker.X
 */
fun RuleGroupRow.toTarget() = RuleGroupTarget(subscriptionId, groupKey, global)

/**
 * 应用规则组配置页面路由入口
 *
 * 与 gkd 的应用配置页一致：按订阅分节列出规则组；长按进入选择模式后可批量启用、禁用、
 * 跟随默认或复制所选应用规则组；从触发记录进入时定位并高亮对应的规则组。
 *
 * @param navKey 导航参数
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleAppConfigRoute(
    navKey: RuleRoutes.RuleAppConfig,
    viewModel: RuleAppConfigViewModel = hiltViewModel<
            RuleAppConfigViewModel,
            RuleAppConfigViewModel.Factory,
            >(
        creationCallback = { factory ->
            factory.create(navKey)
        },
    ),
) {
    // 页面标题与按订阅分节的规则组。
    val uiState by viewModel.uiState.collectAsState()
    // 列表缺省状态，用于加载中/空数据分支。
    val listState by viewModel.listState.collectAsState()
    // 排序与「显示未启用」筛选条件。
    val sortOption by viewModel.sortOption.collectAsState()
    val showDisabledRule by viewModel.showDisabledRule.collectAsState()
    // 应用白名单与局部关闭限制状态。
    val whitelisted by viewModel.whitelisted.collectAsState()
    val partialDisabled by viewModel.partialDisabled.collectAsState()

    val clipboard = LocalClipboardManager.current
    val selection = rememberMultiSelectionState<RuleGroupTarget>()
    val targets = remember(uiState.sections) {
        uiState.sections.flatMap { it.rows }.map { it.toTarget() }.toSet()
    }
    // 列表变化后收敛选中集合，避免留下已不可见的选中项
    LaunchedEffect(targets) {
        if (selection.active) selection.retain(targets)
    }
    val selectedRows = remember(uiState.sections, selection.selectedKeys) {
        uiState.sections.flatMap { it.rows }.filter { it.toTarget() in selection.selectedKeys }
    }

    val confirmText = stringResource(RuleRes.string.rule_app_config_remove_confirm)
    val applyConfirmText = stringResource(CoreRes.string.action_confirm)
    val cancelText = stringResource(CoreRes.string.action_cancel)
    val whitelistSummary = stringResource(RuleRes.string.rule_app_config_remove_whitelist_summary)
    val partialSummary = stringResource(RuleRes.string.rule_app_config_remove_partial_summary)
    val whitelistTitle = stringResource(RuleRes.string.rule_app_config_remove_whitelist)
    val partialTitle = stringResource(RuleRes.string.rule_app_config_remove_partial)
    val copiedText = stringResource(RuleRes.string.rule_app_config_copy_success)
    val copyEmptyText = stringResource(RuleRes.string.rule_app_config_copy_empty)
    val batchConfirmFormat = stringResource(RuleRes.string.rule_app_config_batch_confirm)

    RuleAppConfigScreen(
        uiState = uiState,
        listState = listState,
        sortOption = sortOption,
        showDisabledRule = showDisabledRule,
        whitelisted = whitelisted,
        partialDisabled = partialDisabled,
        selection = selection,
        selectedRows = selectedRows,
        focus = viewModel.focus,
        onSortChange = viewModel::onSortChange,
        onToggleShowDisabledRule = viewModel::onToggleShowDisabledRule,
        onRemoveFromWhiteList = {
            // 移除限制不可撤销，先让用户确认一次
            AppDialogState.confirm(
                title = whitelistTitle,
                summary = whitelistSummary,
                confirmText = confirmText,
                cancelText = cancelText,
                onConfirm = viewModel::onRemoveFromWhiteList,
            )
        },
        onRemovePartialDisable = {
            AppDialogState.confirm(
                title = partialTitle,
                summary = partialSummary,
                confirmText = confirmText,
                cancelText = cancelText,
                onConfirm = viewModel::onRemovePartialDisable,
            )
        },
        onOpenSubscription = viewModel::onOpenSubscription,
        onBatchApply = { enable ->
            val targetsToApply = selectedRows
            if (targetsToApply.isNotEmpty()) {
                // 批量修改影响多个订阅的规则组，先让用户确认一次
                AppDialogState.confirm(
                    summary = batchConfirmFormat.format(targetsToApply.size),
                    confirmText = applyConfirmText,
                    cancelText = cancelText,
                    onConfirm = {
                        viewModel.onBatchApply(targetsToApply, enable)
                        selection.clear()
                    },
                )
            }
        },
        onCopySelected = {
            val text = viewModel.buildSelectedGroupsText(selectedRows)
            if (text == null) {
                AppSnackbar.show(copyEmptyText)
            } else {
                clipboard.setText(AnnotatedString(text))
                AppSnackbar.show(copiedText)
                selection.clear()
            }
        },
        onToggleGroup = viewModel::onToggleGroup,
        onOpenGroupDetail = viewModel::onOpenGroupDetail,
    )
}

/**
 * 应用规则组配置页面骨架
 *
 * 选择模式下顶部栏切换为计数、退出与批量操作菜单；普通模式下提供排序与筛选。
 *
 * @param uiState 页面状态
 * @param listState 列表缺省状态
 * @param sortOption 排序方式
 * @param showDisabledRule 是否显示未启用的规则组
 * @param whitelisted 该应用是否已加入应用白名单
 * @param partialDisabled 该应用是否被局部关闭禁用规则
 * @param selection 多选状态
 * @param selectedRows 已选中的规则组
 * @param focus 需要定位高亮的规则组
 * @param onSortChange 排序方式变更回调
 * @param onToggleShowDisabledRule 显示未启用切换回调
 * @param onRemoveFromWhiteList 移出应用白名单回调
 * @param onRemovePartialDisable 取消局部关闭回调
 * @param onOpenSubscription 分节标题跳转所属订阅回调
 * @param onBatchApply 批量设置启用状态回调，null 表示跟随默认
 * @param onCopySelected 复制所选规则组回调
 * @param onToggleGroup 规则组启用切换回调
 * @param onOpenGroupDetail 规则组详情入口回调
 * @author Joker.X
 */
@Composable
fun RuleAppConfigScreen(
    uiState: RuleAppConfigUiState = RuleAppConfigUiState(),
    listState: BaseDbListUiState = BaseDbListUiState.Success,
    sortOption: RuleSortOption = RuleSortOption.ByDefault,
    showDisabledRule: Boolean = false,
    whitelisted: Boolean = false,
    partialDisabled: Boolean = false,
    selection: MultiSelectionState<RuleGroupTarget> = rememberMultiSelectionState(),
    selectedRows: List<RuleGroupRow> = emptyList(),
    focus: Triple<Long, Int, Boolean>? = null,
    onSortChange: (RuleSortOption) -> Unit = {},
    onToggleShowDisabledRule: () -> Unit = {},
    onRemoveFromWhiteList: () -> Unit = {},
    onRemovePartialDisable: () -> Unit = {},
    onOpenSubscription: (Long) -> Unit = {},
    onBatchApply: (Boolean?) -> Unit = {},
    onCopySelected: () -> Unit = {},
    onToggleGroup: (RuleGroupRow, Boolean) -> Unit = { _, _ -> },
    onOpenGroupDetail: (RuleGroupRow) -> Unit = {},
) {
    val selectedMode = selection.active
    val targets = remember(uiState.sections) {
        uiState.sections.flatMap { it.rows }.map { it.toTarget() }.toSet()
    }
    // 选择模式下返回键先退出选择模式
    BackHandler(selectedMode) { selection.clear() }

    val targetCountText = stringResource(RuleRes.string.rule_app_config_selected_count, selectedRows.size)
    val selectAllText = stringResource(RuleRes.string.rule_app_config_select_all)
    val deselectAllText = stringResource(RuleRes.string.rule_app_config_deselect_all)
    val copyText = stringResource(RuleRes.string.rule_app_config_batch_copy)
    val enableText = stringResource(RuleRes.string.rule_app_config_batch_enable)
    val disableText = stringResource(RuleRes.string.rule_app_config_batch_disable)
    val followText = stringResource(RuleRes.string.rule_app_config_batch_follow)

    AppScaffold(
        titleText = if (selectedMode) targetCountText else uiState.title,
        onBackClick = { if (selectedMode) selection.clear() else navigateBack() },
        topBarActions = {
            if (selectedMode) {
                val allSelected = targets.isNotEmpty() && selectedRows.size == targets.size
                // 全选/取消全选
                AppIconButton(
                    onClick = {
                        if (allSelected) {
                            selection.deselectMany(targets)
                        } else {
                            selection.selectAll(targets)
                        }
                    },
                ) {
                    CommonIcon(
                        painter = painterResource(RuleRes.drawable.ic_tabler_select_all),
                        contentDescription = if (allSelected) deselectAllText else selectAllText,
                    )
                }
                // 批量操作菜单：复制与批量设置
                AppIconDropdownMenu(
                    group = AppDropdownGroup(
                        items = listOf(
                            AppDropdownItem(
                                text = copyText,
                                icon = { iconModifier ->
                                    AppMenuIcon(CoreRes.drawable.ic_tabler_copy, iconModifier)
                                },
                                onClick = onCopySelected,
                            ),
                            AppDropdownItem(
                                text = enableText,
                                icon = { iconModifier ->
                                    AppMenuIcon(CoreRes.drawable.ic_tabler_check, iconModifier)
                                },
                                onClick = { onBatchApply(true) },
                            ),
                            AppDropdownItem(
                                text = disableText,
                                icon = { iconModifier ->
                                    AppMenuIcon(CoreRes.drawable.ic_tabler_x, iconModifier)
                                },
                                onClick = { onBatchApply(false) },
                            ),
                            AppDropdownItem(
                                text = followText,
                                icon = { iconModifier ->
                                    AppMenuIcon(CoreRes.drawable.ic_tabler_link, iconModifier)
                                },
                                onClick = { onBatchApply(null) },
                            ),
                        ),
                    ),
                ) {
                    CommonIcon(
                        painter = painterResource(RuleRes.drawable.ic_tabler_dots),
                        contentDescription = stringResource(RuleRes.string.rule_app_config_batch_menu),
                    )
                }
            } else {
                RuleGroupSortFilterMenuButton(
                    sort = sortOption,
                    showDisabledRule = showDisabledRule,
                    onSort = onSortChange,
                    onToggleShowDisabled = onToggleShowDisabledRule,
                )
            }
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        // 缺省状态（加载中/空/错误）由数据库列表容器统一处理
        BaseDbListView(
            uiState = listState,
            customEmpty = {
                EmptyData(
                    message = RuleRes.string.rule_app_config_empty,
                    subtitle = null,
                )
            },
        ) {
            RuleAppConfigContent(
                contentPadding = paddingValues,
                uiState = uiState,
                selection = selection,
                focus = focus,
                whitelisted = whitelisted,
                partialDisabled = partialDisabled,
                onRemoveFromWhiteList = onRemoveFromWhiteList,
                onRemovePartialDisable = onRemovePartialDisable,
                onOpenSubscription = onOpenSubscription,
                onToggleGroup = onToggleGroup,
                onOpenGroupDetail = onOpenGroupDetail,
            )
        }
    }
}

/**
 * 应用规则组配置页面内容
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 页面状态
 * @param selection 多选状态
 * @param focus 需要定位高亮的规则组
 * @param whitelisted 该应用是否已加入应用白名单
 * @param partialDisabled 该应用是否被局部关闭禁用规则
 * @param onRemoveFromWhiteList 移出应用白名单回调
 * @param onRemovePartialDisable 取消局部关闭回调
 * @param onOpenSubscription 分节标题跳转所属订阅回调
 * @param onToggleGroup 规则组启用切换回调
 * @param onOpenGroupDetail 规则组详情入口回调
 * @author Joker.X
 */
@Composable
private fun RuleAppConfigContent(
    contentPadding: PaddingValues,
    uiState: RuleAppConfigUiState,
    selection: MultiSelectionState<RuleGroupTarget>,
    focus: Triple<Long, Int, Boolean>?,
    whitelisted: Boolean,
    partialDisabled: Boolean,
    onRemoveFromWhiteList: () -> Unit,
    onRemovePartialDisable: () -> Unit,
    onOpenSubscription: (Long) -> Unit,
    onToggleGroup: (RuleGroupRow, Boolean) -> Unit,
    onOpenGroupDetail: (RuleGroupRow) -> Unit,
) {
    val listState: LazyListState = rememberLazyListState()
    val hasRestriction = whitelisted || partialDisabled
    // 目标行在列表中的下标，用于打开页面时滚动定位
    val focusIndex = remember(uiState.sections, focus, hasRestriction) {
        resolveAppConfigFocusIndex(uiState.sections, focus, hasRestriction)
    }
    var scrolled by remember(focus) { mutableStateOf(false) }
    LaunchedEffect(focusIndex) {
        if (focusIndex != null && !scrolled) {
            scrolled = true
            listState.animateScrollToItem(focusIndex)
        }
    }

    MiuixPageLazyColumn(
        contentPadding = contentPadding,
        state = listState,
    ) {
        // 定位目标已不存在时给出提示，避免用户看到无高亮且无解释的页面
        if (focus != null && focusIndex == null) {
            animatedPageItem(key = "app-config-focus-missing") {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppBasicComponent(
                        title = stringResource(RuleRes.string.rule_app_config_focus_missing),
                    )
                }
            }
        }
        if (hasRestriction) {
            animatedPageItem(key = "app-config-restriction") {
                RuleAppRestrictionCard(
                    whitelisted = whitelisted,
                    partialDisabled = partialDisabled,
                    onRemoveWhitelist = onRemoveFromWhiteList,
                    onRemovePartialDisable = onRemovePartialDisable,
                )
            }
        }
        uiState.sections.forEach { section ->
            val sectionKey = "app-config-section-${section.subscriptionId}"
            if (section.rows.isEmpty()) {
                animatedPageItem(key = "$sectionKey-heading") {
                    RuleSectionHeading(
                        title = section.title,
                        onClick = { onOpenSubscription(section.subscriptionId) },
                    )
                }
            } else {
                section.rows.forEachIndexed { index, row ->
                    val target = row.toTarget()
                    val highlighted = focus != null &&
                        row.subscriptionId == focus.first &&
                        row.groupKey == focus.second &&
                        row.global == focus.third
                    val rowContent: @Composable () -> Unit = {
                        RuleGroupItem(
                            row = row,
                            selected = target in selection.selectedKeys,
                            selectedMode = selection.active,
                            highlighted = highlighted,
                            onClick = {
                                if (selection.active) selection.toggle(target) else onOpenGroupDetail(row)
                            },
                            onLongClick = { selection.select(target) },
                            onToggle = { enable -> onToggleGroup(row, enable) },
                        )
                    }
                    animatedPageItem(key = "$sectionKey-${row.global}-${row.groupKey}") {
                        AppColumn(
                            modifier = if (index == section.rows.lastIndex) {
                                Modifier.padding(bottom = SpaceVerticalXSmall)
                            } else {
                                Modifier
                            },
                        ) {
                            if (index == 0) {
                                RuleSectionHeading(
                                    title = section.title,
                                    onClick = { onOpenSubscription(section.subscriptionId) },
                                )
                            }
                            rowContent()
                        }
                    }
                }
            }
        }
    }
}

/**
 * 计算定位目标在列表中的下标。
 *
 * 受限提示占一个条目；空分节只占分组标题一个条目；非空分节的分组标题与首条规则组合并
 * 为同一个条目，其余规则组各占一个条目。
 *
 * @param sections 按订阅划分的规则组分节
 * @param focus 需要定位的规则组
 * @param hasRestriction 是否存在应用限制提示
 * @return 目标条目下标，目标不存在或未指定时返回 null
 */
internal fun resolveAppConfigFocusIndex(
    sections: List<RuleGroupSection>,
    focus: Triple<Long, Int, Boolean>?,
    hasRestriction: Boolean,
): Int? {
    if (focus == null) return null
    var index = if (hasRestriction) 1 else 0
    var result: Int? = null
    sections.forEach { section ->
        if (section.rows.isEmpty()) {
            index++
        } else {
            section.rows.forEach { row ->
                if (row.subscriptionId == focus.first && row.groupKey == focus.second && row.global == focus.third) {
                    result = index
                }
                index++
            }
        }
    }
    return result
}

/**
 * 分节标题。
 *
 * 标题区域可点击进入所属订阅的规则组列表，与分组标题保持相同的内边距规范。
 *
 * @param title 分节标题文案
 * @param onClick 点击回调
 */
@Composable
private fun RuleSectionHeading(title: String, onClick: () -> Unit) {
    AppPreferenceCategory(
        title = title,
        endWidget = {
            AppCategoryTextButton(
                text = stringResource(RuleRes.string.rule_app_config_open_subscription),
                onClick = onClick,
            )
        },
    )
}

/**
 * 规则组条目
 *
 * 整行点击进入详情，选择模式下点击切换选中；长按进入选择模式；右侧开关控制启用状态。
 *
 * @param row 规则组数据
 * @param selected 是否被选中
 * @param selectedMode 是否处于选择模式
 * @param highlighted 是否命中定位高亮
 * @param onClick 行点击回调
 * @param onLongClick 行长按回调
 * @param onToggle 启用状态切换回调
 * @author Joker.X
 */
@Composable
private fun RuleGroupItem(
    row: RuleGroupRow,
    selected: Boolean,
    selectedMode: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    val borderModifier = if (highlighted) {
        Modifier.border(
            width = 2.dp,
            color = AppColors.primary,
            shape = squircleShape(radius = RadiusExtraLarge),
        )
    } else {
        Modifier
    }
    // 内置禁用等不可开启的情况：开关置灰，点击开关展示原因说明
    var showReason by remember { mutableStateOf(false) }
    AppCard(modifier = Modifier.fillMaxWidth().then(borderModifier)) {
        // 左侧单击进入配置、长按进入多选；右侧开关或复选框是独立操作，由带分隔线设置项隔开。
        AppActionWithDividerPreference(
            title = row.name,
            summary = row.desc ?: stringResource(RuleRes.string.rule_subs_detail_group_rules, row.ruleCount),
            startAction = if (!row.canEnable) {
                {
                    CommonIcon(
                        painter = painterResource(RuleRes.drawable.ic_tabler_ban),
                        contentDescription = stringResource(RuleRes.string.rule_app_config_inner_disabled_title),
                    )
                }
            } else {
                null
            },
            containerTransform = !selectedMode,
            onClick = onClick,
            onLongClick = onLongClick,
            trailing = {
                if (selectedMode) {
                    AppCheckbox(
                        state = if (selected) ToggleableState.On else ToggleableState.Off,
                        onClick = onClick,
                    )
                } else if (row.canEnable) {
                    AppSwitch(
                        checked = row.checked,
                        onCheckedChange = onToggle,
                    )
                } else {
                    Box(modifier = Modifier.clickable { showReason = true }) {
                        AppSwitch(
                            checked = row.checked,
                            onCheckedChange = null,
                            enabled = false,
                        )
                    }
                }
            },
        )
    }
    if (showReason) {
        AppDialogState.confirm(
            title = stringResource(RuleRes.string.rule_app_config_inner_disabled_title),
            summary = stringResource(RuleRes.string.rule_app_config_inner_disabled_summary),
            confirmText = stringResource(RuleRes.string.rule_app_config_restriction_ok),
            onConfirm = { showReason = false },
            onCancel = null,
        )
    }
}

/**
 * 应用规则组配置页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleAppConfigPreview() {
    AppTheme {
        RuleAppConfigScreen(
            uiState = RuleAppConfigUiState(
                appId = "com.tencent.mm",
                title = "微信",
                sections = listOf(
                    com.joker.defthand.feature.rule.api.model.RuleGroupSection(
                        appId = "com.tencent.mm",
                        title = "示例订阅",
                        rows = listOf(
                            RuleGroupRow(
                                subscriptionId = 1L,
                                appId = "com.tencent.mm",
                                groupKey = 1,
                                name = "开屏广告-关闭开屏广告",
                                desc = "自动跳过开屏广告",
                                ruleCount = 2,
                                checked = true,
                                global = false,
                            ),
                        ),
                    ),
                ),
            ),
        )
    }
}

/**
 * 应用规则组配置页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleAppConfigPreviewDark() {
    AppTheme(darkTheme = true) {
        RuleAppConfigScreen(uiState = RuleAppConfigUiState(title = "微信"))
    }
}
