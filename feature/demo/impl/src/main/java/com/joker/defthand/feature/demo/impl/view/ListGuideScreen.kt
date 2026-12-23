package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.preference.AppCategoryTextButton
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.demo.api.R as DemoRes
import com.joker.defthand.feature.demo.impl.viewmodel.ListGuideAction
import com.joker.defthand.feature.demo.impl.viewmodel.ListGuideViewModel
import com.joker.defthand.feature.demo.impl.viewmodel.RowOption
import com.joker.defthand.feature.demo.impl.viewmodel.ListTaskPhase

/**
 * 列表项规范入口。
 * @param viewModel 预览参数控制器
 */
@Composable
internal fun ListGuideRoute(viewModel: ListGuideViewModel = hiltViewModel()) {
    // 预览行可见插槽与交互状态
    val options by viewModel.options.collectAsState()
    // 尾部徽标样式
    val badge by viewModel.badge.collectAsState()
    // 单次任务即使离开可视区域仍按原计时完成。
    val task by viewModel.taskPhase.collectAsState()
    // 整组操作独立于单次任务。
    val group by viewModel.groupPhase.collectAsState()
    // 状态切换的当前结果。
    val active by viewModel.switchValue.collectAsState()
    // 状态切换的忙碌标记。
    val switching by viewModel.switchRunning.collectAsState()
    ListGuideScreen(
        options, badge, viewModel::toggle, viewModel::selectBadge, viewModel::reset,
        progress = GuideProgress(task, group, active, switching),
        onAction = viewModel::perform,
    )
}

/**
 * 只读演示参数，预览无需启动计时。
 * @param task 单次任务阶段
 * @param group 整组任务阶段
 * @param active 当前开关值
 * @param switching 是否正在切换
 */
private data class GuideProgress(
    val task: ListTaskPhase = ListTaskPhase.Idle,
    val group: ListTaskPhase = ListTaskPhase.Idle,
    val active: Boolean = false,
    val switching: Boolean = false,
)

/**
 * 列表项规范页。
 * @param options 已开启的参数
 * @param badge 徽标索引
 * @param onToggle 切换参数
 * @param onBadge 选择徽标
 * @param state 页面滚动状态
 * @param progress 演示任务进度
 * @param onAction 演示事件
 * @param onReset 重置参数
 */
@Composable
private fun ListGuideScreen(
    options: Set<RowOption>,
    badge: Int,
    onToggle: (RowOption, Boolean) -> Unit,
    onBadge: (Int) -> Unit,
    onReset: () -> Unit,
    state: LazyListState = rememberLazyListState(),
    progress: GuideProgress = GuideProgress(),
    onAction: (ListGuideAction) -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(DemoRes.string.guide_list),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { padding ->
        ListGuideContent(padding, options, badge, onToggle, onBadge, onReset, state, progress, onAction)
    }
}

/**
 * 预览、参数面板与典型设置行。
 * @param padding 页面边距
 * @param options 已开启的参数
 * @param badge 徽标索引
 * @param onToggle 切换参数
 * @param onBadge 选择徽标
 * @param state 页面滚动状态
 * @param progress 演示任务进度
 * @param onAction 演示事件
 * @param onReset 重置参数
 */
@Composable
private fun ListGuideContent(
    padding: PaddingValues,
    options: Set<RowOption>,
    badge: Int,
    onToggle: (RowOption, Boolean) -> Unit,
    onBadge: (Int) -> Unit,
    onReset: () -> Unit,
    state: LazyListState,
    progress: GuideProgress,
    onAction: (ListGuideAction) -> Unit,
) {
    val batch = rememberBatchSelection()
    MiuixPageLazyColumn(state = state, contentPadding = padding) {
        basicRows(progress.active, progress.switching) { onAction(ListGuideAction.Toggle) }
        guidanceRows(progress.task, progress.group, onAction)
        interactiveRows()
        combinedRows(batch)
        tuningRows(options, badge, onToggle, onBadge, onReset)
    }
}

/**
 * 可调参数与实时预览。
 * @param options 当前启用的参数
 * @param badge 徽标索引
 * @param onToggle 切换参数
 * @param onBadge 选择徽标
 * @param onReset 重置参数
 */
private fun LazyListScope.tuningRows(
    options: Set<RowOption>,
    badge: Int,
    onToggle: (RowOption, Boolean) -> Unit,
    onBadge: (Int) -> Unit,
    onReset: () -> Unit,
) {
    val long = RowOption.LONG in options
    animatedPageItem(key = "preview") {
        AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
            AppPreferenceCategory(title = stringResource(DemoRes.string.guide_preview))
            AppCard {
                AppBasicComponent(
                    title = stringResource(if (long) DemoRes.string.guide_long_title else DemoRes.string.guide_title),
                    summary = if (RowOption.SUMMARY in options) {
                        stringResource(if (long) DemoRes.string.guide_long_summary else DemoRes.string.guide_summary)
                    } else null,
                    startAction = if (RowOption.START in options) {
                        { AppPreferenceIcon(CoreRes.drawable.ic_tabler_adjustments_horizontal) }
                    } else null,
                    endActions = if (RowOption.END in options) {
                        { GuideTrailingValue(stringResource(DemoRes.string.guide_detail)) }
                    } else null,
                    endIcon = if (RowOption.ICON in options) {
                        { CommonIcon(resId = CoreRes.drawable.ic_tabler_check, size = null) }
                    } else null,
                    startBadge = RowOption.START in options && RowOption.DOT in options,
                    endBadgeCount = listOf(null, 0, 8, 120)[badge],
                    selected = RowOption.SELECT in options,
                    enabled = RowOption.ENABLE in options,
                    onClick = if (RowOption.CLICK in options) {
                        { AppSnackbar.show(resId = DemoRes.string.guide_clicked) }
                    } else null,
                )
            }
        }
    }
    animatedPageItem(key = "tuning-options") {
        AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
            AppPreferenceCategory(title = stringResource(DemoRes.string.guide_options)) {
                AppCategoryTextButton(stringResource(DemoRes.string.guide_reset), onClick = onReset)
            }
            AppCard {
                AppListGroup {
                    RowOption.entries.forEach { option ->
                        item(key = option.name) {
                            AppSwitchPreference(
                                title = stringResource(option.label),
                                summary = option.slot,
                                checked = option in options,
                                enabled = option != RowOption.DOT || RowOption.START in options,
                                onCheckedChange = { onToggle(option, it) },
                            )
                        }
                    }
                    item(key = "badge") {
                        AppDropdownPreference(
                            title = stringResource(DemoRes.string.guide_badge),
                            summary = "endBadgeCount",
                            items = listOf(
                                stringResource(DemoRes.string.guide_none),
                                stringResource(DemoRes.string.guide_point),
                                "8",
                                "120",
                            ),
                            selectedIndex = badge,
                            onSelectedIndexChange = onBadge,
                        )
                    }
                }
            }
        }
    }
}

/** 基础列表浅色预览。 */
@ScreenPreview
@Preview(locale = "zh-rCN", widthDp = 390, heightDp = 1530)
@Composable
private fun ListGuidePreview() {
    AppTheme { ListGuideScreen(RowOption.entries.filter { it.initial }.toSet(), 0, { _, _ -> }, {}, {}) }
}

/** 长文、徽标与选中态深色预览。 */
@ScreenPreviewDark
@Composable
private fun ListGuideDarkPreview() {
    AppTheme(darkTheme = true) { ListGuideScreen(RowOption.entries.toSet(), 2, { _, _ -> }, {}, {}) }
}

/** 同一页面滚动至组合项与实时调参区域。 */
@Preview(locale = "zh-rCN", widthDp = 390, heightDp = 1990)
@Composable
private fun ListEndPreview() {
    AppTheme {
        // 跳过基础展示与说明示例，从交互示例开始预览。
        val state = rememberLazyListState(initialFirstVisibleItemIndex = 10)
        ListGuideScreen(RowOption.entries.filter { it.initial }.toSet(), 2, { _, _ -> }, {}, {}, state)
    }
}
