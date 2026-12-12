package com.joker.defthand.feature.market.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.HorizontalScroll
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.model.entity.DictItem
import com.joker.defthand.core.ui.component.chip.AppChip
import com.joker.defthand.core.ui.component.chip.AppChipGroup
import com.joker.defthand.feature.market.api.preview.MarketPreviewData
import com.joker.defthand.feature.market.api.R as MarketRes

/**
 * 市场分类筛选行。
 *
 * 「全部」固定为首项，其后是字典 marketCategory 的分类；点击 chip 切换筛选，
 * 选中态、点按反馈与单选手势全部由 COUI [AppChipGroup] / [AppChip] 提供。
 *
 * @param categories 分类字典项
 * @param selected 当前选中的分类文本，为空表示「全部」
 * @param onSelected 分类选择回调，参数为空表示不限分类
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun MarketCategoryChips(
    categories: List<DictItem>,
    selected: String?,
    onSelected: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 分类下标与选中文本一一对应，0 表示「全部」。
    val labels = listOf(stringResource(MarketRes.string.market_category_all)) + categories.map { item -> item.name }
    val selectedIndex = categories.indexOfFirst { item -> item.text == selected }.let { index ->
        if (selected == null || index < 0) 0 else index + 1
    }
    HorizontalScroll(
        modifier = modifier.padding(horizontal = SpaceHorizontalMedium),
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
    ) {
        AppChipGroup(
            singleLine = true,
            singleSelection = true,
            selectedIndices = setOf(selectedIndex),
            onSelectionChange = { indices ->
                val index = indices.firstOrNull() ?: 0
                onSelected(if (index == 0) null else categories[index - 1].text)
            },
        ) {
            labels.forEachIndexed { index, label ->
                AppChip(
                    selected = isSelected(index),
                    onClick = { toggle(index) },
                    label = label,
                )
            }
        }
    }
}

/**
 * 市场分类筛选行浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun MarketCategoryChipsPreview() {
    AppTheme {
        MarketCategoryChips(
            categories = MarketPreviewData.categories,
            selected = "自动跳过",
            onSelected = {},
        )
    }
}
