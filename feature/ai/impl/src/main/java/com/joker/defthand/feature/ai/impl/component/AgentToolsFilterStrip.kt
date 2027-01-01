package com.joker.defthand.feature.ai.impl.component

import com.joker.defthand.feature.ai.impl.model.ToolAvailabilityFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.chip.AppChip
import com.joker.defthand.core.ui.component.chip.AppChipGroup
import com.joker.defthand.feature.ai.impl.model.AiToolFilterChip
import com.joker.defthand.feature.ai.impl.preview.AgentToolsPreviewData
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 横向滚动的分类筛选标签。
 *
 * 首项固定为全部工具，其余按分组声明顺序排列；选中项使用 COUI 标签选中底色。标签文案为分类
 * 名称，已启用数量与总数交给 COUI 的 count 槽位：计数色与标签文字同色（[AppChip] 不覆盖 countColor）。
 * 切换标签页后计数同步变化。标签组保持单行并在可用宽度内横向滚动，选中规则为单选且必须保留一个选中项。
 *
 * @param chips 分类筛选标签
 * @param selectedCategory 当前选中的分类，null 表示全部
 * @param onSelectCategory 分类选择回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun ToolCategoryFilterStrip(
    chips: List<AiToolFilterChip>,
    selectedCategory: AgentToolCategory?,
    onSelectCategory: (AgentToolCategory?) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 选中下标：没有匹配分类时回落到首项「全部」。
    val selectedIndex = chips.indexOfFirst { chip -> chip.category == selectedCategory }.coerceAtLeast(0)
    AppChipGroup(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = SpaceVerticalXSmall),
        selectedIndices = setOf(selectedIndex),
        onSelectionChange = { indices ->
            // 单选模式下集合至多一个下标，越界下标直接忽略。
            val chip = indices.firstOrNull()?.let(chips::getOrNull)
            if (chip != null) onSelectCategory(chip.category)
        },
        singleLine = true,
        singleSelection = true,
        selectionRequired = true,
    ) {
        chips.forEachIndexed { index, chip ->
            val title = chip.category?.let { category -> stringResource(
                toolSectionTitle(category),
            ) }
                ?: stringResource(AiImplRes.string.ai_tools_filter_all)
            AppChip(
                selected = isSelected(index),
                onClick = { toggle(index) },
                label = title,
                count = chip.totalCount.toString(),
            )
        }
    }
}

/**
 * 分类筛选标签浅色与深色预览：选中应用操作。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ToolCategoryFilterStripPreview() {
    val groups = AgentToolsPreviewData.allGroups()
    AppTheme {
        Box(
            modifier = Modifier
                .background(AppColors.background)
                .padding(SpaceHorizontalLarge),
        ) {
            ToolCategoryFilterStrip(
                chips = AgentToolsPreviewData.filterChips(groups),
                selectedCategory = AgentToolCategory.SCREEN,
                onSelectCategory = {},
            )
        }
    }
}


/**
 * 工具状态在筛选菜单及标题中的名称。
 * @param filter 可用状态
 * @return 对应的本地化文案资源
 */
internal fun statusLabel(filter: ToolAvailabilityFilter): Int = when (filter) {
    ToolAvailabilityFilter.ALL -> AiImplRes.string.impl_tools_status_all
    ToolAvailabilityFilter.READY -> AiImplRes.string.impl_tools_status_ready
    ToolAvailabilityFilter.PENDING -> AiImplRes.string.impl_tools_status_pending
    ToolAvailabilityFilter.LIMITED -> AiImplRes.string.impl_tools_status_limited
    ToolAvailabilityFilter.DISABLED -> AiImplRes.string.impl_tools_status_disabled
}

/**
 * 工具列表标题与筛选项共用同一用途文案。
 * @param category 展示分类
 * @return 分类名称资源
 */
internal fun toolSectionTitle(category: AgentToolCategory): Int = when (category) {
    AgentToolCategory.SCREEN -> AiImplRes.string.tools_screen_actions
    AgentToolCategory.NOTIFICATION -> AiImplRes.string.tools_personal_data
    AgentToolCategory.DEVICE_DIRECT -> AiImplRes.string.tools_device
    AgentToolCategory.WEB -> AiImplRes.string.tools_web
    AgentToolCategory.AUTOMATION -> AiImplRes.string.tools_automation
    AgentToolCategory.SKILL -> AiImplRes.string.tools_assistant
    AgentToolCategory.FILE -> AiImplRes.string.tools_files
    else -> toolGroupTitle(category)
}
