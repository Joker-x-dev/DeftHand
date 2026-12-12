package com.joker.defthand.core.ui.component.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import io.github.suqi8.coui.kmp.basic.Scaffold
import io.github.suqi8.coui.kmp.menu.OverlayDropdownMenu

/**
 * 设置行下拉菜单。
 *
 * 基于 COUI [OverlayDropdownMenu]：行高、行内边距、箭头颜色、按下位置弹出、软键盘收起后弹出
 * 以及弹出层宽度全部沿用 COUI 默认值，封装层不叠加底色或额外内边距。
 *
 * 依赖 COUI `Scaffold` 提供的 `COUIPopupHost`，必须放在页面脚手架内使用。
 *
 * @param title 行标题
 * @param group 单个下拉分组
 * @param modifier 修饰符
 * @param summary 行摘要，为空时不展示
 * @param enabled 行是否可交互，分组为空时由 COUI 隐式禁用
 * @param collapseOnSelection 每次选中后是否关闭弹出层
 * @param maxHeight 弹出层最大高度，为空时由 COUI 按可用空间计算
 * @param onExpandedChange 展开状态变化回调
 * @author Joker.X
 */
@Composable
fun AppDropdownMenu(
    title: String,
    group: AppDropdownGroup,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    collapseOnSelection: Boolean = true,
    maxHeight: Dp? = null,
    onExpandedChange: ((Boolean) -> Unit)? = null,
) {
    AppDropdownMenu(
        title = title,
        groups = listOf(group),
        modifier = modifier,
        summary = summary,
        enabled = enabled,
        collapseOnSelection = collapseOnSelection,
        maxHeight = maxHeight,
        onExpandedChange = onExpandedChange,
    )
}

/**
 * 设置行多分组下拉菜单。
 *
 * @param title 行标题
 * @param groups 由分隔线隔开的下拉分组
 * @param modifier 修饰符
 * @param summary 行摘要，为空时不展示
 * @param enabled 行是否可交互，分组为空时由 COUI 隐式禁用
 * @param collapseOnSelection 每次选中后是否关闭弹出层，默认与 COUI 一致：单分组关闭、多分组保持展开
 * @param maxHeight 弹出层最大高度，为空时由 COUI 按可用空间计算
 * @param onExpandedChange 展开状态变化回调
 * @author Joker.X
 */
@Composable
fun AppDropdownMenu(
    title: String,
    groups: List<AppDropdownGroup>,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    collapseOnSelection: Boolean = groups.size <= 1,
    maxHeight: Dp? = null,
    onExpandedChange: ((Boolean) -> Unit)? = null,
) {
    OverlayDropdownMenu(
        entries = groups.map { it.toCouiEntry() },
        title = title,
        modifier = modifier,
        summary = summary,
        enabled = enabled,
        collapseOnSelection = collapseOnSelection,
        maxHeight = maxHeight,
        onExpandedChange = onExpandedChange,
    )
}

/**
 * 设置行下拉菜单浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppDropdownMenuPreview() {
    AppTheme {
        Scaffold {
            AppColumn(
                padding = SpacePaddingLarge,
                verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            ) {
                AppDropdownMenu(
                    title = "排序方式",
                    summary = "按名称",
                    group = AppDropdownGroup(
                        items = listOf(
                            AppDropdownItem(text = "按名称", selected = true),
                            AppDropdownItem(text = "按最近使用"),
                        ),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                AppDropdownMenu(
                    title = "显示内容",
                    groups = listOf(
                        AppDropdownGroup(
                            items = listOf(
                                AppDropdownItem(text = "系统应用", selected = true),
                                AppDropdownItem(text = "用户应用"),
                            ),
                        ),
                        AppDropdownGroup(
                            items = listOf(AppDropdownItem(text = "仅白名单")),
                        ),
                    ),
                    collapseOnSelection = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
