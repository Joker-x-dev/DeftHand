package com.joker.defthand.core.ui.component.menu

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconPage
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import io.github.suqi8.coui.kmp.menu.WindowIconDropdownMenu
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 窗口层图标按钮下拉菜单。
 *
 * 与 [AppIconDropdownMenu] 使用同一套分组模型，内部改为 COUI [WindowIconDropdownMenu]：
 * 弹出层渲染在独立窗口层，不会被 WebView 等自行绘制的内容遮挡。浏览器工具栏等窗口级入口
 * 使用该封装，普通页面优先使用 [AppIconDropdownMenu]。
 *
 * @param group 单个下拉分组
 * @param modifier 修饰符
 * @param enabled 图标按钮是否可交互，分组为空时由 COUI 隐式禁用
 * @param collapseOnSelection 每次选中后是否关闭弹出层
 * @param maxHeight 弹出层最大高度，为空时由 COUI 按可用空间计算
 * @param onExpandedChange 展开状态变化回调
 * @param content 图标按钮内容
 * @author Joker.X
 */
@Composable
fun AppWindowIconDropdownMenu(
    group: AppDropdownGroup,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    collapseOnSelection: Boolean = true,
    maxHeight: Dp? = null,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    AppWindowIconDropdownMenu(
        groups = listOf(group),
        modifier = modifier,
        enabled = enabled,
        collapseOnSelection = collapseOnSelection,
        maxHeight = maxHeight,
        onExpandedChange = onExpandedChange,
        content = content,
    )
}

/**
 * 窗口层图标按钮多分组下拉菜单。
 *
 * @param groups 由分隔线隔开的下拉分组
 * @param modifier 修饰符
 * @param enabled 图标按钮是否可交互，分组为空时由 COUI 隐式禁用
 * @param collapseOnSelection 每次选中后是否关闭弹出层，默认与 COUI 一致：单分组关闭、多分组保持展开
 * @param maxHeight 弹出层最大高度，为空时由 COUI 按可用空间计算
 * @param onExpandedChange 展开状态变化回调
 * @param content 图标按钮内容
 * @author Joker.X
 */
@Composable
fun AppWindowIconDropdownMenu(
    groups: List<AppDropdownGroup>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    collapseOnSelection: Boolean = groups.size <= 1,
    maxHeight: Dp? = null,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    WindowIconDropdownMenu(
        entries = groups.map { it.toCouiEntry() },
        modifier = modifier,
        enabled = enabled,
        maxHeight = maxHeight,
        collapseOnSelection = collapseOnSelection,
        onExpandedChange = onExpandedChange,
        content = content,
    )
}

/**
 * 窗口层图标按钮下拉菜单浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppWindowIconDropdownMenuPreview() {
    AppTheme {
        Box(modifier = Modifier.padding(SpacePaddingLarge)) {
            AppWindowIconDropdownMenu(
                group = AppDropdownGroup(
                    items = listOf(
                        AppDropdownItem(text = "在外部应用打开"),
                        AppDropdownItem(text = "关闭页面"),
                        AppDropdownItem(text = "清除浏览数据", alert = true),
                    ),
                ),
            ) {
                CommonIcon(
                    painter = painterResource(CoreRes.drawable.ic_tabler_adjustments_horizontal),
                    contentDescription = "更多操作",
                    size = SizeIconPage,
                )
            }
        }
    }
}
