package com.joker.defthand.feature.record.api.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.HorizontalScroll
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SizeTopBarControl
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.ui.component.chip.AppIconChip
import com.joker.defthand.core.ui.component.chip.AppChip
import com.joker.defthand.core.ui.component.chip.AppChipGroup
import com.joker.defthand.feature.record.api.model.RecordCategory
import com.joker.defthand.feature.record.api.preview.previewCategories
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.record.api.R as RecordRes

/**
 * 录制模式的分类筛选头。
 *
 * 位于首页共用顶栏底部，随顶栏一起模糊。标签行由 COUI [AppChipGroup] / [AppChip] 承载：
 * 「全部」固定为首项，其后按分类顺序排列，选中标签带勾选图标，单选、选中动画与点按反馈全部交给 COUI。
 * 行尾的主色文本动作打开 [RecordCategoryManageSheet]，分类的新建、重命名与删除都在弹层内完成。
 *
 * @param categories 用户自建分类列表，不含内置「全部」
 * @param selectedCategoryId 当前选中的分类标识
 * @param onCategorySelected 分类筛选回调
 * @param onAddCategory 新建分类回调，接收新分类名称
 * @param onRenameCategory 重命名分类回调，接收分类标识与新名称
 * @param onDeleteCategory 删除分类回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun RecordCategoryHeader(
    categories: List<RecordCategory>,
    selectedCategoryId: String,
    onCategorySelected: (String) -> Unit,
    onAddCategory: (String) -> Unit,
    onRenameCategory: (String, String) -> Unit,
    onDeleteCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 标签文案：「全部」固定首项，其后逐项追加分类名称。
    val labels = listOf(stringResource(RecordRes.string.record_category_all)) + categories.map { it.name }
    // 标签下标与选中分类一一对应：下标 0 是「全部」，其余按分类顺序偏移一位。
    val selectedIndex = categories.indexOfFirst { it.id == selectedCategoryId }
        .let { index -> if (index < 0) 0 else index + 1 }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(SizeTopBarControl),
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 标签组前面的正圆图标入口：点按进入分类管理。
        AppIconChip(
            onClick = {
                RecordCategoryManageSheet.show(
                    onAddCategory = onAddCategory,
                    onRenameCategory = onRenameCategory,
                    onDeleteCategory = onDeleteCategory,
                )
            },
            icon = {
                CommonIcon(
                    painter = painterResource(CoreRes.drawable.ic_tabler_pencil),
                    contentDescription = stringResource(RecordRes.string.record_category_manage_entry),
                    size = SizeIconCompact,
                )
            },
        )
        // 标签组按剩余宽度横向滚动，超长分类名不会挤压前面的图标入口。
        HorizontalScroll(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        ) {
            AppChipGroup(
                singleLine = true,
                singleSelection = true,
                // 筛选始终有值：省略必选时点按已选标签会取消全部选中，列表将失去筛选依据。
                selectionRequired = true,
                selectedIndices = setOf(selectedIndex),
                onSelectionChange = { indices ->
                    val index = indices.firstOrNull() ?: 0
                    // 分类列表可能在点按与回调整之间重建，按标识回查并回落到「全部」。
                    val category = categories.getOrNull(index - 1)
                    onCategorySelected(category?.id ?: RecordMacroState.ALL_CATEGORY_ID)
                },
            ) {
                labels.forEachIndexed { index, label ->
                    val selected = isSelected(index)
                    AppChip(
                        selected = selected,
                        onClick = { toggle(index) },
                        label = label,
                    )
                }
            }
        }
    }
}

/**
 * 分类筛选头浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RecordCategoryHeaderPreview() {
    AppTheme {
        RecordCategoryHeader(
            categories = previewCategories,
            selectedCategoryId = previewCategories.first().id,
            onCategorySelected = {},
            onAddCategory = {},
            onRenameCategory = { _, _ -> },
            onDeleteCategory = {},
            modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
        )
    }
}
