package com.joker.defthand.core.ui.component.preference

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponentDefaults
import io.github.suqi8.coui.kmp.basic.DropdownDefaults
import io.github.suqi8.coui.kmp.basic.DropdownEntry
import io.github.suqi8.coui.kmp.basic.DropdownItem
import io.github.suqi8.coui.kmp.preference.OverlayDropdownPreference
import io.github.suqi8.coui.kmp.preference.WindowDropdownPreference
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 应用统一下拉选择设置项。
 *
 * 行布局、选中值、上下指示箭头、弹层定位与收起行为全部由 COUI [OverlayDropdownPreference] 负责；
 * 封装层不叠加底色、内边距或颜色覆盖，标题与摘要字号沿用 COUI 的 headlineXS 与 bodyS。
 * 行内边距默认与列表行同源（16dp × 10dp），替换后行高保持不变。
 *
 * 传入 [itemIcons] 时菜单项在标题前增加行首图标，图标规格为 COUI 菜单行固定的 20dp 槽位，
 * 颜色取菜单行标题色，选中、禁用与主题切换时跟随菜单重新着色。
 *
 * @param items 选项文本列表
 * @param selectedIndex 当前选中项下标；越界时按未选中处理
 * @param title 设置项标题
 * @param modifier 修饰符
 * @param summary 设置项摘要，为空时不展示
 * @param itemIcons 菜单项行首图标资源，逐项对齐 [items]；某一项为 null 时该项不展示图标
 * @param itemSummaries 菜单项摘要文本，与 [items] 逐项对应；为空或某项为 null 时该项不展示摘要
 * @param startAction 行首内容，通常为图标
 * @param bottomAction 行底部追加内容
 * @param insideMargin 行内边距，默认 [AppBasicComponentDefaults.InsideMargin]
 * @param maxHeight 弹层最大高度，为空时由 COUI 按可用空间计算
 * @param enabled 整行是否可交互
 * @param showValue 是否在行尾展示当前选中项
 * @param renderInRootScaffold 是否渲染在根 Scaffold；true 覆盖全屏，false 限制在当前 Scaffold
 * @param onExpandedChange 弹层展开状态变化回调
 * @param onSelectedIndexChange 选中项变化回调
 * @author Joker.X
 */
@Composable
fun AppDropdownPreference(
    items: List<String>,
    selectedIndex: Int,
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    itemIcons: List<Int?> = emptyList(),
    itemSummaries: List<String?> = emptyList(),
    startAction: @Composable (() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = AppBasicComponentDefaults.InsideMargin,
    maxHeight: Dp? = null,
    enabled: Boolean = true,
    showValue: Boolean = true,
    renderInRootScaffold: Boolean = true,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    onSelectedIndexChange: ((Int) -> Unit)? = null,
) {
    // 菜单行标题色随主题变化，图标着色与之同源，主题切换时重建菜单项。
    val iconTint = DropdownDefaults.dropdownColors().contentColor
    val entry = remember(items, itemIcons, itemSummaries, selectedIndex, onSelectedIndexChange, iconTint) {
        DropdownEntry(
            items.mapIndexed { index, item ->
                DropdownItem(
                    text = item,
                    summary = itemSummaries.getOrNull(index)?.takeIf { it.isNotBlank() },
                    selected = index == selectedIndex,
                    onClick = { onSelectedIndexChange?.invoke(index) },
                    icon = itemIcons.getOrNull(index)?.let { iconRes ->
                        { menuIconModifier: Modifier ->
                            // 尺寸由 COUI 菜单行的 20dp 图标槽位给出，这里只负责着色。
                            CommonIcon(
                                resId = iconRes,
                                contentDescription = null,
                                modifier = menuIconModifier,
                                size = null,
                                tint = iconTint,
                            )
                        }
                    },
                )
            },
        )
    }
    OverlayDropdownPreference(
        entry = entry,
        title = title,
        modifier = modifier,
        summary = summary,
        startAction = startAction,
        bottomAction = bottomAction,
        insideMargin = insideMargin,
        maxHeight = maxHeight,
        enabled = enabled,
        showValue = showValue,
        renderInRootScaffold = renderInRootScaffold,
        onExpandedChange = onExpandedChange,
    )
}

/**
 * 下拉选择设置项浅色 + 深色预览。
 *
 * 覆盖已选中、未选中、菜单项图标与禁用四种形态，选中值展示在行尾。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppDropdownPreferencePreview() {
    var selected by remember { mutableIntStateOf(1) }
    var disabledSelected by remember { mutableIntStateOf(0) }
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppDropdownPreference(
                    items = listOf("跟随规则组", "是", "否"),
                    selectedIndex = selected,
                    title = "快速查询",
                    summary = "规则组当前取值：是",
                    itemIcons = listOf(
                        CoreRes.drawable.ic_tabler_circle_dot,
                        CoreRes.drawable.ic_tabler_check,
                        CoreRes.drawable.ic_tabler_x,
                    ),
                    startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_search) },
                    onSelectedIndexChange = { selected = it },
                )
                AppDropdownPreference(
                    items = listOf("每次打开新界面", "匹配后重置", "应用切换时重置"),
                    selectedIndex = disabledSelected,
                    title = "重置匹配时机",
                    startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_restore) },
                    enabled = false,
                    onSelectedIndexChange = { disabledSelected = it },
                )
            }
        }
    }
}

/**
 * 在独立窗口展示选项，供底部弹层中的表单使用。
 * @param items 可选文本
 * @param selectedIndex 当前选项下标
 * @param title 设置项标题
 * @param modifier 布局修饰符
 * @param summary 补充说明
 * @param enabled 是否允许选择
 * @param onSelectedIndexChange 选中项回调
 */
@Composable
fun AppWindowDropdownPreference(
    items: List<String>,
    selectedIndex: Int,
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    onSelectedIndexChange: (Int) -> Unit,
) {
    WindowDropdownPreference(
        items = items,
        selectedIndex = selectedIndex,
        title = title,
        modifier = modifier,
        summary = summary,
        enabled = enabled,
        insideMargin = AppBasicComponentDefaults.InsideMargin,
        onSelectedIndexChange = onSelectedIndexChange,
    )
}
