package com.joker.defthand.core.ui.component.chip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import io.github.suqi8.coui.kmp.basic.ChipGroup
import io.github.suqi8.coui.kmp.basic.ChipGroupDefaults
import io.github.suqi8.coui.kmp.basic.ChipGroupState
import io.github.suqi8.coui.kmp.basic.rememberChipGroupState

/**
 * 可选标签组。
 *
 * 承载 COUI [ChipGroup] 与 [ChipGroupState]：标签按可用宽度换行，行内水平间距与行间垂直间距
 * 默认取 [ChipGroupDefaults]；[singleLine] 为真时标签不换行，需要横向滚动时由调用方在
 * [modifier] 上追加滚动修饰符。[collapsable] 为真且行数超过 [collapsedMaxRows] 时，展开 / 收起
 * 按钮、高度变化弹簧、标签位移与淡入淡出、增量标签的生长动画全部由 COUI 提供，封装层不绘制
 * 额外背景、描边或内边距。
 *
 * 选中集合以 [selectedIndices] 为期望值：与 [ChipGroupState] 不一致时按 COUI 的单选 / 必选规则
 * 重建选择；标签内通过 [AppChipGroupScope.toggle] 切换，切换后回调 [onSelectionChange]。
 * 不传 [selectedIndices] 且不处理回调时，选中状态由标签组自行维持。
 *
 * @param modifier 修饰符
 * @param selectedIndices 期望的选中标签下标集合
 * @param onSelectionChange 选中集合变化回调，参数为变化后的下标集合
 * @param singleLine 是否保持单行不换行，为真时不参与折叠
 * @param collapsable 是否允许按 [collapsedMaxRows] 折叠
 * @param collapsedMaxRows 折叠时保留的行数
 * @param singleSelection 是否最多选中一个标签，选中新标签时取消旧标签
 * @param selectionRequired 是否禁止取消最后一个选中标签
 * @param initiallyCollapsed 折叠分组首次组合时是否处于收起态
 * @param horizontalSpacing 行内标签间距，默认取 [ChipGroupDefaults.HorizontalSpacing]
 * @param verticalSpacing 行间标签间距，默认取 [ChipGroupDefaults.VerticalSpacing]
 * @param animationsEnabled 布局变化时是否播放 COUI 标签位移与淡入淡出动画
 * @param content 标签内容，使用 [AppChip] 并按 [AppChipGroupScope] 提供的选中查询渲染
 * @author Joker.X
 */
@Composable
fun AppChipGroup(
    modifier: Modifier = Modifier,
    selectedIndices: Set<Int> = emptySet(),
    onSelectionChange: (Set<Int>) -> Unit = {},
    singleLine: Boolean = false,
    collapsable: Boolean = false,
    collapsedMaxRows: Int = ChipGroupDefaults.CollapsedMaxRows,
    singleSelection: Boolean = false,
    selectionRequired: Boolean = false,
    initiallyCollapsed: Boolean = false,
    horizontalSpacing: Dp = ChipGroupDefaults.HorizontalSpacing,
    verticalSpacing: Dp = ChipGroupDefaults.VerticalSpacing,
    animationsEnabled: Boolean = true,
    content: @Composable AppChipGroupScope.() -> Unit,
) {
    val state = rememberChipGroupState(
        singleSelection = singleSelection,
        selectionRequired = selectionRequired,
        initialSelection = selectedIndices,
        initialCollapsed = initiallyCollapsed,
    )
    // 回调只用于转发最新的 onSelectionChange，回调标识变化不重建选择作用域。
    val currentOnSelectionChange = rememberUpdatedState(onSelectionChange)
    val scope = remember(state) {
        AppChipGroupScope(state) { indices -> currentOnSelectionChange.value(indices) }
    }
    // 外部选中集合是唯一期望值：与 COUI 选择状态出现差异时按 COUI 规则重建选择。
    LaunchedEffect(state, selectedIndices) {
        val expected = if (singleSelection) selectedIndices.take(1).toSet() else selectedIndices
        if (state.selectedIndices != expected) {
            state.clearSelection()
            expected.sorted().forEach { index -> state.toggle(index) }
        }
    }
    ChipGroup(
        modifier = modifier,
        state = state,
        singleLine = singleLine,
        collapsable = collapsable,
        collapsedMaxRows = collapsedMaxRows,
        horizontalSpacing = horizontalSpacing,
        verticalSpacing = verticalSpacing,
        animationsEnabled = animationsEnabled,
    ) {
        scope.content()
    }
}

/**
 * 标签组的选中状态作用域。
 *
 * 标签组内容据此读取下标是否选中并切换选中，单选与必选规则由内部 [ChipGroupState] 统一裁决。
 *
 * @param state 标签组的 COUI 选择状态
 * @param onSelectionChange 选中集合变化回调
 * @author Joker.X
 */
@Stable
class AppChipGroupScope internal constructor(
    private val state: ChipGroupState,
    private val onSelectionChange: (Set<Int>) -> Unit,
) {
    /** 当前选中的标签下标集合。 */
    val selectedIndices: Set<Int>
        get() = state.selectedIndices

    /**
     * 判断 [index] 对应标签是否选中。
     *
     * @param index 标签在组内的下标
     * @return 该标签是否处于选中态
     */
    fun isSelected(index: Int): Boolean = state.isSelected(index)

    /**
     * 切换 [index] 对应标签的选中状态并回调最新选中集合。
     *
     * @param index 标签在组内的下标
     */
    fun toggle(index: Int) {
        state.toggle(index)
        onSelectionChange(state.selectedIndices)
    }
}

/**
 * 标签组浅色 + 深色预览。
 *
 * 覆盖单选必选、多选、可折叠展开与初始折叠四种形态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppChipGroupPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            // 单选必选：点按其他标签切换，点按当前标签保持选中。
            AppChipGroup(
                selectedIndices = setOf(1),
                onSelectionChange = {},
                singleSelection = true,
                selectionRequired = true,
            ) {
                AppChipGroupPreviewChips(labels = AppChipGroupPreviewCategories)
            }
            // 多选：首尾两个标签同时选中。
            AppChipGroup(
                selectedIndices = setOf(0, 2),
                onSelectionChange = {},
            ) {
                AppChipGroupPreviewChips(labels = AppChipGroupPreviewCategories)
            }
            // 可折叠：超过两行时尾部出现 COUI 收起按钮。
            AppChipGroup(
                selectedIndices = setOf(0),
                onSelectionChange = {},
                collapsable = true,
                collapsedMaxRows = 2,
            ) {
                AppChipGroupPreviewChips(labels = AppChipGroupPreviewTools)
            }
            // 初始折叠：首屏只展示两行，点按展开按钮恢复全部标签。
            AppChipGroup(
                selectedIndices = setOf(0),
                onSelectionChange = {},
                collapsable = true,
                collapsedMaxRows = 2,
                initiallyCollapsed = true,
            ) {
                AppChipGroupPreviewChips(labels = AppChipGroupPreviewTools)
            }
        }
    }
}

/**
 * 预览用标签行：按 [labels] 顺序渲染可选标签。
 *
 * @param labels 标签文案
 * @author Joker.X
 */
@Composable
private fun AppChipGroupScope.AppChipGroupPreviewChips(labels: List<String>) {
    labels.forEachIndexed { index, label ->
        AppChip(
            selected = isSelected(index),
            onClick = { toggle(index) },
            label = label,
        )
    }
}

/** 预览用分类标签。 */
private val AppChipGroupPreviewCategories = listOf("全部", "手势", "输入", "系统", "应用")

/** 预览用工具标签，数量保证超过折叠行数上限。 */
private val AppChipGroupPreviewTools = listOf(
    "全部", "点击", "长按", "滑动", "输入文本", "返回",
    "启动应用", "读取通知", "等待", "截图", "循环", "条件",
)
